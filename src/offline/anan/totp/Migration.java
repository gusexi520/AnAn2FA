package offline.anan.totp;

import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Offline Google Authenticator export. Each QR is independently reviewable. */
final class Migration {
    static final String PREFIX="otpauth-migration://offline";
    final List<Token> fresh=new ArrayList<>();
    final List<String> skipped=new ArrayList<>();
    int duplicates, unsupported, pages=1, index;
    private static final class UnsupportedVersion extends IOException {
        final long version;
        UnsupportedVersion(long version){this.version=version;}
    }
    static boolean matches(String value){
        return value!=null && value.regionMatches(true,0,PREFIX,0,PREFIX.length());
    }
    static Migration read(String value,List<Token> existing){
        try{
            require(matches(value) && value.length()<=8192);
            URI uri=new URI(value);
            require("offline".equalsIgnoreCase(uri.getRawAuthority()) && uri.getRawFragment()==null);
            require("".equals(uri.getRawPath()) || "/".equals(uri.getRawPath()));
            String query=uri.getRawQuery();
            require(query!=null && query.startsWith("data=") && !query.contains("&"));
            String data=Token.dec(query.substring(5)).replace('-','+').replace('_','/');
            byte[] raw=Base64.getDecoder().decode(data);
            try{return new Migration(new Reader(raw),existing);}
            finally{Arrays.fill(raw,(byte)0);}
        }catch(UnsupportedVersion e){
            throw new IllegalArgumentException("暂不支持迁移码版本 "+e.version+"，请更新安安验证器。请保留原验证器，无需分享二维码。");
        }catch(Exception e){
            throw new IllegalArgumentException("迁移码数据不完整或格式有误。请重新选择原图或从 Google 身份验证器重新导出。");
        }
    }
    private Migration(Reader r,List<Token> existing)throws IOException{
        int seen=0, count=0;
        while(r.more()){
            int tag=r.tag(), n=tag>>>3;
            if(n==1){
                require(tag==10 && ++count<=100);
                entry(new Reader(r.bytes()),existing,count);
            }else if(n<=5){
                require((tag&7)==0 && (seen&(1<<n))==0);
                seen|=1<<n;
                long v=r.var();
                if(n==2){
                    require(v>=0 && v<=Integer.MAX_VALUE);
                    if(v>2)throw new UnsupportedVersion(v);
                }
                if(n==3){require(v>=1 && v<=1000);pages=(int)v;}
                if(n==4){require(v>=0 && v<1000);index=(int)v;}
                // Field 5 is a signed batch id, unnecessary for independent page imports.
            }else r.skip(tag);
        }
        require(count>0 && index<pages);
    }
    void entry(Reader r,List<Token> existing,int position){
        byte[] seed=null;
        String name="",issuer="",label="第 "+position+" 项";
        try{
            int alg=0, digits=0, type=0, seen=0;
            while(r.more()){
                int tag=r.tag(), n=tag>>>3;
                if(n>7){r.skip(tag);continue;}
                require((seen&(1<<n))==0);
                seen|=1<<n;
                if(n<=3){
                    require((tag&7)==2);
                    if(n==1)seed=r.bytes();
                    if(n==2)name=r.text();
                    if(n==3)issuer=r.text();
                }else{
                    require((tag&7)==0);
                    long v=r.var();
                    if(n==7)continue;
                    require(v>=0 && v<=Integer.MAX_VALUE);
                    if(n==4)alg=(int)v;
                    if(n==5)digits=(int)v;
                    if(n==6)type=(int)v;
                }
            }
            int colon=name.indexOf(':');
            if(colon>0){
                String prefix=name.substring(0,colon).trim();
                if(issuer.isEmpty())issuer=prefix;
                if(issuer.equalsIgnoreCase(prefix))name=name.substring(colon+1).trim();
            }
            issuer=Token.label(issuer);name=Token.label(name);
            if(!name.isEmpty()||!issuer.isEmpty())label=issuer.isEmpty()?name:name.isEmpty()?issuer:issuer+" · "+name;
            if(type!=2){skip(label,type==1?"不支持 HOTP":"类型未知");return;}
            if(alg>3){skip(label,"算法不支持");return;}
            if(digits!=0 && digits!=1 && digits!=2 && digits!=6 && digits!=8){skip(label,"位数不支持");return;}
            require(seed!=null && seed.length>0 && seed.length<=320);
            Token t=new Token(issuer,name,base32(seed),Token.ALGS[Math.max(1,alg)-1],
                              (digits==2||digits==8)?8:6,30,false);
            for(Token old:existing)if(t.same(old)){duplicate(label);return;}
            for(Token old:fresh)if(t.same(old)){duplicate(label);return;}
            fresh.add(t);
        }catch(IOException|IllegalArgumentException ex){skip(label,"账号数据无效");}
        finally{if(seed!=null)Arrays.fill(seed,(byte)0);Arrays.fill(r.buf,(byte)0);}
    }
    void duplicate(String label){duplicates++;skipped.add(label+"（重复）");}
    void skip(String label,String why){unsupported++;skipped.add(label+"（"+why+"）");}
    static String base32(byte[] bytes){
        StringBuilder out=new StringBuilder();
        int bits=0,buf=0;
        for(byte b:bytes){
            buf=(buf<<8)|(b&255);
            bits+=8;
            while(bits>=5){bits-=5;out.append(Token.B32.charAt((buf>>>bits)&31));}
        }
        if(bits!=0)out.append(Token.B32.charAt((buf<<(5-bits))&31));
        return out.toString();
    }
    static void require(boolean ok)throws IOException{if(!ok)throw new IOException();}
    // Only the four non-group protobuf wire types are needed here. Reject overflows and truncation.
    static final class Reader {
        final byte[] buf;
        int pos;
        Reader(byte[] data){buf=data;}
        boolean more(){return pos<buf.length;}
        long var()throws IOException{
            long value=0;
            for(int shift=0;shift<=63;shift+=7){
                require(more());
                int b=buf[pos++]&255;
                require(shift!=63 || b<=1);
                value|=(long)(b&127)<<shift;
                if(b<128)return value;
            }
            throw new IOException();
        }
        int tag()throws IOException{
            long v=var();require(v>=8 && v<=0xffffffffL);return (int)v;
        }
        int length()throws IOException{
            long n=var();require(n>=0 && n<=buf.length-pos);return (int)n;
        }
        byte[] bytes()throws IOException{
            int n=length(),start=pos;pos+=n;
            return Arrays.copyOfRange(buf,start,pos);
        }
        String text()throws IOException{
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes())).toString().trim();
        }
        void skip(int tag)throws IOException{
            int wire=tag&7;
            if(wire==0){var();return;}
            require(wire==1||wire==2||wire==5);
            int n=wire==2?length():wire==1?8:4;
            require(n<=buf.length-pos);pos+=n;
        }
    }
}
