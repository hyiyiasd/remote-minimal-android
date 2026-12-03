package cn.remoteminimal.mobile;

/** Single-finger direct input. A second finger cancels a pending tap before it is sent. */
final class ScreenTouch {
    interface Output {void move(float px,float py);void button(boolean down);}
    private final float slop;
    private final Output output;
    private boolean tracking,pressed;
    private float startX,startY;
    ScreenTouch(float slop,Output output){this.slop=slop;this.output=output;}
    void down(float px,float py,boolean allowed){
        cancel();tracking=allowed;startX=px;startY=py;
    }
    private void press(){if(tracking&&!pressed){output.move(startX,startY);output.button(true);pressed=true;}}
    void longPress(){press();}
    void move(float px,float py){
        if(!tracking)return;
        if(!pressed&&Math.hypot(px-startX,py-startY)>slop)press();
        if(pressed)output.move(px,py);
    }
    void up(float px,float py){
        if(!tracking)return;
        if(pressed){output.move(px,py);output.button(false);}
        else{output.move(px,py);output.button(true);output.button(false);}
        tracking=pressed=false;
    }
    void cancel(){if(pressed)output.button(false);tracking=pressed=false;}
}
