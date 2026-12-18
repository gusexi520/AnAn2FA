package offline.anan.totp;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class Token {
    static final String B32="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    static final String[] ALGS={"SHA1","SHA256","SHA512"};
    final String issuer, account, key, alg;
    final int digits, period;
    final boolean star;
    final byte[] seed;

    Token(String issuer, String account, String key, String alg, int digits, int period, boolean star) {
        this.issuer=label(issuer);
        this.account=label(account);
        if(this.issuer.isEmpty() && this.account.isEmpty()) throw new IllegalArgumentException("请填写服务或账号");
        if(this.issuer.contains(":")) throw new IllegalArgumentException("服务名称不能含英文冒号");
        if(!Arrays.asList(ALGS).contains(alg)) throw new IllegalArgumentException("仅支持 SHA1、SHA256 和 SHA512");
        if(digits!=6 && digits!=8) throw new IllegalArgumentException("仅支持 6 位或 8 位验证码");
        if(period<5 || period>300) throw new IllegalArgumentException("周期应在 5 到 300 秒之间");
        this.alg=alg; this.digits=digits; this.period=period; this.star=star;
        String clean=key.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);
        this.key=clean.replaceAll("=+$","");
        if(clean.length()!=this.key.length() && (clean.length()%8!=0 || clean.length()-this.key.length()>6))
            throw new IllegalArgumentException("密钥的补位符有误");
        this.seed=decode(this.key);
    }
    static String label(String val){
        String v=val.trim();
        if(v.length()>100 || v.matches("(?s).*[\\p{Cntrl}\\p{Cf}].*")) throw new IllegalArgumentException("名称过长或含特殊控制字符");
        return v;
    }
    static byte[] decode(String key) {
        int n=key.length();
        if(n<2 || n>512 || n%8==1 || n%8==3 || n%8==6)
            throw new IllegalArgumentException("Base32 密钥长度有误，请检查是否完整");
        byte[] out=new byte[n*5/8];
        int bits=0, buffer=0, p=0;
        for(char c:key.toCharArray()){
            int x=B32.indexOf(c);
            if(x<0) throw new IllegalArgumentException("密钥应为 Base32 格式，仅含 A–Z 和 2–7");
            buffer=(buffer<<5)|x; bits+=5;
            if(bits>=8) { bits-=8; out[p++]=(byte)(buffer>>>bits); }
        }
        if((buffer&((1<<bits)-1))!=0) throw new IllegalArgumentException("密钥结尾有误，请检查是否完整");
        return out;
    }
    String code(long seconds) {
        try{
            Mac m=Mac.getInstance("Hmac"+alg);
            m.init(new SecretKeySpec(seed,m.getAlgorithm()));
            byte[] h=m.doFinal(ByteBuffer.allocate(8).putLong(seconds/period).array());
            int off=h[h.length-1]&15;
            int value=ByteBuffer.wrap(h,off,4).getInt()&0x7fffffff;
            String s="00000000"+value;
            return s.substring(s.length()-digits);
        }catch(Exception e){ throw new IllegalStateException(e); }
    }
    String title(){return issuer.isEmpty()?account:issuer;}
    boolean same(Token b){return Arrays.equals(seed,b.seed)&&alg.equals(b.alg)&&period==b.period&&digits==b.digits;}
    static String enc(String s) throws Exception {return URLEncoder.encode(s,"UTF-8").replace("+","%20");}
    static String dec(String s) throws Exception {return URLDecoder.decode(s.replace("+","%2B"),"UTF-8");}
    String uri() throws Exception {
        String name=issuer.isEmpty()?enc(account):enc(issuer)+":"+enc(account.isEmpty()?issuer:account);
        return "otpauth://totp/"+name+"?secret="+key+(issuer.isEmpty()?"":"&issuer="+enc(issuer))+"&algorithm="+alg+"&digits="+digits+"&period="+period;
    }
    static Token parse(String input){
        if(input.length()>8192)throw new IllegalArgumentException("链接过长");
        if(!input.regionMatches(true,0,"otpauth://totp/",0,15)) throw new IllegalArgumentException("请选择 TOTP 账号二维码或 Google 身份验证器迁移码");
        String issuer, account, alg, key; int digits, period;
        try{
            URI u=new URI(input.replace(" ","%20"));
            if(u.getRawQuery()==null || u.getRawFragment()!=null) throw new IOException();
            String label=dec(u.getRawPath().substring(1));
            Map<String,String> args=new HashMap<>();
            for(String kv:u.getRawQuery().split("&")){
                String[] a=kv.split("=",2);
                if(a.length!=2 || args.put(dec(a[0]).toLowerCase(Locale.ROOT),dec(a[1]))!=null) throw new IOException();
            }
            String[] parts=label.split(":",2);
            issuer=args.getOrDefault("issuer",parts.length==2?parts[0]:"").trim();
            if(parts.length==2 && !issuer.equalsIgnoreCase(parts[0].trim())) throw new IOException();
            account=parts[parts.length-1].trim();
            key=args.getOrDefault("secret","");
            alg=args.getOrDefault("algorithm","SHA1").toUpperCase(Locale.ROOT).replace("-","");
            digits=Integer.parseInt(args.getOrDefault("digits","6"));
            period=Integer.parseInt(args.getOrDefault("period","30"));
        }catch(Exception e){throw new IllegalArgumentException("链接格式有误，请检查服务名称和参数");}
        return new Token(issuer,account,key,alg,digits,period,false);
    }
    static byte[] pack(List<Token> items) throws IOException {
        if(items.size()>1000) throw new IOException();
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(b);
        d.writeInt(0x41413201); d.writeInt(items.size());
        for(Token t:items){
            d.writeUTF(t.issuer); d.writeUTF(t.account); d.writeUTF(t.key); d.writeUTF(t.alg);
            d.writeInt(t.digits); d.writeInt(t.period); d.writeBoolean(t.star);
        }
        d.flush(); return b.toByteArray();
    }
    static List<Token> unpack(byte[] raw) throws IOException {
        DataInputStream d=new DataInputStream(new ByteArrayInputStream(raw));
        if(d.readInt()!=0x41413201) throw new IOException();
        int n=d.readInt(); if(n<0 || n>1000) throw new IOException();
        List<Token> out=new ArrayList<>();
        for(int i=0;i<n;i++) out.add(new Token(d.readUTF(),d.readUTF(),d.readUTF(),d.readUTF(),d.readInt(),d.readInt(),d.readBoolean()));
        if(d.available()!=0)throw new IOException();
        return out;
    }
}
