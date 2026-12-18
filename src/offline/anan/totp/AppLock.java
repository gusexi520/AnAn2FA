package offline.anan.totp;

import java.io.*;
import java.nio.file.*;

/** A device-local preference. Never export this setting in an account backup. */
final class AppLock {
    enum Mode { DEFAULT, ON, OFF }
    enum Access { VERIFY, DIRECT, SETUP }
    private final File file;
    AppLock(File privateDir){file=new File(privateDir,"app-lock-v1");}

    Mode read(){
        if(!file.exists())return Mode.DEFAULT;
        // Only a complete, explicit OFF value may disable an existing lock.
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            if(in.readInt()==0x41414c00 && in.read()==-1)return Mode.OFF;
        }catch(IOException ignored){}
        return Mode.ON;
    }
    Access access(boolean secure){
        Mode mode=read();
        if(mode==Mode.OFF)return Access.DIRECT;
        if(secure)return Access.VERIFY;
        return mode==Mode.ON?Access.SETUP:Access.DIRECT;
    }
    void write(boolean enable)throws IOException{
        File temp=File.createTempFile("app-lock-", ".tmp",file.getParentFile());
        try{
            try(FileOutputStream stream=new FileOutputStream(temp);
                DataOutputStream out=new DataOutputStream(stream)){
                out.writeInt(enable?0x41414c01:0x41414c00);
                out.flush();stream.getFD().sync();
            }
            Files.move(temp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,
                       StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
    }
}
