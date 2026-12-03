package cn.remoteminimal.mobile;

import java.io.*;
import java.util.*;

public final class WireIntegration {
    public static void main(String[] args) throws Exception {
        String host=args[0], pin=args[2], pairing=new BufferedReader(new InputStreamReader(System.in)).readLine();int port=Integer.parseInt(args[1]);
        try(Wire unexpected=new Wire(host,port,"")){throw new AssertionError("Unconfirmed certificate accepted");}
        catch(Wire.CertificateNeeded error){if(!pin.equals(error.fingerprint))throw new AssertionError("Fingerprint mismatch");}
        try(Wire bad=new Wire(host,port,String.join("",Collections.nCopies(64,"0")))){throw new AssertionError("Wrong pin accepted");}
        catch(javax.net.ssl.SSLException expected){}
        try(Wire wire=new Wire(host,port,pin)){wire.request(1981,new byte[0],data->{if(data.length!=0)throw new AssertionError("Probe payload");});}
        ByteArrayOutputStream downloaded=new ByteArrayOutputStream();long[] length={-1};
        try(Wire wire=new Wire(host,port,pin)){
            wire.checkPairing(pairing);
        }
        try(Wire wire=new Wire(host,port,pin)){
            wire.fileRequest(4,args[3].getBytes("UTF-8"),pairing,data->{if(length[0]<0)length[0]=Wire.wrap(data).getLong();else downloaded.write(data);});
        }
        byte[] original=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[3]));
        if(length[0]!=original.length||!Arrays.equals(original,downloaded.toByteArray()))throw new AssertionError("Download integrity");
        try(Wire control=new Wire(host,port,pin)){
            control.send(100,Wire.token(pairing));Wire.Packet ready=control.receive(64);
            if(ready.command!=101||ready.data.length!=16)throw new AssertionError("Control auth");
            control.send(115,Wire.buffer(4).putShort((short)720).put((byte)30).put((byte)0).array());
            if(control.receive(64).command!=116)throw new AssertionError("Stream options");
            try(Wire video=new Wire(host,port,pin)){
                video.send(102,ready.data);Wire.Packet configuration=video.receive(64);
                if(configuration.command!=107||configuration.data.length!=24)throw new AssertionError("Video configuration");
                Wire.Packet frame=video.receive(4*1024*1024+16);
                if(frame.command!=108||frame.data.length<24)throw new AssertionError("Video frame");
                boolean annexB=false;
                for(int i=16;i<Math.min(128,frame.data.length-4);i++)
                    if(frame.data[i]==0&&frame.data[i+1]==0&&frame.data[i+2]==0&&frame.data[i+3]==1)annexB=true;
                if(!annexB)throw new AssertionError("Expected Annex B H264");
                boolean sps=false,pps=false;
                for(int i=16;i+4<frame.data.length;i++){
                    int prefix=frame.data[i]==0&&frame.data[i+1]==0?(frame.data[i+2]==1?3:frame.data[i+2]==0&&frame.data[i+3]==1?4:0):0;
                    if(prefix==0)continue;
                    int kind=frame.data[i+prefix]&31;sps|=kind==7;pps|=kind==8;i+=prefix-1;
                }
                if(!sps||!pps)throw new AssertionError("First frame needs SPS and PPS");
                control.send(117,Arrays.copyOf(frame.data,8));
                if(control.receive(64).command!=118)throw new AssertionError("Adaptive bitrate feedback");
            }
        }
        System.out.println("PASS "+host+" TLS pins, encrypted probe, file integrity, pairing, H264 stream and feedback");
    }
}
