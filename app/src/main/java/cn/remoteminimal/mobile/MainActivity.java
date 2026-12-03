package cn.remoteminimal.mobile;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private final ExecutorService tasks = Executors.newCachedThreadPool();
    private ArrayList<Device> devices;
    private LinearLayout content;
    private Device downloading;
    private String downloadPath;
    private volatile boolean alive = true;
    private final Set<String> detecting = new HashSet<>();

    @Override public void onCreate(Bundle saved) { super.onCreate(saved); devices = Device.load(this); home(); }
    private void ui(Runnable action) { runOnUiThread(() -> { if (alive && !isFinishing()) action.run(); }); }
    private interface Work { void run() throws Exception; }
    private void work(Work action) { tasks.execute(() -> { try { action.run(); } catch (Exception error) { ui(() -> Ui.error(this,error)); } }); }
    private Wire connect(Device device) throws Exception { return new Wire(device.host,device.port,device.pin); }
    private void save() { Device.save(this,devices); }
    private void home() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setFitsSystemWindows(true); scroll.setBackgroundColor(Ui.PAPER);
        content = Ui.column(this); Ui.pad(this,content,22); scroll.addView(content); setContentView(scroll);
        content.addView(Ui.text(this,"REMOTE MINIMAL",13)); Ui.space(this,content,22);
        LinearLayout heading = Ui.row(this);
        heading.addView(Ui.heading(this,"我的电脑",28),new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(Ui.button(this,"＋",()->edit(null))); content.addView(heading);
        Ui.space(this,content,14); content.addView(Ui.text(this,"已保存设备  " + devices.size() + " 台",12));
        if (devices.isEmpty()) { Ui.space(this,content,50); content.addView(Ui.text(this,"添加电脑的 IPv4 或 IPv6 地址，手动检测后连接。",16)); }
        for (Device device : devices) {
            Ui.space(this,content,15);
            LinearLayout card = Ui.column(this); card.setBackground(Ui.background(Color.WHITE,Ui.dp(this,18)));
            TextView preview = Ui.heading(this,device.checked ? "进入桌面  ›" : "等待检测",24);
            preview.setGravity(Gravity.CENTER); preview.setTextColor(Color.WHITE);
            preview.setBackground(Ui.background(Ui.GREEN,Ui.dp(this,18)));
            card.addView(preview,new LinearLayout.LayoutParams(-1,Ui.dp(this,152)));
            preview.setOnClickListener(v->{ if (device.checked) pairing(device,false,false); else detect(device); });
            LinearLayout details = Ui.column(this); Ui.pad(this,details,14); card.addView(details);
            LinearLayout title = Ui.row(this); title.addView(Ui.heading(this,device.name,18),new LinearLayout.LayoutParams(0,-2,1));
            title.addView(Ui.button(this,"⋯",()->edit(device))); details.addView(title);
            details.addView(Ui.text(this,device.endpoint(),12));
            details.addView(Ui.text(this,device.result,12)); Ui.space(this,details,9);
            LinearLayout buttons = Ui.row(this);
            Button check = Ui.primary(this,detecting.contains(device.id)?"检测中…":"检测",()->detect(device));
            check.setEnabled(!detecting.contains(device.id));
            buttons.addView(check,new LinearLayout.LayoutParams(0,-2,1));
            buttons.addView(Ui.button(this,"文件",()->files(device,"")),new LinearLayout.LayoutParams(0,-2,1));
            buttons.addView(Ui.button(this,"重启",()->pairing(device,true,true)),new LinearLayout.LayoutParams(0,-2,1));
            buttons.addView(Ui.button(this,"关机",()->pairing(device,true,false)),new LinearLayout.LayoutParams(0,-2,1));
            details.addView(buttons); content.addView(card);
        }
        Ui.space(this,content,22); content.addView(Ui.primary(this,"＋ 添加电脑",()->edit(null)));
        Ui.space(this,content,12); content.addView(Ui.text(this,"手动检测连接 · TLS 加密传输",12));
    }
    private void edit(Device existing) {
        Device device = existing == null ? new Device() : existing;
        LinearLayout form = Ui.column(this); Ui.pad(this,form,20);
        EditText name = Ui.input(this,form,"设备名称",device.name);
        EditText host = Ui.input(this,form,"IP 地址 / DDNS 域名",device.host);
        host.setHint("例如 pc.example.com，端口单独填写");
        EditText port = Ui.input(this,form,"端口",String.valueOf(device.port)); port.setInputType(2);
        form.addView(Ui.text(this,"默认刷新率",13));
        Spinner fps = spinner(form,new String[]{"30 Hz","60 Hz","90 Hz","120 Hz"},index(new int[]{30,60,90,120},device.fps));
        form.addView(Ui.text(this,"默认分辨率",13));
        Spinner resolution = spinner(form,new String[]{"720p","1080p","2K"},index(new int[]{720,1080,1440},device.height));
        EditText bitrate = Ui.input(this,form,"目标码率 Mbps，0 为自动",String.valueOf(device.mbps)); bitrate.setInputType(2);
        if(existing!=null)form.addView(Ui.button(this,"忘记此设备已保存的配对码",()->{PairingStore.remove(this,device);Toast.makeText(this,"已忘记，下次操作时重新输入",Toast.LENGTH_SHORT).show();}));
        ScrollView scroll = new ScrollView(this); scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(existing == null?"添加电脑":"编辑电脑").setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton("保存",null)
            .setNeutralButton(existing == null?"":"删除",(d,w)->{if(existing!=null){PairingStore.remove(this,device);devices.remove(existing);save();home();}}).create();
        dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(button->{
            try {
                String address = Device.normalizeHost(host.getText().toString());
                int number = Integer.parseInt(port.getText().toString());
                int mbps = Integer.parseInt(bitrate.getText().toString());
                if(number<1||number>65535||mbps<0||mbps>50) throw new IOException("端口范围 1–65535，码率范围 0–50");
                if(!device.host.equals(address)||device.port!=number) {PairingStore.remove(this,device);device.pin="";}
                device.name=name.getText().toString().trim(); if(device.name.isEmpty()) device.name="我的电脑";
                device.host=address;device.port=number;device.height=new int[]{720,1080,1440}[resolution.getSelectedItemPosition()];
                device.fps=Math.min(new int[]{30,60,90,120}[fps.getSelectedItemPosition()],device.height==1440?60:120);
                device.mbps=mbps;device.checked=false;device.result="未检测";
                if(existing==null)devices.add(device);save();dialog.dismiss();home();
            } catch(Exception error){Ui.error(this,error);}
        }));dialog.show();
    }
    private int index(int[] values,int value){for(int i=0;i<values.length;i++)if(values[i]==value)return i;return 0;}
    private Spinner spinner(LinearLayout parent,String[] labels,int selected){
        Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels);
        spinner.setAdapter(adapter);spinner.setSelection(selected);parent.addView(spinner);Ui.space(this,parent,12);return spinner;
    }
    private void detect(Device device) {
        if(!detecting.add(device.id))return;device.checked=false;device.result="正在检测…";home();
        tasks.execute(()->{
            try(Wire wire=connect(device)){
                wire.request(1981,new byte[0],bytes->{});
                ui(()->{detecting.remove(device.id);device.checked=true;device.result="可以连接";home();});
            } catch(Wire.CertificateNeeded certificate){ui(()->{
                detecting.remove(device.id);device.result="待确认证书";home();
                new AlertDialog.Builder(this).setTitle("确认设备证书").setMessage(device.endpoint()+"\n请核对电脑端配对码输入框悬停提示中的 SHA-256 指纹\n\n"+certificate.fingerprint)
                    .setNegativeButton("取消",null).setPositiveButton("信任并检测",(d,w)->{device.pin=certificate.fingerprint;save();detect(device);}).show();
            });} catch(Exception error){ui(()->{detecting.remove(device.id);device.result="暂不可连接";home();Ui.error(this,error);});}
        });
    }
    private boolean trusted(Device device){if(device.pin.isEmpty()){Toast.makeText(this,"请先检测连接并确认设备证书",Toast.LENGTH_LONG).show();return false;}return true;}
    private interface PairedAction { void run(String code); }
    private void usePairing(Device device,PairedAction action){
        if(!trusted(device))return;
        String saved=PairingStore.load(this,device);
        if(saved.isEmpty())promptPairing(device,action,"");else verifyPairing(device,saved,action);
    }
    private void promptPairing(Device device,PairedAction action,String message){
        LinearLayout form=Ui.column(this);Ui.pad(this,form,20);
        form.addView(Ui.text(this,message.isEmpty()?"验证后加密记住配对码，失效时才需要重新输入。":message,14));
        EditText code=Ui.input(this,form,"电脑配对码","");code.setInputType(129);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("配对 "+device.name).setView(form)
            .setNegativeButton("取消",null).setPositiveButton("验证并记住",null).create();
        dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(button->{try{
            String text=code.getText().toString().trim();Wire.token(text);dialog.dismiss();verifyPairing(device,text,action);
        }catch(Exception error){Ui.error(this,error);}}));dialog.show();
    }
    private void verifyPairing(Device device,String code,PairedAction action){
        ProgressDialog progress=ProgressDialog.show(this,"验证配对码","正在连接电脑…",true,false);
        tasks.execute(()->{
            try(Wire wire=connect(device)){
                wire.checkPairing(code);
                String warning="";
                try{PairingStore.save(this,device,code);}catch(Exception error){warning="已验证，但无法加密保存配对码";}
                final String note=warning;
                ui(()->{progress.dismiss();if(!note.isEmpty())Toast.makeText(this,note,Toast.LENGTH_LONG).show();action.run(code);});
            }catch(Wire.PairingRejected error){PairingStore.remove(this,device);ui(()->{progress.dismiss();promptPairing(device,action,"配对码不正确或已刷新，请输入当前配对码。");});}
            catch(Exception error){ui(()->{progress.dismiss();Ui.error(this,error);});}
        });
    }
    private void pairing(Device device,boolean power,boolean restart){
        if(power){new AlertDialog.Builder(this).setTitle(restart?"重启电脑":"关闭电脑")
            .setMessage("对「"+device.name+"」执行"+(restart?"重启":"关机")+"，请先保存电脑上的文件。")
            .setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->usePairing(device,code->power(device,restart,code))).show();}
        else usePairing(device,code->{try{Intent intent=new Intent(this,MonitorActivity.class);intent.putExtra("device",device.json().toString());intent.putExtra("pairing",code);startActivity(intent);}catch(Exception error){Ui.error(this,error);}});
    }
    private void power(Device device,boolean restart,String code){
        work(()->{try(Wire wire=connect(device)){wire.request(restart?114:113,Wire.token(code),bytes->{});}
            catch(Wire.PairingRejected error){PairingStore.remove(this,device);ui(()->usePairing(device,fresh->power(device,restart,fresh)));return;}
            ui(()->{device.checked=false;device.result="未检测";home();Toast.makeText(this,"请求已提交，电脑将在 30 秒后执行",Toast.LENGTH_LONG).show();});});
    }
    private void files(Device device,String path){
        usePairing(device,code->filesPaired(device,path,code));
    }
    private void filesPaired(Device device,String path,String code){
        work(()->{ArrayList<String> names=new ArrayList<>();ArrayList<Boolean> directories=new ArrayList<>();
            try(Wire wire=connect(device)){wire.fileRequest(path.isEmpty()?1:2,path.getBytes("UTF-8"),code,bytes->{
                if(path.isEmpty()){for(String drive:new String(bytes,"UTF-8").split(",")){names.add(drive+":\\");directories.add(true);}}
                else {if(bytes.length<2)throw new IOException("目录响应无效");names.add(new String(bytes,1,bytes.length-1,"UTF-8"));directories.add(bytes[0]!=0);}
            });}catch(Wire.PairingRejected error){PairingStore.remove(this,device);ui(()->files(device,path));return;}
            ui(()->{
                String[] labels=new String[names.size()];for(int i=0;i<labels.length;i++)labels[i]=(directories.get(i)?"▣  ":"↓  ")+names.get(i);
                new AlertDialog.Builder(this).setTitle(path.isEmpty()?device.name+" · 磁盘":path)
                    .setItems(labels,(dialog,which)->{String target=path+names.get(which);if(directories.get(which))files(device,target.endsWith("\\")?target:target+"\\");else chooseDownload(device,target,names.get(which));})
                    .setNegativeButton("关闭",null).setNeutralButton("上一级",(d,w)->{String trimmed=path.replaceAll("\\\\$","");int slash=trimmed.lastIndexOf('\\');files(device,slash<0?"":trimmed.substring(0,slash+1));}).show();
            });
        });
    }
    private void chooseDownload(Device device,String path,String name){
        downloading=device;downloadPath=path;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.setType("application/octet-stream");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(intent,40);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=40||result!=RESULT_OK||data==null||downloading==null)return;
        Device device=downloading;String path=downloadPath;Uri destination=data.getData();downloading=null;
        usePairing(device,code->download(device,path,destination,code));
    }
    private void download(Device device,String path,Uri destination,String code){
        ProgressDialog progress=ProgressDialog.show(this,"下载文件","正在加密传输…",true,false);
        tasks.execute(()->{OutputStream[] output={null};try(Wire wire=connect(device)){
            long[] size={-1,0};
            wire.fileRequest(4,path.getBytes("UTF-8"),code,bytes->{if(size[0]<0){
                if(bytes.length!=8)throw new IOException("文件长度无效");size[0]=Wire.wrap(bytes).getLong();if(size[0]<0)throw new IOException("文件过大");
                // Do not truncate a local destination before remote authorization succeeds.
                output[0]=getContentResolver().openOutputStream(destination);if(output[0]==null)throw new IOException("无法打开目标文件");
            }else{if(bytes.length>size[0]-size[1])throw new IOException("文件数据超长");output[0].write(bytes);size[1]+=bytes.length;}});
            if(size[0]!=size[1]||size[0]<0)throw new IOException("下载不完整");
            output[0].close();output[0]=null;
            ui(()->{progress.dismiss();Toast.makeText(this,"下载完成",Toast.LENGTH_LONG).show();});
        }catch(Wire.PairingRejected error){PairingStore.remove(this,device);ui(()->{progress.dismiss();usePairing(device,fresh->download(device,path,destination,fresh));});}
        catch(Exception error){ui(()->{progress.dismiss();Ui.error(this,error);});}
        finally{if(output[0]!=null)try{output[0].close();}catch(Exception ignored){}}});
    }
    @Override protected void onDestroy(){alive=false;tasks.shutdownNow();super.onDestroy();}
    @Override protected void onResume(){
        super.onResume();
        if(devices==null)return;
        for(Device saved:Device.load(this))for(Device current:devices)if(saved.id.equals(current.id)){
            current.fps=saved.fps;current.height=saved.height;current.mbps=saved.mbps;
        }
    }
}
