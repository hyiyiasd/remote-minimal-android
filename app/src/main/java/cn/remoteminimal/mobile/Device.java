package cn.remoteminimal.mobile;

import android.content.*;
import org.json.*;
import java.util.*;

public final class Device {
    public static String normalizeHost(String input) throws Exception {
        String host=input.trim();
        if(host.startsWith("[")&&host.endsWith("]"))host=host.substring(1,host.length()-1);
        if(host.contains(":")){if(!(java.net.InetAddress.getByName(host) instanceof java.net.Inet6Address))throw new java.io.IOException("IPv6 地址无效");return host.toLowerCase(Locale.ROOT);}
        if(host.matches("[0-9.]+")){
            String[] parts=host.split("\\.",-1);if(parts.length!=4)throw new java.io.IOException("IPv4 地址无效");
            for(String part:parts)if(part.isEmpty()||part.length()>3||Integer.parseInt(part)>255)throw new java.io.IOException("IPv4 地址无效");
            return java.net.InetAddress.getByName(host).getHostAddress();
        }
        if(host.endsWith("."))host=host.substring(0,host.length()-1);
        host=java.net.IDN.toASCII(host,java.net.IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        if(host.length()>253||!host.matches("[a-z0-9.-]+")||!host.contains("."))throw new java.io.IOException("请输入有效的 IP 地址或域名");
        for(String label:host.split("\\.",-1))if(label.isEmpty()||label.length()>63||label.startsWith("-")||label.endsWith("-"))throw new java.io.IOException("域名无效");
        return host;
    }
    public String id = UUID.randomUUID().toString(), name = "我的电脑", host = "", pin = "";
    public int port = 9527, fps = 60, height = 1080, mbps = 0;
    public boolean checked = false;
    public String result = "未检测";
    public String endpoint() { return (host.contains(":") ? "[" + host + "]" : host) + ":" + port; }
    public byte[] options() {
        return Wire.buffer(4).putShort((short)height).put((byte)Math.min(fps, height == 1440 ? 60 : 120)).put((byte)mbps).array();
    }
    public JSONObject json() throws JSONException {
        return new JSONObject().put("id", id).put("name", name).put("host", host).put("pin", pin)
            .put("port", port).put("fps", fps).put("height", height).put("mbps", mbps);
    }
    public static Device parse(JSONObject object) throws JSONException {
        Device device = new Device();
        device.id = object.getString("id"); device.name = object.getString("name");
        device.host = object.getString("host"); device.pin = object.optString("pin");
        device.port = object.optInt("port", 9527); device.fps = object.optInt("fps", 60);
        device.height = object.optInt("height", 1080); device.mbps = object.optInt("mbps", 0);
        return device;
    }
    public static ArrayList<Device> load(Context context) {
        ArrayList<Device> devices = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(context.getSharedPreferences("devices", 0).getString("list", "[]"));
            for (int i = 0; i < array.length(); i++) devices.add(parse(array.getJSONObject(i)));
        } catch (JSONException ignored) { }
        return devices;
    }
    public static void save(Context context, List<Device> devices) {
        JSONArray array = new JSONArray();
        try { for (Device device : devices) array.put(device.json()); }
        catch (JSONException error) { throw new IllegalStateException(error); }
        if (!context.getSharedPreferences("devices", 0).edit().putString("list", array.toString()).commit())
            throw new IllegalStateException("无法保存设备");
    }
}
