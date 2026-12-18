package android.content;
public class ClipData {
    public CharSequence text;
    private final ClipDescription d=new ClipDescription();
    public static ClipData newPlainText(CharSequence label,CharSequence text){
        ClipData c=new ClipData();c.text=text;return c;
    }
    public ClipDescription getDescription(){return d;}
}
