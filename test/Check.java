package offline.anan.totp;

import com.google.zxing.RGBLuminanceSource;
import java.util.*;

public class Check {
    static void check(boolean good){if(!good)throw new AssertionError();}
    interface Op{void run() throws Exception;}
    static void reject(Op f) throws Exception{try{f.run();throw new AssertionError("accepted invalid input");}catch(Exception expected){}}
    public static void main(String[] args) throws Exception {
        String[] keys={"GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ",
            "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZA",
            "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNA"};
        long[] sec={59,1111111109,1111111111,1234567890,2000000000,20000000000L};
        String[][] want={{"94287082","46119246","90693936"},{"07081804","68084774","25091201"},
            {"14050471","67062674","99943326"},{"89005924","91819424","93441116"},
            {"69279037","90698825","38618901"},{"65353130","77737706","47863826"}};
        List<Token> list=new ArrayList<>();
        for(int a=0;a<3;a++){
            Token t=new Token("示例 "+a,"test+security@example.org",keys[a],Token.ALGS[a],8,30,true);
            list.add(t);
            for(int i=0;i<sec.length;i++)check(t.code(sec[i]).equals(want[i][a]));
            Token copy=Token.parse(Qr.decode(new RGBLuminanceSource(960,960,Qr.pixels(t.uri(),960))));
            check(t.same(copy)&&copy.account.equals(t.account)&&copy.issuer.equals(t.issuer)&&copy.key.equals(t.key));
        }
        System.out.println("PASS RFC 6238 Appendix B: 18/18 and QR round trips: 3/3");
        Token t=Token.parse("otpauth://totp/Example:user?secret=gezdgnbvgy3tqojqgezdgnbvgy3tqojq&issuer=Example");
        check(t.code(59).equals("287082")&&!t.code(60).equals(t.code(59)));
        reject(()->Token.parse("otpauth://hotp/a?secret=JBSWY3DPEHPK3PXP"));
        reject(()->Token.parse("otpauth://totp/test?secret=JBSWY3DPEHPK3PXP&secret=AAAA"));
        reject(()->Token.parse("otpauth://totp/test?secret=0000"));
        reject(()->Token.parse("otpauth://totp/test?secret=JBSWY3DPEHPK3PXP&period=0"));
        byte[] packed=Token.pack(list);check(Arrays.equals(Token.pack(Token.unpack(packed)),packed));
        String password="test-only-123456";
        byte[] backup=Safe.backup(list,password.toCharArray());
        check(Arrays.equals(Token.pack(Safe.restore(backup,password.toCharArray())),packed));
        reject(()->Safe.restore(backup,"wrongpassword".toCharArray()));
        backup[backup.length-1]^=1;
        reject(()->Safe.restore(backup,password.toCharArray()));
        System.out.println("PASS 6 digits, rollover, invalid input, persistence, backup, wrong password and tamper checks");
    }
}
