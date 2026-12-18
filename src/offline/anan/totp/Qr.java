package offline.anan.totp;

import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import java.util.*;

final class Qr {
    static int[] pixels(String payload,int size) throws Exception {
        BitMatrix m=new QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,size,size);
        if(m.getWidth()!=size) throw new IllegalArgumentException();
        int[] p=new int[size*size];
        for(int i=0;i<p.length;i++)p[i]=m.get(i%size,i/size)?0xff071824:0xffffffff;
        return p;
    }
    static String decode(LuminanceSource lum) throws Exception {
        Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
        QRCodeReader reader=new QRCodeReader();
        try{return reader.decode(new BinaryBitmap(new HybridBinarizer(lum)),hints).getText();}
        catch(ReaderException err){return reader.decode(new BinaryBitmap(new HybridBinarizer(lum.invert())),hints).getText();}
    }

    // Dense, downscaled gallery images sometimes defeat perspective detection.
    // Try only axis-aligned squares separated by quiet rows. The three finder
    // patterns and the ZXing QR error correction must agree before accepting.
    static String photo(LuminanceSource lum) throws Exception {
        try{return decode(lum);}
        catch(ReaderException failed){
            for(int polarity=0;polarity<2;polarity++){
                LuminanceSource src=polarity==0?lum:lum.invert();
                int w=src.getWidth(),h=src.getHeight(),start=0,left=w,right=-1;
                byte[] pixels=src.getMatrix();
                for(int y=0;y<=h;y++){
                    int x=0;
                    if(y<h)while(x<w && (pixels[w*y+x]&255)>=128)x++;
                    if(y==h || x==w){
                        int width=right-left+1,height=y-start;
                        if(width>=64 && Math.abs(width-height)<=Math.max(2,width/100)){
                            String result=square(pixels,w,left,start,width,height);
                            if(result!=null)return result;
                        }
                        start=y+1;left=w;right=-1;
                    }else{
                        left=Math.min(left,x);
                        int last=w-1;
                        while(last>x && (pixels[w*y+last]&255)>=128)last--;
                        right=Math.max(right,last);
                    }
                }
            }
            throw failed;
        }
    }
    private static boolean finder(BitMatrix m,int x,int y){
        int errors=0;
        for(int dy=-3;dy<=3;dy++)for(int dx=-3;dx<=3;dx++){
            boolean black=Math.max(Math.abs(dx),Math.abs(dy))!=2;
            if(m.get(x+dx,y+dy)!=black && ++errors>3)return false;
        }
        return true;
    }
    private static String square(byte[] p,int stride,int left,int top,int width,int height){
        int max=Math.min(177,Math.min(width,height)/2);
        for(int side=21;side<=max;side+=4){
            BitMatrix bits=new BitMatrix(side);
            for(int y=0;y<side;y++){
                int row=(top+((2*y+1)*height)/(2*side))*stride+left;
                for(int x=0;x<side;x++){
                    if((p[row+((2*x+1)*width)/(2*side)]&255)<128)bits.set(x,y);
                }
                if(y==6 && (!finder(bits,3,3)||!finder(bits,side-4,3)))break;
            }
            if(!finder(bits,3,side-4))continue;
            try{return new com.google.zxing.qrcode.decoder.Decoder().decode(bits).getText();}
            catch(ReaderException ignored){}
        }
        return null;
    }
}
