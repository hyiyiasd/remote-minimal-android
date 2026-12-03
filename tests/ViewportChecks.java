package cn.remoteminimal.mobile;

import java.util.ArrayList;

/** JVM regression tests for camera mapping and remote-input suppression. */
public final class ViewportChecks {
    static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void near(float actual,float expected,String message){if(Math.abs(actual-expected)>.002f)throw new AssertionError(message+": "+actual+" != "+expected);}
    static final class Recorder implements ScreenTouch.Output {
        final ArrayList<String> events=new ArrayList<>();
        float x=.5f,y=.5f;
        public void move(float px,float py){x=px;y=py;events.add("move");}
        public void button(boolean down){events.add(down?"down":"up");}
    }
    public static void main(String[] args){
        DesktopViewport viewport=new DesktopViewport();
        require(viewport.configure(1440,900,1920,1080),"Initial layout not configured");
        near(viewport.displayWidth(),1440,"Fitted width");near(viewport.displayHeight(),810,"Fitted height");
        near(viewport.top(),45,"Letterbox offset");
        require(!viewport.contains(100,10)&&viewport.contains(100,100),"Letterbox hit test");
        near(viewport.normalizedX(viewport.screenX(.73f)),.73f,"X inverse mapping");
        near(viewport.normalizedY(viewport.screenY(.21f)),.21f,"Y inverse mapping");
        viewport.configure(1000,600,1920,1152);
        float anchorX=viewport.normalizedX(400),anchorY=viewport.normalizedY(300);
        viewport.transform(2,400,300,400,300);
        near(viewport.zoom(),2,"Pinch scale");
        near(viewport.screenX(anchorX),400,"Pinch X focal point moved");
        near(viewport.screenY(anchorY),300,"Pinch Y focal point moved");
        float left=viewport.left(),top=viewport.top();
        viewport.transform(1,400,300,450,280);
        near(viewport.left(),left+50,"Two-finger horizontal pan");near(viewport.top(),top-20,"Two-finger vertical pan");
        near(viewport.screenX(anchorX),450,"Panned anchor X");near(viewport.screenY(anchorY),280,"Panned anchor Y");
        viewport.transform(1,0,0,100000,100000);
        near(viewport.left(),0,"Pan past top-left");near(viewport.top(),0,"Pan past top-left Y");
        viewport.transform(1,0,0,-100000,-100000);
        near(viewport.left(),1000-viewport.displayWidth(),"Pan past bottom-right");
        near(viewport.top(),600-viewport.displayHeight(),"Pan past bottom-right Y");
        float zoom=viewport.zoom();viewport.transform(Float.NaN,0,0,0,0);near(viewport.zoom(),zoom,"NaN scale accepted");
        viewport.transform(100,500,300,500,300);near(viewport.zoom(),4,"Maximum zoom");
        float centerX=viewport.normalizedX(499.5f),centerY=viewport.normalizedY(299.5f);
        viewport.configure(2000,1200,1920,1152);
        near(viewport.normalizedX(999.5f),centerX,"Resize lost center X");near(viewport.normalizedY(599.5f),centerY,"Resize lost center Y");
        require(!viewport.configure(2000,1200,1920,1152),"Unchanged layout reconfigured");
        viewport.transform(.0001f,1000,600,1000,600);near(viewport.zoom(),1,"Minimum zoom");
        viewport.reset();near(viewport.left(),0,"Reset left");near(viewport.top(),0,"Reset top");

        Recorder output=new Recorder();ScreenTouch touch=new ScreenTouch(8,output);
        touch.down(10,20,false);touch.move(500,400);touch.longPress();touch.up(500,400);
        require(output.events.isEmpty(),"Background touch in virtual mouse mode emitted input");
        near(output.x,.5f,"Virtual pointer teleported from background touch");
        touch.down(40,50,true);
        require(output.events.isEmpty(),"First pinch finger sent premature mouse input");
        touch.cancel();touch.move(300,300);touch.up(300,300);
        require(output.events.isEmpty(),"Pinch cancellation or remaining finger clicked remotely");
        touch.down(40,50,true);touch.up(40,50);
        require(output.events.toString().equals("[move, down, up]"),"Single-finger tap sequence");
        output.events.clear();touch.down(100,100,true);touch.move(130,140);touch.up(150,160);
        require(output.events.toString().equals("[move, down, move, move, up]"),"Direct drag sequence");
        near(output.x,150,"Direct drag final X");near(output.y,160,"Direct drag final Y");
        output.events.clear();touch.down(100,100,true);touch.longPress();touch.cancel();touch.up(200,200);
        require(output.events.toString().equals("[move, down, up]"),"Canceled long press stuck or generated another click");
        System.out.println("PASS letterboxing, focal-point zoom, pan bounds, resize, inverse coordinates and reset");
        System.out.println("PASS virtual-mouse screen isolation, pinch cancellation, tail suppression, direct tap/drag and button release");
    }
}
