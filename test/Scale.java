package offline.anan.totp;
import java.awt.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;
import com.google.zxing.RGBLuminanceSource;
public class Scale {
    public static void main(String[] args)throws Exception{
        int total=0, fail=0;
        for(int version:new int[]{1,2})for(int count:new int[]{5,7,8,9,10,12,15}){
            String s=MigrationCheck.sample(count,version);
            int dim=1600;
            BufferedImage qr=new BufferedImage(dim,dim,BufferedImage.TYPE_INT_RGB);
            qr.setRGB(0,0,dim,dim,Qr.pixels(s,dim),0,dim);
            for(int size:new int[]{466,554,628,691,860,1180}){
                int w=size,h=(int)(size*2.222);
                BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
                Graphics2D g=image.createGraphics();
                g.setColor(new Color(0xf9f9ff));g.fillRect(0,0,w,h);
                g.setColor(Color.WHITE);g.fillRect(0,w,w,w);
                g.setColor(Color.BLACK);g.setFont(new Font("SansSerif",Font.PLAIN,28));g.drawString("Scan the QR code",50,w/2);
                g.setFont(new Font("SansSerif",Font.PLAIN,18));g.drawString("Google Authenticator   15:07",18,w/2+55);
                g.fillRoundRect(w*72/100,h-74,w/5,54,22,22);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(qr,0,w,w,w,null);g.dispose();
                ByteArrayOutputStream data=new ByteArrayOutputStream();ImageIO.write(image,"jpg",data);
                BufferedImage read=ImageIO.read(new ByteArrayInputStream(data.toByteArray()));
                int[] p=read.getRGB(0,0,w,h,null,0,w);
                total++;
                try{String content=Qr.photo(new RGBLuminanceSource(w,h,p));check(s.equals(content));check(MigrationCheck.read(content).fresh.size()==count);}catch(Exception x){fail++;System.out.println("failed: "+count+" / "+size);}
            }
        }
        check(fail==0);
        System.out.println((total-fail)+"/"+total+" compressed screenshots decoded");
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
}
