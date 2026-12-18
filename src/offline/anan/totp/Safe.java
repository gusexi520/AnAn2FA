package offline.anan.totp;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class Safe {
    static final int MAGIC=0x41414201;
    static final int LIMIT=2*1024*1024;
    static byte[] read(InputStream stream) throws IOException {
        if(stream==null) throw new IOException();
        try(InputStream in=stream; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192]; int count;
            while((count=in.read(buf))!=-1){
                if(count+out.size()>LIMIT)throw new IOException();
                out.write(buf,0,count);
            }
            return out.toByteArray();
        }
    }
    static byte[] seal(SecretKey key,byte[] raw) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key);
        byte[] iv=c.getIV();
        if(iv.length!=12)throw new GeneralSecurityException();
        byte[] encrypted=c.doFinal(raw);
        return ByteBuffer.allocate(12+encrypted.length).put(iv).put(encrypted).array();
    }
    static byte[] open(SecretKey key,byte[] data) throws Exception {
        if(data.length<28) throw new IOException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,data,0,12));
        return c.doFinal(data,12,data.length-12);
    }
    static SecretKey derive(char[] pwd,byte[] salt) throws Exception {
        PBEKeySpec spec=new PBEKeySpec(pwd,salt,600000,256);
        try{
            byte[] k=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            try{return new SecretKeySpec(k,"AES");} finally{Arrays.fill(k,(byte)0);}
        }finally{spec.clearPassword(); Arrays.fill(pwd,'\0');}
    }
    static byte[] backup(List<Token> list,char[] pwd) throws Exception {
        byte[] salt=new byte[16]; new SecureRandom().nextBytes(salt);
        byte[] data=seal(derive(pwd,salt),Token.pack(list));
        return ByteBuffer.allocate(data.length+20).putInt(MAGIC).put(salt).put(data).array();
    }
    static List<Token> restore(byte[] data,char[] pwd) throws Exception {
        if(data.length<48 || data.length>LIMIT || ByteBuffer.wrap(data).getInt()!=MAGIC) throw new IOException();
        return Token.unpack(open(derive(pwd,Arrays.copyOfRange(data,4,20)),Arrays.copyOfRange(data,20,data.length)));
    }
}
