package cn.remoteminimal.mobile;

import android.media.*;
import android.view.Surface;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;

final class MonitorSession implements AutoCloseable {
    interface Listener { void display(int width,int height); void status(String text); void failed(Exception error); }
    private final Device device;
    private final Surface surface;
    private final Listener listener;
    private static final class PendingInput {
        final int command;
        final byte[] data;
        PendingInput(int command, byte[] data) { this.command = command; this.data = data; }
        boolean isMove() { return command == 103 && Wire.wrap(data).getShort(6) == 4; }
    }
    private final ArrayDeque<PendingInput> inputs=new ArrayDeque<>();
    private volatile boolean stopped;
    private volatile Wire control,video;
    private volatile byte[] options;
    private volatile long received;
    private volatile int epoch,desktopWidth,desktopHeight,actualFps,applied;
    private final Thread worker;
    MonitorSession(Device device,String pairing,Surface surface,Listener listener){
        this.device=device;this.surface=surface;this.listener=listener;options=device.options();
        worker=new Thread(()->run(pairing),"remote-control");worker.start();
    }
    private void require(Wire.Packet packet,int command) throws IOException {
        if(packet.command!=command)throw new IOException("电脑响应命令无效");
    }
    private void run(String pairing){
        Thread receiver=null;
        try(Wire channel=new Wire(device.host,device.port,device.pin)){
            control=channel;if(stopped)return;
            channel.send(100,Wire.token(pairing));Wire.Packet ready=channel.receive(64);require(ready,101);
            if(ready.data.length!=16)throw new IOException("会话令牌无效");
            byte[] active=options.clone();apply(channel,active);
            receiver=new Thread(()->receiveVideo(ready.data),"remote-video");receiver.start();
            long sequence=0,nextFeedback=System.nanoTime()+1000000000L;
            while(!stopped){
                byte[] requested=options;
                if(!Arrays.equals(active,requested)){apply(channel,requested);active=requested.clone();}
                if(System.nanoTime()>=nextFeedback){
                    nextFeedback=System.nanoTime()+1000000000L;
                    if(active[3]==0&&received>0){channel.send(117,Wire.buffer(8).putLong(received).array());Wire.Packet ack=channel.receive(64);require(ack,118);if(ack.data.length!=4)throw new IOException("码率反馈无效");applied=Wire.wrap(ack.data).getInt();}
                    else {channel.send(105,new byte[0]);require(channel.receive(64),106);}
                    listener.status(actualFps+" Hz · "+(active[3]==0?String.format(Locale.ROOT,"%.1f Mbps",applied/1000000.0):(active[3]&255)+" Mbps"));
                }
                PendingInput event;
                synchronized(inputs){event=inputs.poll();if(event==null)inputs.wait(20);}
                if(event!=null){ByteBuffer message=Wire.buffer(8 + event.data.length).putLong(++sequence).put(event.data);channel.send(event.command,message.array());Wire.Packet ack=channel.receive(64);require(ack,104);
                    if(ack.data.length!=12||Wire.wrap(ack.data).getLong()!=sequence)throw new IOException("鼠标确认序号错误");
                    int status=Wire.wrap(ack.data).getInt(8);if(status!=0&&status!=1237)throw new IOException("电脑无法执行鼠标操作，错误码 "+status);
                }
            }
        }catch(Exception error){fail(error);}finally{closeWire(video);if(receiver!=null)try{receiver.join(8000);}catch(InterruptedException error){Thread.currentThread().interrupt();}}
    }
    private void apply(Wire channel,byte[] value)throws Exception{channel.send(115,value);Wire.Packet ack=channel.receive(64);require(ack,116);if(!Arrays.equals(value,ack.data))throw new IOException("画面参数确认失败");}
    void settings(){options=device.options();synchronized(inputs){inputs.notifyAll();}}
    void input(int action,int button,float x,float y){
        if(stopped||epoch==0)return;
        byte[] event=Wire.buffer(16).putInt(epoch).putShort((short)action).putShort((short)button)
            .putInt(Math.min(desktopWidth-1,Math.max(0,(int)(x*desktopWidth))))
            .putInt(Math.min(desktopHeight-1,Math.max(0,(int)(y*desktopHeight)))).array();
        synchronized(inputs){
            if(button==4&&!inputs.isEmpty()&&inputs.peekLast().isMove())inputs.removeLast();
            if(inputs.size()>=128){fail(new IOException("输入队列积压，已停止监控"));return;}
            inputs.add(new PendingInput(103, event));inputs.notifyAll();
        }
    }
    void scroll(int delta, float x, float y) {
        if (stopped || epoch == 0) return;
        input(0, 4, x, y);
        byte[] event = Wire.buffer(8).putInt(epoch).putInt(delta).array();
        synchronized (inputs) {
            if (inputs.size() >= 128) {
                fail(new IOException("输入队列积压，已停止监控"));
                return;
            }
            inputs.add(new PendingInput(119, event));
            inputs.notifyAll();
        }
    }
    private void receiveVideo(byte[] attach){
        MediaCodec decoder=null;
        MediaFormat pendingFormat=null;
        try(Wire channel=new Wire(device.host,device.port,device.pin)){
            video=channel;if(stopped)return;channel.send(102,attach);
            long expectedSequence=0;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(!stopped){Wire.Packet packet=channel.receive(4*1024*1024+16);
                if(packet.command==107){
                    if(packet.data.length!=24)throw new IOException("画面配置无效");ByteBuffer data=Wire.wrap(packet.data);
                    int nextEpoch=data.getInt(),dw=data.getInt(),dh=data.getInt(),width=data.getInt(),height=data.getInt(),fps=data.getInt();
                    if(nextEpoch!=epoch+1||width<48||height<48||width>2560||height>1440||dw<1||dh<1||dw>32768||dh>32768)throw new IOException("画面配置超出范围");
                    if(decoder!=null){decoder.stop();decoder.release();decoder=null;}
                    pendingFormat=MediaFormat.createVideoFormat("video/avc",width,height);
                    pendingFormat.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,4*1024*1024);
                    if(android.os.Build.VERSION.SDK_INT>=30)pendingFormat.setInteger("low-latency",1);
                    desktopWidth=dw;desktopHeight=dh;actualFps=fps;epoch=nextEpoch;listener.display(width,height);continue;
                }
                if(packet.command!=108||packet.data.length<=16||pendingFormat==null)throw new IOException("视频帧格式无效");
                ByteBuffer data=Wire.wrap(packet.data);long sequence=data.getLong(),pts=data.getLong();
                if(sequence!=++expectedSequence||pts<0)throw new IOException("视频帧序号无效");received=sequence;
                if(decoder==null){
                    byte[] sps=nal(packet.data,7),pps=nal(packet.data,8);
                    if(sps==null||pps==null)throw new IOException("电脑首帧缺少 H.264 解码配置");
                    pendingFormat.setByteBuffer("csd-0",ByteBuffer.wrap(sps));pendingFormat.setByteBuffer("csd-1",ByteBuffer.wrap(pps));
                    decoder=MediaCodec.createDecoderByType("video/avc");decoder.configure(pendingFormat,surface,null,0);decoder.start();
                }
                int slot;
                while((slot=decoder.dequeueInputBuffer(10000))<0&&!stopped)drain(decoder,info);
                if(stopped)break;
                ByteBuffer input=decoder.getInputBuffer(slot);int length=packet.data.length-16;
                if(input==null||input.capacity()<length)throw new IOException("手机解码缓冲区不足");
                input.clear();input.put(packet.data,16,length);decoder.queueInputBuffer(slot,0,length,pts/10,0);drain(decoder,info);
            }
        }catch(Exception error){fail(error);}finally{if(decoder!=null){try{decoder.stop();}catch(Exception ignored){}decoder.release();}}
    }
    private void drain(MediaCodec decoder,MediaCodec.BufferInfo info){int output;while((output=decoder.dequeueOutputBuffer(info,0))>=0)decoder.releaseOutputBuffer(output,true);}
    private byte[] nal(byte[] frame,int wanted){
        int start=-1;
        for(int i=16;i+4<frame.length;i++){
            int prefix=frame[i]==0&&frame[i+1]==0?(frame[i+2]==1?3:frame[i+2]==0&&frame[i+3]==1?4:0):0;
            if(prefix==0)continue;
            if(start>=0)return Arrays.copyOfRange(frame,start,i);
            if((frame[i+prefix]&31)==wanted)start=i;
            i+=prefix-1;
        }
        return start>=0?Arrays.copyOfRange(frame,start,frame.length):null;
    }
    private void fail(Exception error){if(!stopped){stopped=true;closeWire(control);closeWire(video);listener.failed(error);}}
    private static void closeWire(Wire wire){if(wire!=null)try{wire.close();}catch(IOException ignored){}}
    @Override public void close(){stopped=true;closeWire(control);closeWire(video);worker.interrupt();}
}
