package android.content;
public class ClipboardManager {
    public ClipData current;
    public boolean background,denied;
    public void setPrimaryClip(ClipData c){
        if(denied)throw new SecurityException();
        current=c;
    }
    public ClipDescription getPrimaryClipDescription(){
        return current==null||background?null:current.getDescription();
    }
    public void clearPrimaryClip(){current=null;}
}
