package cn.remoteminimal.mobile;

/** Local video viewport. Camera transforms never change the remote pointer. */
final class DesktopViewport {
    static final float MIN_ZOOM=1f,MAX_ZOOM=4f;
    private int viewWidth,viewHeight,videoWidth,videoHeight;
    private int baseWidth=1,baseHeight=1;
    private float zoom=1f,left,top;

    boolean configure(int width,int height,int sourceWidth,int sourceHeight){
        if(width<1||height<1||sourceWidth<1||sourceHeight<1)return false;
        if(width==viewWidth&&height==viewHeight&&sourceWidth==videoWidth&&sourceHeight==videoHeight)return false;
        float centerU=viewWidth>0?normalizedX((viewWidth-1)/2f):.5f;
        float centerV=viewHeight>0?normalizedY((viewHeight-1)/2f):.5f;
        viewWidth=width;viewHeight=height;videoWidth=sourceWidth;videoHeight=sourceHeight;
        float scale=Math.min(width/(float)sourceWidth,height/(float)sourceHeight);
        baseWidth=Math.max(1,Math.round(sourceWidth*scale));baseHeight=Math.max(1,Math.round(sourceHeight*scale));
        left=(width-1)/2f-centerU*Math.max(1,displayWidth()-1);
        top=(height-1)/2f-centerV*Math.max(1,displayHeight()-1);
        clamp();return true;
    }
    void transform(float factor,float oldFocusX,float oldFocusY,float focusX,float focusY){
        if(!Float.isFinite(factor)||factor<=0||viewWidth<1||viewHeight<1)return;
        float u=normalizedX(oldFocusX),v=normalizedY(oldFocusY);
        zoom=Math.max(MIN_ZOOM,Math.min(MAX_ZOOM,zoom*factor));
        left=focusX-u*Math.max(1,displayWidth()-1);top=focusY-v*Math.max(1,displayHeight()-1);
        clamp();
    }
    void reset(){zoom=1;left=0;top=0;clamp();}
    private void clamp(){
        left=displayWidth()<=viewWidth?(viewWidth-displayWidth())/2f:Math.max(viewWidth-displayWidth(),Math.min(0,left));
        top=displayHeight()<=viewHeight?(viewHeight-displayHeight())/2f:Math.max(viewHeight-displayHeight(),Math.min(0,top));
    }
    boolean contains(float px,float py){return px>=left&&py>=top&&px<left+displayWidth()&&py<top+displayHeight();}
    float normalizedX(float px){return (px-left)/Math.max(1,displayWidth()-1);}
    float normalizedY(float py){return (py-top)/Math.max(1,displayHeight()-1);}
    float screenX(float u){return left+u*Math.max(1,displayWidth()-1);}
    float screenY(float v){return top+v*Math.max(1,displayHeight()-1);}
    float displayWidth(){return baseWidth*zoom;}
    float displayHeight(){return baseHeight*zoom;}
    int baseWidth(){return baseWidth;}
    int baseHeight(){return baseHeight;}
    float zoom(){return zoom;}
    float left(){return left;}
    float top(){return top;}
}
