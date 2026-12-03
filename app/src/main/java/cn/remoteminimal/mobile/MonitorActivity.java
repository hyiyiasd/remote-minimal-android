package cn.remoteminimal.mobile;

import android.app.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;

public final class MonitorActivity extends Activity implements SurfaceHolder.Callback {
    private Device device;
    private String pairing;
    private MonitorSession session;
    private SurfaceView screen;
    private RemoteCursor cursor;
    private FrameLayout stage;
    private TextView status;
    private FloatingMouse mousePanel;
    private float x=.5f,y=.5f;
    private int videoWidth=16,videoHeight=9;
    private final DesktopViewport viewport=new DesktopViewport();
    private final Handler touchHandler=new Handler();
    private ScreenTouch screenTouch;
    private final Runnable longPress=()->{if(screenTouch!=null)screenTouch.longPress();};
    private static final int MOUSE_WIDTH=72,MOUSE_HEIGHT=83;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        try{device=Device.parse(new JSONObject(getIntent().getStringExtra("device")));pairing=getIntent().getStringExtra("pairing");}
        catch(Exception error){Ui.error(this,error);finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        LinearLayout root=Ui.row(this);root.setBackgroundColor(Color.rgb(21,37,30));
        stage=new MonitorStage();root.addView(stage,new LinearLayout.LayoutParams(0,-1,1));
        screen=new SurfaceView(this);screen.getHolder().addCallback(this);stage.addView(screen,new FrameLayout.LayoutParams(-1,-1,Gravity.TOP|Gravity.LEFT));
        screen.setPivotX(0);screen.setPivotY(0);
        View touchLayer=new View(this);touchLayer.setClickable(true);
        touchLayer.setContentDescription("远程画面，双指捏合缩放并拖动画面，鼠标模式下单指触屏不操作电脑");
        stage.addView(touchLayer,new FrameLayout.LayoutParams(-1,-1));
        cursor=new RemoteCursor(this);
        cursor.setVisibility(View.INVISIBLE);
        stage.addView(cursor,new FrameLayout.LayoutParams(Ui.dp(this,16),Ui.dp(this,21)));
        status=Ui.text(this,"正在连接…",11);status.setTextColor(0xcceff9f0);Ui.pad(this,status,6);status.setBackground(Ui.background(0x6511291f,8));
        FrameLayout.LayoutParams stats=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);stats.setMargins(8,8,8,8);stage.addView(status,stats);
        LinearLayout rail=Ui.column(this);rail.setGravity(Gravity.CENTER);Ui.pad(this,rail,4);root.addView(rail,new LinearLayout.LayoutParams(Ui.dp(this,64),-1));
        rail.addView(tool("‹\n返回",this::finish),new LinearLayout.LayoutParams(-1,0,1));
        rail.addView(tool("◉\n鼠标",this::mouse),new LinearLayout.LayoutParams(-1,0,1));
        rail.addView(tool("⚙\n设置",this::settings),new LinearLayout.LayoutParams(-1,0,1));
        rail.addView(tool("×\n断开",this::finish),new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        screenTouch=new ScreenTouch(ViewConfiguration.get(this).getScaledTouchSlop(),new ScreenTouch.Output(){
            public void move(float px,float py){
                x=Math.max(0,Math.min(1,viewport.normalizedX(px)));y=Math.max(0,Math.min(1,viewport.normalizedY(py)));
                updateCursor();if(session!=null)session.input(0,4,x,y);
            }
            public void button(boolean down){if(session!=null)session.input(down?2:3,0,x,y);}
        });
        touchLayer.setOnTouchListener((view,event)->{
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_CANCEL){cancelScreenTouch();return true;}
            if(action==MotionEvent.ACTION_DOWN){
                boolean allowed=mousePanel==null&&viewport.contains(event.getX(),event.getY());
                screenTouch.down(event.getX(),event.getY(),allowed);
                if(allowed)touchHandler.postDelayed(longPress,ViewConfiguration.getLongPressTimeout());
            }else if(action==MotionEvent.ACTION_MOVE)screenTouch.move(event.getX(),event.getY());
            else if(action==MotionEvent.ACTION_UP){touchHandler.removeCallbacks(longPress);screenTouch.up(event.getX(),event.getY());}
            return true;
        });
        screen.setOnGenericMotionListener((view,event)->false);
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fit());
    }
    private Button tool(String label,Runnable action){Button button=Ui.button(this,label,action);button.setTextSize(11);button.setTextColor(0xffd2e3d6);button.setBackgroundColor(Color.TRANSPARENT);return button;}
    private void fit(){
        if(stage.getWidth()==0||stage.getHeight()==0)return;
        if(viewport.configure(stage.getWidth(),stage.getHeight(),videoWidth,videoHeight)){
            cancelScreenTouch();
            screen.setLayoutParams(new FrameLayout.LayoutParams(viewport.baseWidth(),viewport.baseHeight(),Gravity.TOP|Gravity.LEFT));
        }
        applyViewport();
    }
    private void applyViewport(){
        screen.setScaleX(viewport.zoom());screen.setScaleY(viewport.zoom());
        screen.setTranslationX(viewport.left());screen.setTranslationY(viewport.top());
        updateCursor();
    }
    private void updateCursor(){
        if(cursor==null||stage.getWidth()==0||stage.getHeight()==0)return;
        float pointerX=viewport.screenX(x),pointerY=viewport.screenY(y);
        cursor.setX(pointerX);
        cursor.setY(pointerY);
        if(mousePanel!=null){
            // The pointer is at the panel's upper-left. Near an edge keep the
            // buttons on-screen without limiting the remote pointer's range.
            int panelWidth=mousePanel.getWidth()>0?mousePanel.getWidth():Ui.dp(this,MOUSE_WIDTH);
            int panelHeight=mousePanel.getHeight()>0?mousePanel.getHeight():Ui.dp(this,MOUSE_HEIGHT);
            mousePanel.setX(Math.max(0,Math.min(stage.getWidth()-panelWidth,pointerX)));
            mousePanel.setY(Math.max(0,Math.min(stage.getHeight()-panelHeight,pointerY)));
        }
    }
    private void movePointer(float dx,float dy){
        if(stage.getWidth()==0||stage.getHeight()==0)return;
        x=Math.max(0,Math.min(1,x+dx/Math.max(1,viewport.displayWidth()-1)));
        y=Math.max(0,Math.min(1,y+dy/Math.max(1,viewport.displayHeight()-1)));
        updateCursor();
        if(session!=null)session.input(0,4,x,y);
    }
    @Override public void surfaceCreated(SurfaceHolder holder){
        if(session!=null)return;
        session=new MonitorSession(device,pairing,holder.getSurface(),new MonitorSession.Listener(){
            public void display(int width,int height){runOnUiThread(()->{videoWidth=width;videoHeight=height;fit();if(session!=null)session.input(0,4,x,y);});}
            public void status(String text){runOnUiThread(()->status.setText((videoHeight==1440?"2K":videoHeight+"p")+" · "+text));}
            public void failed(Exception error){if(error instanceof Wire.PairingRejected)PairingStore.remove(MonitorActivity.this,device);runOnUiThread(()->{if(!isFinishing())new AlertDialog.Builder(MonitorActivity.this).setTitle("监控已停止").setMessage(error.getMessage()).setPositiveButton("返回",(d,w)->finish()).setCancelable(false).show();});}
        });
    }
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){}
    @Override public void surfaceDestroyed(SurfaceHolder holder){if(session!=null){session.close();session=null;}}
    private void mouse(){
        cancelScreenTouch();
        if(mousePanel!=null){closeMouse();return;}
        mousePanel=new FloatingMouse(this,new FloatingMouse.Actions(){
            public void button(int index,boolean down){if(session!=null)session.input(down?2:3,index,x,y);}
            public void wheel(int delta){if(session!=null)session.scroll(delta,x,y);}
            public void move(float dx,float dy){movePointer(dx,dy);}
            public void close(){closeMouse();}
        });
        FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(Ui.dp(this,MOUSE_WIDTH),Ui.dp(this,MOUSE_HEIGHT),Gravity.TOP|Gravity.LEFT);
        stage.addView(mousePanel,position);
        cursor.setVisibility(View.VISIBLE);
        cursor.bringToFront();
        updateCursor();
        mousePanel.post(this::updateCursor);
    }
    private void closeMouse(){
        if(mousePanel!=null){stage.removeView(mousePanel);mousePanel=null;}
        cursor.setVisibility(View.INVISIBLE);
    }
    private void settings(){
        LinearLayout panel=Ui.column(this);Ui.pad(this,panel,20);
        panel.addView(Ui.button(this,"恢复画面大小",()->{viewport.reset();applyViewport();}));
        panel.addView(Ui.text(this,"刷新率",14));
        Spinner fps=spinner(panel,new String[]{"30 Hz","60 Hz","90 Hz","120 Hz"},device.fps==30?0:device.fps==60?1:device.fps==90?2:3);
        panel.addView(Ui.text(this,"分辨率",14));Spinner resolution=spinner(panel,new String[]{"720p","1080p","2K"},device.height==720?0:device.height==1080?1:2);
        EditText bitrate=Ui.input(this,panel,"目标码率 Mbps，0 为自动",String.valueOf(device.mbps));bitrate.setInputType(2);
        panel.addView(Ui.text(this,"2K 支持 30 / 60 Hz，实际帧率取决于设备和网络。",12));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("画面设置").setView(panel).setNegativeButton("取消",null).setPositiveButton("应用",null).create();
        dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(button->{try{
            int mbps=Integer.parseInt(bitrate.getText().toString());if(mbps<0||mbps>50)throw new IllegalArgumentException("码率范围为 0–50 Mbps");
            device.height=new int[]{720,1080,1440}[resolution.getSelectedItemPosition()];device.fps=Math.min(new int[]{30,60,90,120}[fps.getSelectedItemPosition()],device.height==1440?60:120);device.mbps=mbps;
            java.util.ArrayList<Device> saved=Device.load(this);for(int i=0;i<saved.size();i++)if(saved.get(i).id.equals(device.id))saved.set(i,device);Device.save(this,saved);
            if(session!=null)session.settings();dialog.dismiss();
        }catch(Exception error){Ui.error(this,error);}}));dialog.show();
    }
    private Spinner spinner(LinearLayout parent,String[] values,int selected){Spinner spinner=new Spinner(this);spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,values));spinner.setSelection(selected);parent.addView(spinner);Ui.space(this,parent,12);return spinner;}
    private void cancelScreenTouch(){touchHandler.removeCallbacks(longPress);if(screenTouch!=null)screenTouch.cancel();}
    private final class MonitorStage extends FrameLayout {
        private final ScaleGestureDetector detector;
        private boolean viewportGesture,allowViewportGesture,focusValid;
        private float focusX,focusY,eventScale=1;
        MonitorStage(){
            super(MonitorActivity.this);
            detector=new ScaleGestureDetector(MonitorActivity.this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                @Override public boolean onScale(ScaleGestureDetector value){eventScale=value.getScaleFactor();return true;}
            });
            detector.setQuickScaleEnabled(false);detector.setStylusScaleEnabled(false);
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                viewportGesture=focusValid=false;
                allowViewportGesture=mousePanel==null||event.getX()<mousePanel.getX()||event.getY()<mousePanel.getY()
                    ||event.getX()>=mousePanel.getX()+mousePanel.getWidth()||event.getY()>=mousePanel.getY()+mousePanel.getHeight();
            }
            if(allowViewportGesture&&!viewportGesture&&event.getPointerCount()>1){
                viewportGesture=true;
                // Cancel the child stream, then own the rest until ALL fingers lift.
                MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();cancelScreenTouch();
                if(mousePanel!=null)mousePanel.releaseAll();
            }
            eventScale=1;detector.onTouchEvent(event);
            if(!viewportGesture)return super.dispatchTouchEvent(event);
            int excluded=action==MotionEvent.ACTION_POINTER_UP?event.getActionIndex():-1,count=0;
            float px=0,py=0;
            for(int i=0;i<event.getPointerCount();i++)if(i!=excluded){px+=event.getX(i);py+=event.getY(i);count++;}
            if(count>=2&&action!=MotionEvent.ACTION_CANCEL&&action!=MotionEvent.ACTION_UP){
                px/=count;py/=count;
                if(focusValid&&action==MotionEvent.ACTION_MOVE){viewport.transform(eventScale,focusX,focusY,px,py);applyViewport();}
                focusX=px;focusY=py;focusValid=true;
            }else focusValid=false;
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)viewportGesture=focusValid=false;
            return true;
        }
    }
    @Override public void onPause(){cancelScreenTouch();if(mousePanel!=null)mousePanel.releaseAll();if(session!=null){session.close();session=null;}super.onPause();if(!isFinishing())finish();}
    @Override public void onDestroy(){cancelScreenTouch();if(session!=null)session.close();pairing=null;super.onDestroy();}
}
