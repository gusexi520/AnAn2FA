package offline.anan.totp;

import android.app.Activity;
import android.os.*;
import android.content.Intent;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.hardware.Camera;
import com.google.zxing.PlanarYUVLuminanceSource;
import java.util.*;
import java.util.concurrent.*;

@SuppressWarnings("deprecation")
public final class Scan extends Activity implements SurfaceHolder.Callback {
    Camera camera;
    SurfaceView surface;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    boolean active;
    public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xff102634);
        TextView title=new TextView(this);
        title.setText("扫描账号二维码或 Google 迁移码");
        title.setTextSize(17);title.setTextColor(Color.WHITE);title.setGravity(Gravity.CENTER);
        title.setPadding(10,110,10,52); box.addView(title);
        surface=new SurfaceView(this);
        surface.getHolder().addCallback(this);
        box.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        Button back=new Button(this);
        back.setText("取消扫码");back.setOnClickListener(v->finish());
        box.addView(back);box.setPadding(0,0,0,(int)(64*getResources().getDisplayMetrics().density));
        setContentView(box);
    }
    public void onResume(){super.onResume();active=true;start();}
    public void onPause(){active=false;stop();super.onPause();}
    public void onDestroy(){worker.shutdownNow();super.onDestroy();}
    public void surfaceCreated(SurfaceHolder h){start();}
    public void surfaceChanged(SurfaceHolder h,int f,int w,int l){}
    public void surfaceDestroyed(SurfaceHolder h){stop();}
    void stop(){
        Camera c=camera; camera=null;
        if(c!=null){try{c.setOneShotPreviewCallback(null);c.stopPreview();}catch(Exception ignored){} c.release();}
    }
    void start(){
        if(!active||camera!=null||!surface.getHolder().getSurface().isValid())return;
        try{
            int id=0; Camera.CameraInfo info=new Camera.CameraInfo();
            for(;id<Camera.getNumberOfCameras();id++){
                Camera.getCameraInfo(id,info);
                if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK)break;
            }
            camera=Camera.open(id);
            Camera.Parameters p=camera.getParameters();
            Camera.Size size=Collections.min(p.getSupportedPreviewSizes(),Comparator.comparingInt(s->Math.abs(s.width-1280)+Math.abs(s.height-720)));
            p.setPreviewSize(size.width,size.height); p.setPreviewFormat(ImageFormat.NV21);
            if(p.getSupportedFocusModes().contains("continuous-picture"))p.setFocusMode("continuous-picture");
            camera.setParameters(p);camera.setDisplayOrientation(info.orientation);
            camera.setPreviewDisplay(surface.getHolder());camera.startPreview(); frame(camera,size);
        }catch(Exception ex){stop();Toast.makeText(this,"无法打开后置相机，请改用图片导入",Toast.LENGTH_LONG).show();finish();}
    }
    void frame(Camera c,Camera.Size size){
        if(!active||camera!=c)return;
        c.setOneShotPreviewCallback((bytes,source)->{
            if(!active||source!=camera)return;
            worker.execute(()->{
                try{
                    String payload=Qr.decode(new PlanarYUVLuminanceSource(bytes,size.width,size.height,0,0,size.width,size.height,false));
                    runOnUiThread(()->{
                        if(active&&camera==source){
                            setResult(RESULT_OK,new Intent().putExtra("qr",payload));finish();
                        }
                    });
                }catch(Exception e){surface.postDelayed(()->frame(source,size),120);}
            });
        });
    }
}
