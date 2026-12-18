package offline.anan.totp;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.os.SystemClock;
import java.util.UUID;

/** Main thread only. Cleanup stores a random per-copy marker, never the key or activity. */
final class SecretClipboard {
    private static final String MARK="offline.anan.totp.copy_id";
    private static final long TTL=30_000L;
    private static final Handler handler=new Handler(Looper.getMainLooper());
    private static String marker;
    private static long expiry;
    private static Runnable cleanup;

    static boolean put(ClipboardManager clipboard,String key){
        if(clipboard==null || key==null || key.isEmpty())return false;
        String id=UUID.randomUUID().toString();
        ClipData clip=ClipData.newPlainText("验证器密钥",key);
        PersistableBundle extras=new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
        extras.putString(MARK,id);
        clip.getDescription().setExtras(extras);
        try{clipboard.setPrimaryClip(clip);}
        catch(RuntimeException denied){return false;}
        if(cleanup!=null)handler.removeCallbacks(cleanup);
        marker=id;
        expiry=SystemClock.elapsedRealtime()+TTL;
        cleanup=()->expire(clipboard);
        handler.postDelayed(cleanup,TTL);
        return true;
    }
    static void onFocus(){
        if(cleanup!=null && SystemClock.elapsedRealtime()>=expiry)cleanup.run();
    }
    private static void expire(ClipboardManager clipboard){
        if(marker==null || SystemClock.elapsedRealtime()<expiry)return;
        try{
            // A background app may get null. Retry on focus without reading clipboard text.
            ClipDescription desc=clipboard.getPrimaryClipDescription();
            if(desc==null)return;
            PersistableBundle extras=desc.getExtras();
            if(extras!=null && marker.equals(extras.getString(MARK)))clipboard.clearPrimaryClip();
            handler.removeCallbacks(cleanup);
            cleanup=null;
            marker=null;
        }catch(RuntimeException denied){/* retry when a window is focused again */}
    }
}
