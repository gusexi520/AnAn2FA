package offline.anan.totp;

import android.content.Context;
import android.security.keystore.*;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.security.KeyStore;
import javax.crypto.*;

final class Vault {
    final AtomicFile file;
    static final String ALIAS="anan2fa.local.1";
    Vault(Context ctx){file=new AtomicFile(new File(ctx.getNoBackupFilesDir(),"accounts.bin"));}
    SecretKey key(boolean create) throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey current=(SecretKey)store.getKey(ALIAS,null);
        if(current!=null) return current;
        if(!create) throw new IOException();
        KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }
    List<Token> load() throws Exception {
        if(!file.getBaseFile().exists() && !new File(file.getBaseFile()+".bak").exists())return new ArrayList<>();
        return Token.unpack(Safe.open(key(false),Safe.read(file.openRead())));
    }
    void save(List<Token> items) throws Exception {
        byte[] packed=Token.pack(items);
        byte[] data=Safe.seal(key(!file.getBaseFile().exists()),packed);
        FileOutputStream out=file.startWrite();
        try{out.write(data);out.getFD().sync();file.finishWrite(out);}
        catch(Exception e){file.failWrite(out);throw e;}
        if(!Arrays.equals(data,Safe.read(file.openRead())))throw new IOException();
    }
}
