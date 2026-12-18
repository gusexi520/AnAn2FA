package offline.anan.totp;

import java.nio.file.*;
import static offline.anan.totp.AppLock.Access.*;
import static offline.anan.totp.Check.check;

public class AppLockCheck {
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("app-lock-test");
        Path pref=dir.resolve("app-lock-v1");
        try{
            AppLock lock=new AppLock(dir.toFile());
            check(lock.access(true)==VERIFY && lock.access(false)==DIRECT);
            lock.write(false);
            AppLock reopened=new AppLock(dir.toFile());
            check(reopened.access(true)==DIRECT && reopened.access(false)==DIRECT);
            reopened.write(true);
            check(lock.access(true)==VERIFY && lock.access(false)==SETUP);
            lock.write(false);check(reopened.access(true)==DIRECT);
            for(byte[] damaged:new byte[][]{new byte[0],{0},{65,65,76},{65,65,76,0,1},{1,1,1,1}}){
                Files.write(pref,damaged);
                check(lock.access(true)==VERIFY && lock.access(false)==SETUP);
            }
            System.out.println("PASS app lock defaults, enable, disable, restart, missing screen lock, malformed preferences");
        }finally{Files.deleteIfExists(pref);Files.deleteIfExists(dir);}
    }
}
