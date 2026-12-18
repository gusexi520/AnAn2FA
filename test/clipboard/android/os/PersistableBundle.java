package android.os;
public class PersistableBundle {
    private final java.util.Map<String,Object> values=new java.util.HashMap<>();
    public void putBoolean(String k,boolean v){values.put(k,v);}
    public void putString(String k,String v){values.put(k,v);}
    public String getString(String k){return (String)values.get(k);}
    public boolean getBoolean(String k){return Boolean.TRUE.equals(values.get(k));}
}
