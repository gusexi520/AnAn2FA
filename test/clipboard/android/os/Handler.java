package android.os;
public class Handler {
    private static Runnable task;
    private static long at;
    public Handler(Looper looper){}
    public void removeCallbacks(Runnable r){if(task==r)task=null;}
    public boolean postDelayed(Runnable r,long ms){
        if(task!=null)throw new AssertionError("duplicate timer");
        task=r;at=SystemClock.time+ms;return true;
    }
    public static void advance(long ms){
        SystemClock.time+=ms;
        if(task!=null&&SystemClock.time>=at){Runnable r=task;task=null;r.run();}
    }
}
