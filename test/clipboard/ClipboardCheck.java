package offline.anan.totp;
import android.content.*;
import android.os.Handler;
public class ClipboardCheck {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        ClipboardManager cb=new ClipboardManager();
        Token t=new Token("Demo","sample","jbsw y3dp-ehpk3pxp","SHA1",6,30,false);
        check(SecretClipboard.put(cb,t.key));
        check("JBSWY3DPEHPK3PXP".contentEquals(cb.current.text));
        check(cb.current.getDescription().getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE));
        Handler.advance(29999);SecretClipboard.onFocus();check(cb.current!=null);
        Handler.advance(1);check(cb.current==null);
        check(SecretClipboard.put(cb,t.key));
        Handler.advance(20000);check(SecretClipboard.put(cb,"AAAAAAAA"));
        Handler.advance(10000);check("AAAAAAAA".contentEquals(cb.current.text));
        Handler.advance(20000);check(cb.current==null);
        check(SecretClipboard.put(cb,t.key));
        cb.setPrimaryClip(ClipData.newPlainText("Other","unrelated"));
        Handler.advance(30000);check("unrelated".contentEquals(cb.current.text));
        check(SecretClipboard.put(cb,t.key));cb.background=true;
        Handler.advance(30000);check(cb.current!=null);
        cb.background=false;SecretClipboard.onFocus();check(cb.current==null);
        check(SecretClipboard.put(cb,t.key));cb.background=true;
        Handler.advance(30000);cb.setPrimaryClip(ClipData.newPlainText("OTP","123456"));
        cb.background=false;SecretClipboard.onFocus();check("123456".contentEquals(cb.current.text));
        cb.denied=true;check(!SecretClipboard.put(cb,t.key));check(!SecretClipboard.put(null,t.key));
        System.out.println("PASS clipboard simulation: full key, sensitive flag, expiry, repeat, replacement, background, denied write");
    }
}
