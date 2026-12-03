package cn.remoteminimal.mobile;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

/** Exact little-endian packet contract shared with Common/Packet.h. */
public final class Wire implements Closeable {
    public static final int END = 0xfffe, ERROR = 0xffff;
    public static final class PairingRejected extends IOException {
        PairingRejected() { super("配对码已失效，请重新输入"); }
    }
    public static final class Packet {
        public final int command;
        public final byte[] data;
        Packet(int command, byte[] data) { this.command = command; this.data = data; }
    }
    public static final class CertificateNeeded extends IOException {
        public final String fingerprint;
        CertificateNeeded(String fingerprint) {
            super("首次连接，请核对并确认电脑证书");
            this.fingerprint = fingerprint;
        }
    }
    private final SSLSocket socket;
    private final InputStream input;
    private final OutputStream output;

    public Wire(String host, int port, String pin) throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[]{new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            public void checkClientTrusted(X509Certificate[] chain, String auth) throws CertificateException {
                throw new CertificateException("Client certificate not supported");
            }
            public void checkServerTrusted(X509Certificate[] chain, String auth) throws CertificateException {
                if (chain == null || chain.length == 0) throw new CertificateException("缺少设备证书");
                chain[0].checkValidity();
                if (!pin.isEmpty() && !pin.equals(fingerprint(chain[0])))
                    throw new CertificateException("设备证书发生变化，连接已拒绝");
            }
        }}, new SecureRandom());
        socket = (SSLSocket)context.getSocketFactory().createSocket();
        try {
            socket.connect(new InetSocketAddress(host, port), 4000);
            socket.setSoTimeout(7000);
            socket.setTcpNoDelay(true);
            List<String> protocols = new ArrayList<>();
            for (String protocol : socket.getSupportedProtocols())
                if (protocol.equals("TLSv1.2") || protocol.equals("TLSv1.3")) protocols.add(protocol);
            socket.setEnabledProtocols(protocols.toArray(new String[0]));
            socket.startHandshake();
            String fingerprint = fingerprint((X509Certificate)socket.getSession().getPeerCertificates()[0]);
            if (pin.isEmpty()) throw new CertificateNeeded(fingerprint);
            if (!pin.equals(fingerprint)) throw new IOException("设备证书不匹配");
            input = socket.getInputStream();
            output = socket.getOutputStream();
        } catch (Exception error) { socket.close(); throw error; }
    }
    public static String fingerprint(X509Certificate certificate) throws CertificateException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
            StringBuilder text = new StringBuilder();
            for (byte value : digest) text.append(String.format(Locale.ROOT, "%02x", value & 255));
            return text.toString();
        } catch (GeneralSecurityException error) { throw new CertificateException(error); }
    }
    public static ByteBuffer buffer(int length) { return ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN); }
    public static ByteBuffer wrap(byte[] bytes) { return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); }
    public static byte[] token(String text) throws IOException {
        if (!text.matches("[0-9a-fA-F]{32}")) throw new IOException("请输入 32 位十六进制配对码");
        byte[] bytes = new byte[16];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte)Integer.parseInt(text.substring(i * 2, i * 2 + 2), 16);
        return bytes;
    }
    public synchronized void send(int command, byte[] data) throws IOException {
        ByteBuffer packet = buffer(data.length + 10);
        packet.putShort((short)0xfeff).putInt(data.length + 4).putShort((short)command).put(data);
        int sum = 0;
        for (byte value : data) sum += value & 255;
        packet.putShort((short)sum);
        output.write(packet.array());
        output.flush();
    }
    private byte[] exact(int size) throws IOException {
        byte[] result = new byte[size];
        int offset = 0;
        while (offset < size) {
            int count = input.read(result, offset, size - offset);
            if (count < 0) throw new EOFException("电脑已断开连接");
            offset += count;
        }
        return result;
    }
    public Packet receive(int maximum) throws IOException {
        ByteBuffer header = wrap(exact(8));
        int magic = header.getShort() & 65535, length = header.getInt(), command = header.getShort() & 65535;
        if (magic != 0xfeff || length < 4 || length > maximum + 4) throw new IOException("协议包头无效");
        byte[] body = exact(length - 2);
        byte[] data = Arrays.copyOf(body, body.length - 2);
        int sum = 0;
        for (byte value : data) sum += value & 255;
        if ((sum & 65535) != (wrap(body).getShort(body.length - 2) & 65535)) throw new IOException("协议校验失败");
        if (command == 110) {
            if(new String(data,"UTF-8").equals("pairing"))throw new PairingRejected();
            throw new IOException("监控请求被拒绝：" + new String(data, "UTF-8"));
        }
        if (command == ERROR) {
            int status=data.length>=6?wrap(data).getInt(2):-1;
            if(status==1326)throw new PairingRejected();
            throw new IOException("电脑拒绝操作，错误码 " + status);
        }
        return new Packet(command, data);
    }
    public interface Receiver { void accept(byte[] data) throws Exception; }
    public void checkPairing(String code) throws Exception { request(121,token(code),data->{if(data.length!=0)throw new IOException("配对回执无效");}); }
    public void fileRequest(int command,byte[] payload,String code,Receiver receiver) throws Exception {
        if(command!=1&&command!=2&&command!=3&&command!=4&&command!=9)throw new IOException("文件命令无效");
        if(payload.length>65518)throw new IOException("文件路径过长");
        send(120,buffer(18+payload.length).put(token(code)).putShort((short)command).put(payload).array());
        responses(command,receiver);
    }
    public void request(int command, byte[] payload, Receiver receiver) throws Exception {
        send(command, payload);
        responses(command,receiver);
    }
    private void responses(int command,Receiver receiver) throws Exception {
        while (true) {
            Packet packet = receive(65536);
            if (packet.command == END && packet.data.length == 2 && (wrap(packet.data).getShort() & 65535) == command) return;
            if (packet.command != command) throw new IOException("响应命令无效");
            receiver.accept(packet.data);
        }
    }
    @Override public void close() throws IOException { socket.close(); }
}
