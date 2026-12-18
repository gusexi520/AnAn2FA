package offline.anan.totp;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.PlanarYUVLuminanceSource;
import static offline.anan.totp.Check.*;

public class MigrationCheck {
    static byte[] join(byte[]... data){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(byte[] d:data)out.write(d,0,d.length);
        return out.toByteArray();
    }
    static byte[] var(long n){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        while((n&~127L)!=0){out.write((int)(n&127)|128);n>>>=7;}
        out.write((int)n);return out.toByteArray();
    }
    static byte[] num(int n,long value){return join(var(n*8),var(value));}
    static byte[] field(int n,byte[] data){return join(var(n*8+2),var(data.length),data);}
    static byte[] str(int n,String s){return field(n,s.getBytes(StandardCharsets.UTF_8));}
    static byte[] entry(byte[] secret,String issuer,String name,int algorithm,int digits,int type){
        return field(1,join(field(1,secret),str(2,name),str(3,issuer),num(4,algorithm),num(5,digits),num(6,type)));
    }
    static String payload(byte[] data)throws Exception{
        return "otpauth-migration://offline?data="+Token.enc(Base64.getEncoder().encodeToString(data));
    }
    static Migration read(String input){return Migration.read(input,Collections.emptyList());}
    static String sample(int count)throws Exception{return sample(count,1);}
    static byte[] v2Entry(byte[] secret,String issuer,String name){
        return field(1,join(field(1,secret),str(2,name),str(3,issuer),num(4,1),num(5,1),num(6,2),
                field(8,new byte[]{1,2,3,4,5,6,7,8,9,0,11,12,13,14,15,16})));
    }
    static String sample(int count,int version)throws Exception{
        Random rng=new Random(9674);
        byte[] entries=new byte[0];
        for(int i=0;i<count;i++){
            byte[] key=new byte[20];rng.nextBytes(key);
            entries=join(entries,version==2?v2Entry(key,"Test"+i,"sample"+i+"@example.org"):entry(key,"Test"+i,"Test"+i+":sample"+i+"@example.org",1,1,2));
        }
        return payload(join(entries,num(2,version),num(3,1),num(4,0),num(5,-10243)));
    }
    public static void main(String[] args)throws Exception{
        byte[] seed="12345678901234567890".getBytes(StandardCharsets.UTF_8);
        byte[] a=entry(seed,"示例","示例: a+b@example.org",1,2,2);
        byte[] b=entry(seed,"","Work:user",1,1,2);
        byte[] bad=entry(seed,"Invalid","HOTP",1,1,1);
        String link=payload(join(a,a,b,b,bad,entry(seed,"A","B",4,1,2),num(2,1),num(3,3),num(4,1),num(5,-984),num(12,133)));
        Migration m=read(link);
        check(m.fresh.size()==2&&m.duplicates==2&&m.unsupported==2&&m.pages==3&&m.index==1);
        Token first=m.fresh.get(0),second=m.fresh.get(1);
        check(first.code(59).equals("94287082") && first.issuer.equals("示例") && first.account.equals("a+b@example.org"));
        check(second.code(59).equals("287082") && second.issuer.equals("Work") && second.account.equals("user"));
        Migration again=Migration.read(link,m.fresh);
        check(again.fresh.isEmpty()&&again.duplicates==4);
        check(read(payload(join(entry(seed,"A","B",2,6,2),entry(seed,"A","B",3,8,2)))).fresh.size()==2);
        check(read(payload(field(1,join(field(1,seed),str(2,"demo"),num(6,2))))).fresh.get(0).same(second));
        check(read(payload(join(a,field(1,new byte[]{10,99})))).unsupported==1);
        check(read(payload(join(a,bad))).fresh.size()==1);
        check(read(payload(join(a,num(3,2),num(4,0)))).index==0);
        reject(()->read(payload(join(a,num(3,2),num(4,2)))));
        for(int version:new int[]{0,1,2}){
            String test=payload(join(v2Entry(seed,"Demo","Demo: user"),num(2,version),num(3,1),num(4,0)));
            Migration imported=read(test);
            check(imported.fresh.size()==1 && imported.unsupported==0);
            check(imported.fresh.get(0).code(59).equals("287082"));
            check(Migration.read(test,imported.fresh).duplicates==1);
        }
        String v2=payload(join(v2Entry(seed,"Demo","user"),a,bad,num(2,2),num(3,3),num(4,2)));
        Migration result=read(v2);
        check(result.pages==3 && result.index==2 && result.fresh.size()==2 && result.unsupported==1);
        check(Migration.read(v2,Arrays.asList(second)).duplicates==1);
        reject(()->read(payload(join(a,num(2,1),num(2,2)))));
        try{read(payload(join(a,num(2,22))));throw new AssertionError();}
        catch(IllegalArgumentException e){check(e.getMessage().contains("版本 22"));}
        try{read(payload(join(a,num(2,2),new byte[]{10,77})));throw new AssertionError();}
        catch(IllegalArgumentException e){check(e.getMessage().contains("数据不完整"));}
        System.out.println("PASS v2 including extension field, TOTP reference, duplicates, partial import, paging and error handling");
        reject(()->read(payload(join(a,new byte[]{10,(byte)255}))));
        reject(()->read(link+"&data=AAAA"));
        reject(()->read(link.replace("offline","another")));
        reject(()->read(link+"#fragment"));
        reject(()->read("otpauth-migration://offline?data=%XX"));
        reject(()->read(payload(new byte[]{0})));
        Random rng=new Random(25);
        for(int n=1;n<=320;n++){
            byte[] raw=new byte[n];rng.nextBytes(raw);
            check(Arrays.equals(Token.decode(Migration.base32(raw)),raw));
        }
        for(int n=0;n<1000;n++){
            byte[] raw=new byte[rng.nextInt(160)];rng.nextBytes(raw);
            try{read(payload(raw));}catch(IllegalArgumentException expected){}
        }
        System.out.println("PASS migration fields, code, duplicate, multi-page, HOTP, malformed, Base32 and randomized checks");
        for(int version:new int[]{1,2})for(int count:new int[]{1,5,10}){
            String s=sample(count,version);
            int size=600,w=691,h=1536;
            int[] p=Qr.pixels(s,size),frame=new int[w*h];Arrays.fill(frame,0xfff9f9fe);
            for(int y=0;y<size;y++)System.arraycopy(p,y*size,frame,(y+714)*w+45,size);
            for(int y=398;y<436;y++)for(int x=50;x<400;x++)if(x%17<6)frame[y*w+x]=0xff242426;
            check(read(Qr.photo(new RGBLuminanceSource(w,h,frame))).fresh.size()==count);
            byte[] yuv=new byte[w*h];for(int i=0;i<yuv.length;i++)yuv[i]=(byte)(frame[i]&255);
            check(read(Qr.decode(new PlanarYUVLuminanceSource(yuv,w,h,0,0,w,h,false))).fresh.size()==count);
            List<Token> batch=read(s).fresh;
            List<Token> restored=Token.unpack(Token.pack(batch));
            for(int i=0;i<count;i++)check(batch.get(i).same(restored.get(i)));
        }
        System.out.println("PASS 1/5/10 account screenshot and camera-frame decoding, storage round trips");
        if(args.length>0)java.nio.file.Files.write(java.nio.file.Paths.get(args[0]),sample(10).getBytes(StandardCharsets.UTF_8));
    }
}
