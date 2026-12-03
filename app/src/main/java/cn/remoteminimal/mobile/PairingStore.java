package cn.remoteminimal.mobile;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.security.MessageDigest;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Pairing credentials encrypted with a non-exportable Android Keystore key. */
final class PairingStore {
    private static final String ALIAS="remote-minimal-pairing-v1";
    private static String identity(Device device) throws Exception {
        byte[] bytes=(device.id+"|"+device.host+"|"+device.port+"|"+device.pin).getBytes("UTF-8");
        return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes),Base64.NO_WRAP);
    }
    private static synchronized SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    static String load(Context context,Device device) {
        try {
            String id=identity(device),stored=context.getSharedPreferences("pairings",0).getString(id,"");
            if(stored.isEmpty())return "";
            String[] parts=stored.split(":",-1);if(parts.length!=2)return "";
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            cipher.updateAAD(id.getBytes("UTF-8"));
            String code=new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),"UTF-8");
            Wire.token(code);return code;
        }catch(Exception error){return "";}
    }
    static void save(Context context,Device device,String code) throws Exception {
        Wire.token(code);String id=identity(device);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());cipher.updateAAD(id.getBytes("UTF-8"));
        String stored=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+
            Base64.encodeToString(cipher.doFinal(code.getBytes("UTF-8")),Base64.NO_WRAP);
        if(!context.getSharedPreferences("pairings",0).edit().putString(id,stored).commit())throw new java.io.IOException("无法保存配对码");
    }
    static void remove(Context context,Device device) {
        try{context.getSharedPreferences("pairings",0).edit().remove(identity(device)).commit();}catch(Exception ignored){}
    }
}
