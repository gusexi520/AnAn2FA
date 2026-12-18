package android.content;
import android.os.PersistableBundle;
public class ClipDescription {
    public static final String EXTRA_IS_SENSITIVE="android.content.extra.IS_SENSITIVE";
    private PersistableBundle extras;
    public PersistableBundle getExtras(){return extras;}
    public void setExtras(PersistableBundle e){extras=e;}
}
