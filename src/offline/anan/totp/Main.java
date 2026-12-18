package offline.anan.totp;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.biometrics.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import com.google.zxing.RGBLuminanceSource;
import java.util.*;
import java.io.*;
import java.util.concurrent.*;

@SuppressWarnings("deprecation")
public final class Main extends Activity {
    static final int BG=0xfff2f6f7, INK=0xff132d37, SUB=0xff526b74, GREEN=0xff007565,
        MINT=0xffdcf5eb, WHITE=0xffffffff, RED=0xffb43729, LINE=0xffdae5e6;
    static final int SCAN=101, PHOTO=102, OUT=103, IN=104;
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final List<Token> matches=new ArrayList<>();
    ListView accounts;
    Bitmap portrait;
    boolean saving;
    List<Token> items=new ArrayList<>();
    Vault vault;
    AppLock appLock;
    LinearLayout base, body;
    EditText search;
    ScrollView scroll;
    TextView total;
    Dialog sheet;
    CancellationSignal auth;
    boolean locked=true,visible,failed;
    int epoch;
    Runnable pending;
    byte[] export;
    final Runnable tick=new Runnable(){
        public void run(){
            if(locked||!visible)return;
            long now=System.currentTimeMillis();
            if(accounts!=null && accounts.getVisibility()==View.VISIBLE){
                for(int i=0;i<accounts.getChildCount();i++){
                    Row row=(Row)accounts.getChildAt(i).getTag();
                    if(row!=null)row.update(now/1000);
                }
            }
            ui.postDelayed(this,1010-now%1000);
        }
    };
    public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setDecorFitsSystemWindows(false);
        vault=new Vault(this);
        appLock=new AppLock(getNoBackupFilesDir());
        base=col(); base.setBackgroundColor(BG);
        base.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return w;
        });
        setContentView(base); gate();
    }
    public void onStart(){
        super.onStart();visible=true;
        if(locked&&!failed)unlock();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)SecretClipboard.onFocus();
    }
    public void onStop(){
        visible=false; epoch++;
        if(auth!=null){auth.cancel();auth=null;}
        ui.removeCallbacks(tick);close(); locked=true;
        forgetViews();
        gate();super.onStop();
    }
    public void onDestroy(){worker.shutdownNow();super.onDestroy();}
    boolean secure(){return getSystemService(KeyguardManager.class).isDeviceSecure();}
    void verify(String title,Runnable ok){
        if(auth!=null || !visible)return;
        if(!secure()){message("请先设置手机锁屏密码","查看密钥、导出或删除账号前，需要用系统锁屏密码或生物识别验证身份。");return;}
        CancellationSignal req=new CancellationSignal();auth=req;
        BiometricPrompt p=new BiometricPrompt.Builder(this).setTitle(title)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG|BiometricManager.Authenticators.DEVICE_CREDENTIAL).build();
        p.authenticate(req,getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){
                if(auth!=req||!visible)return;
                auth=null;ok.run();
            }
            public void onAuthenticationError(int err,CharSequence msg){
                if(auth==req){auth=null;if(visible)toast(msg.toString());}
            }
        });
    }
    void unlock(){
        Runnable action=()->{
            try{items=vault.load();}
            catch(Exception e){failed=true;gate();return;}
            failed=false;locked=false;home();tick.run();
            Runnable after=pending;pending=null;if(after!=null)after.run();
        };
        switch(appLock.access(secure())){
            case VERIFY: verify("解锁安安验证器",action);break;
            case SETUP: gate();break;
            case DIRECT: action.run();break;
        }
    }
    void forgetViews(){
        items.clear();matches.clear();
        if(accounts!=null)accounts.setAdapter(null);
        accounts=null;body=null;search=null;total=null;scroll=null;
    }
    void gate(){
        base.removeAllViews();base.setGravity(Gravity.CENTER);
        base.addView(logo(),lp(78,78));
        base.addView(center(failed?"账号库读取失败":"安安验证器",24,INK,true),margin(-1,-2,0,20,0,10));
        AppLock.Access access=appLock.access(secure());
        boolean setup=access==AppLock.Access.SETUP;
        String subtitle=setup?"应用锁已开启，请先恢复手机锁屏密码":failed?"原数据已保留，请解锁手机后重试":
                access==AppLock.Access.DIRECT?"离线生成动态验证码":"验证身份后查看动态验证码";
        base.addView(center(subtitle,14,SUB,false));
        String action=setup?"设置锁屏密码":failed?"重试":access==AppLock.Access.DIRECT?"打开":"解锁";
        base.addView(button(action,GREEN,WHITE,setup?this::openSecurity:this::unlock),margin(176,52,0,26,0,0));
        if(visible)Motion.enter(base.getChildAt(0),dp(7),185,0,.2f);
    }
    void home(){
        base.removeAllViews();base.setGravity(Gravity.NO_GRAVITY);
        LinearLayout top=line();pad(top,20,18,18,14);
        top.addView(logo(),lp(42,42));
        LinearLayout name=col();pad(name,12,0,0,0);
        name.addView(txt("安安验证器",21,INK,true));
        total=txt("",12,SUB,false);name.addView(total);
        top.addView(name,weight());
        top.addView(button("管理",WHITE,GREEN,this::manage),lp(66,44));base.addView(top);
        search=field("搜索服务或账号",false);search.setTextSize(15);
        search.setBackground(round(WHITE,15));search.setImeOptions(EditorInfo.IME_ACTION_DONE);
        base.addView(search,margin(-1,48,18,0,18,4));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){if(!locked&&!saving)render(false);}
        });
        FrameLayout content=new FrameLayout(this);
        accounts=new ListView(this);
        accounts.setDivider(null);accounts.setDividerHeight(dp(12));
        accounts.setSelector(new ColorDrawable(Color.TRANSPARENT));
        accounts.setVerticalScrollBarEnabled(false);
        accounts.setClipToPadding(false);pad(accounts,18,12,18,12);
        accounts.setAdapter(new AccountsAdapter());
        accounts.setOnItemClickListener((p,v,pos,id)->detail(matches.get(pos)));
        content.addView(accounts,new FrameLayout.LayoutParams(-1,-1));
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        body=col();pad(body,18,0,18,12);scroll.addView(body);
        content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        base.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView addButton=button("＋   添加账号",GREEN,WHITE,this::add);
        base.addView(addButton,margin(-1,54,18,8,18,16));
        base.setFocusableInTouchMode(true);base.requestFocus();render(true);
        Motion.enter(top,dp(6),180,0,.4f);
        Motion.enter(search,dp(8),195,12,.35f);
        Motion.enter(addButton,dp(9),205,38,.35f);
    }
    final class AccountsAdapter extends BaseAdapter {
        public int getCount(){return matches.size();}
        public Token getItem(int position){return matches.get(position);}
        public long getItemId(int position){return position;}
        public View getView(int position,View convertView,ViewGroup parent){
            Row row=convertView==null?new Row():(Row)convertView.getTag();
            row.bind(getItem(position));
            return row.card;
        }
    }
    void render(boolean animate){
        matches.clear();body.removeAllViews();body.setGravity(Gravity.TOP);
        if(animate)total.setText(items.size()+" 个账号  ·  "+(secure()?"离线生成":"未设置锁屏密码"));
        search.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        String q=read(search).toLowerCase(Locale.ROOT);
        for(boolean star:new boolean[]{true,false})for(Token t:items){
            if(t.star==star && (q.isEmpty()||(t.issuer+" "+t.account).toLowerCase(Locale.ROOT).contains(q)))matches.add(t);
        }
        ((AccountsAdapter)accounts.getAdapter()).notifyDataSetChanged();
        accounts.setSelection(0);
        boolean empty=matches.isEmpty();
        accounts.setVisibility(empty?View.GONE:View.VISIBLE);
        scroll.setVisibility(empty?View.VISIBLE:View.GONE);
        View active=empty?scroll:accounts;
        if(animate)Motion.enter(active,dp(13),225,24,.12f);
        else Motion.reset(active);
        if(empty){

            body.setGravity(Gravity.CENTER);
            if(!items.isEmpty()){body.addView(center("没有匹配的账号",16,SUB,false));return;}
            LinearLayout hero=col();hero.setGravity(Gravity.CENTER);
            hero.setBackground(round(WHITE,26));pad(hero,16,32,16,28);
            hero.addView(logo(),lp(64,64));
            hero.addView(center("添加第一个账号",21,INK,true),margin(-1,-2,0,18,0,8));
            TextView hint=center("扫描网站的绑定码，或从 Google 身份验证器迁移账号。",14,SUB,false);
            hint.setLineSpacing(dp(4),1);hero.addView(hint);
            hero.addView(button("扫描二维码",MINT,GREEN,this::scan),margin(-1,48,6,24,6,6));
            hero.addView(button("导入 Google 验证器",BG,GREEN,this::googleImport),margin(-1,48,6,4,6,0));
            hero.addView(button("手动输入密钥",BG,INK,()->form(null,false)),margin(-1,48,6,4,6,0));
            body.addView(hero,margin(-1,-2,0,8,0,0));
            body.addView(button("从加密备份恢复",BG,GREEN,()->pick(IN)),margin(-1,46,0,10,0,0));
        }
    }
    final class Row {
        Token t;
        final LinearLayout card=col();
        final TextView badge=center("",18,GREEN,true),service=txt("",17,INK,true),
            account=txt("",13,SUB,false),number;
        final Ring ring;
        long step=-1;
        Row(){
            card.setTag(this);
            card.setLayoutParams(new AbsListView.LayoutParams(-1,-2));
            card.setBackground(round(WHITE,20));pad(card,16,13,14,12);
            LinearLayout header=line();
            badge.setBackground(round(MINT,14));header.addView(badge,lp(42,42));
            LinearLayout labels=col();pad(labels,11,0,2,0);
            ellip(service);labels.addView(service);
            ellip(account);labels.addView(account);
            header.addView(labels,weight());header.addView(button("详情",WHITE,GREEN,()->detail(t)),lp(54,46));
            header.setOnClickListener(v->detail(t));card.addView(header);
            LinearLayout codes=line();number=txt("",31,INK,true);
            number.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            number.setLetterSpacing(0.035f);number.setSingleLine();
            number.setAutoSizeTextTypeUniformWithConfiguration(16,31,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            codes.addView(number,new LinearLayout.LayoutParams(0,dp(54),1));
            ring=new Ring();codes.addView(ring,margin(38,38,4,0,10,0));
            codes.addView(button("复制",BG,GREEN,()->copy(t)),lp(56,42));
            codes.setOnClickListener(v->copy(t));
            card.addView(codes,margin(-1,-2,0,8,0,0));
        }
        void bind(Token token){
            if(t!=token){
                t=token;step=-1;
                Motion.reset(number);
                badge.setText(t.title().substring(0,t.title().offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT));
                service.setText((t.star?"★  ":"")+t.title());
                account.setText(t.account);
                account.setVisibility(t.issuer.isEmpty()||t.account.isEmpty()?View.GONE:View.VISIBLE);
            }
            update(System.currentTimeMillis()/1000);
        }
        void update(long now){
            if(step!=now/t.period){
                boolean change=step>=0;
                step=now/t.period;String code=t.code(now);
                number.setText(code.substring(0,t.digits/2)+" "+code.substring(t.digits/2));
                if(change)Motion.enter(number,dp(3),155,0,.68f);
            }
            ring.left=t.period-(int)(now%t.period);ring.max=t.period;ring.invalidate();
        }
    }
    final class Ring extends View {
        int left,max;
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Ring(){super(Main.this);}
        protected void onDraw(Canvas c){
            if(max==0)return;
            float r=getWidth()/2f;int color=left<=5?RED:GREEN;
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(3));paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(LINE);c.drawCircle(r,r,r-dp(3),paint);
            paint.setColor(color);c.drawArc(dp(3),dp(3),2*r-dp(3),2*r-dp(3),-90,360f*left/max,false,paint);
            paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(12));
            c.drawText(""+left,r,r-(paint.ascent()+paint.descent())/2,paint);
        }
    }
    void copy(Token t){
        ClipData c=ClipData.newPlainText("动态验证码",t.code(System.currentTimeMillis()/1000));
        PersistableBundle b=new PersistableBundle();b.putBoolean("android.content.extra.IS_SENSITIVE",true);
        c.getDescription().setExtras(b);getSystemService(android.content.ClipboardManager.class).setPrimaryClip(c);
        if(Build.VERSION.SDK_INT<33)toast("验证码已复制");
    }
    void add(){
        LinearLayout box=panel("添加账号");
        primary(box,"导入 Google 验证器",this::googleImport);
        action(box,"扫描二维码",this::scan);
        action(box,"从图片识别二维码",()->pick(PHOTO));
        action(box,"手动输入密钥或粘贴链接",()->form(null,false));
        hint(box,"扫码和选图都支持单个 TOTP 账号及 Google 身份验证器迁移码。");
    }
    void googleImport(){
        LinearLayout box=panel("导入 Google 验证器");
        hint(box,"在 Google 身份验证器中打开「转移账号 → 导出账号」，选择要迁移的账号。");
        primary(box,"从相册选择迁移码",()->pick(PHOTO));
        action(box,"扫描另一台设备上的迁移码",this::scan);
        hint(box,"如果有多张二维码，请逐张导入。密钥只在本机处理。请勿分享截图，核对验证码后请删除截图。");
    }
    void review(Migration m){
        LinearLayout box=panel("确认导入");
        if(m.pages>1)hint(box,"第 "+(m.index+1)+" / "+m.pages+" 张迁移码。每张单独导入，请核对是否有遗漏。");
        TextView summary=txt("可导入 "+m.fresh.size()+" 个   ·   重复 "+m.duplicates+" 个   ·   无效或不支持 "+m.unsupported+" 个",14,GREEN,true);
        summary.setBackground(round(MINT,12));pad(summary,12,12,12,12);box.addView(summary,lp(-1,-2));
        ArrayList<CheckBox> checks=new ArrayList<>();
        if(!m.fresh.isEmpty()){
            hint(box,"勾选要添加的账号。保留已有账号，导入后请与原验证器核对。");
            TextView confirm=button("",GREEN,WHITE,()->{
                List<Token> draft=new ArrayList<>();
                for(int i=0;i<checks.size();i++)if(checks.get(i).isChecked())draft.add(m.fresh.get(i));
                int count=draft.size();
                if(count==0)return;
                draft.addAll(items);
                if(commit(draft)){
                    if(m.pages>1){
                        LinearLayout done=panel("已导入 "+count+" 个账号");
                        hint(done,"刚处理了第 "+(m.index+1)+" / "+m.pages+" 张。如有其他迁移码，请继续导入。");
                        primary(done,"继续导入",this::googleImport);
                        action(done,"返回账号列表",this::close);
                    }else toast("已导入 "+count+" 个账号，请核对验证码");
                }
            });
            Runnable update=()->{
                int count=0;
                for(CheckBox c:checks)if(c.isChecked())count++;
                confirm.setText(count==0?"请选择账号":"确认导入 "+count+" 个账号");
                confirm.setEnabled(count>0);confirm.setAlpha(count>0?1f:.5f);
            };
            for(Token t:m.fresh){
                CheckBox c=new CheckBox(this);
                c.setChecked(true);c.setSaveEnabled(false);checks.add(c);
                c.setTextColor(INK);c.setTextSize(15);c.setMinHeight(dp(56));
                c.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
                c.setText(t.title()+(!t.account.isEmpty()&&!t.issuer.isEmpty()?" · "+t.account:"")+"\n"+t.alg+"   ·   "+t.digits+" 位   ·   30 秒");
                c.setBackground(round(BG,12));pad(c,8,10,8,10);
                c.setOnCheckedChangeListener((b,checked)->update.run());
                box.addView(c,margin(-1,-2,0,6,0,0));
            }
            update.run();
            box.addView(confirm,margin(-1,-2,0,16,0,0));
        }else hint(box,"本张二维码没有可以新增的账号。");
        if(!m.skipped.isEmpty())hint(box,"自动跳过\n"+TextUtils.join("\n",m.skipped));
        if(m.pages>1 && m.fresh.isEmpty())action(box,"继续导入",this::googleImport);
        action(box,m.fresh.isEmpty()?"关闭":"取消",this::close);
    }
    void scan(){
        close();
        if(checkSelfPermission(android.Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)
            startActivityForResult(new Intent(this,Scan.class),SCAN);
        else requestPermissions(new String[]{android.Manifest.permission.CAMERA},SCAN);
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==SCAN&&!locked){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)scan();
            else toast("没有相机权限，可以改用图片或手动添加");
        }
    }
    void detail(Token t){
        LinearLayout box=panel("账号详情");
        box.addView(txt(t.title(),20,INK,true));
        if(!t.account.isEmpty()&&!t.issuer.isEmpty())hint(box,t.account);
        hint(box,"TOTP   ·   "+t.alg+"   ·   "+t.digits+" 位   ·   "+t.period+" 秒");
        primary(box,"验证身份并查看密钥和二维码",()->verify("查看原始密钥和二维码",()->reveal(t)));
        action(box,"修改服务或账号名称",()->form(t,true));
        action(box,t.star?"取消置顶":"置顶账号",()->{
            Token next=new Token(t.issuer,t.account,t.key,t.alg,t.digits,t.period,!t.star);
            replace(t,next);
        });
        box.addView(button("删除账号",WHITE,RED,()->confirmDelete(t)),margin(-1,48,0,10,0,0));
    }
    void confirmDelete(Token t){
        LinearLayout box=panel("删除账号？");
        hint(box,t.title()+"  "+t.account);
        hint(box,"删除后本机不再生成该账号的验证码。请确认已保存备份或网站恢复码，删除不会关闭网站的两步验证。");
        box.addView(button("验证身份并删除",RED,WHITE,()->verify("确认删除此账号",()->replace(t,null))),margin(-1,52,0,18,0,0));
        action(box,"取消",this::close);
    }
    void reveal(Token t){
        LinearLayout box=panel("原始密钥和二维码");Dialog shown=sheet;
        box.addView(txt(t.title(),18,INK,true));
        if(!t.account.isEmpty()&&!t.issuer.isEmpty())hint(box,t.account);
        hint(box,"请勿分享。获得密钥或二维码的人也能生成验证码。此页 60 秒后自动关闭。");
        // Keep the layout stable while the QR bitmap is encoded off the main thread.
        shown.getWindow().setWindowAnimations(0);
        ImageView qr=new ImageView(this);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setContentDescription("用于重新绑定的 TOTP 二维码");
        int side=Math.min(dp(290),Math.max(dp(100),getWindowManager().getCurrentWindowMetrics().getBounds().width()-dp(70)));
        box.addView(qr,new LinearLayout.LayoutParams(-1,side));
        TextView fallback=txt("二维码生成失败，可在其他验证器中手动输入下方密钥。",14,SUB,false);
        fallback.setVisibility(View.GONE);box.addView(fallback);
        final int generation=epoch;
        worker.execute(()->{
            try{
                Bitmap image=Bitmap.createBitmap(Qr.pixels(t.uri(),960),960,960,Bitmap.Config.ARGB_8888);
                ui.post(()->{
                    if(epoch!=generation||locked||sheet!=shown||!shown.isShowing()||!qr.isAttachedToWindow()){
                        image.recycle();return;
                    }
                    qr.setImageBitmap(image);
                    Motion.enter(qr,0,125,0,.3f);
                });
            }catch(Exception e){
                ui.post(()->{
                    if(epoch==generation&&!locked&&sheet==shown&&qr.isAttachedToWindow()){
                        qr.setVisibility(View.GONE);fallback.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
        LinearLayout keyRow=line();
        keyRow.setBackground(round(BG,14));pad(keyRow,12,8,8,8);
        TextView key=txt(t.key,16,INK,true);
        key.setTypeface(Typeface.MONOSPACE);key.setSaveEnabled(false);
        key.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        key.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        key.setTextDirection(View.TEXT_DIRECTION_LTR);
        keyRow.addView(key,weight());
        TextView copyKey=button("复制密钥",MINT,GREEN,()->{});
        copyKey.setContentDescription("复制原始密钥");
        Runnable resetLabel=()->copyKey.setText("复制密钥");
        copyKey.setOnClickListener(v->{
            if(locked||!visible||epoch!=generation||shown!=sheet||!shown.isShowing()
                    ||!v.isAttachedToWindow()||!v.hasWindowFocus())return;
            android.content.ClipboardManager clipboard=getApplicationContext()
                    .getSystemService(android.content.ClipboardManager.class);
            if(!SecretClipboard.put(clipboard,t.key)){
                toast("复制失败，请检查系统剪贴板权限");return;
            }
            ui.removeCallbacks(resetLabel);
            copyKey.setText("已复制");
            ui.postDelayed(resetLabel,2000);
            if(Build.VERSION.SDK_INT<33)toast("密钥已复制，请尽快粘贴");
        });
        keyRow.addView(copyKey,margin(88,-2,8,0,0,0));
        box.addView(keyRow,lp(-1,-2));
        hint(box,t.alg+"   ·   "+t.digits+" 位   ·   "+t.period+" 秒");
        hint(box,"复制后请尽快粘贴。应用会在 30 秒后尝试清除密钥，切到后台时可能延迟。");
        primary(box,"关闭并隐藏",this::close);
        Runnable conceal=()->{if(sheet==shown)close();};
        ui.postDelayed(conceal,60000);
        shown.setOnDismissListener(d->{
            ui.removeCallbacks(conceal);ui.removeCallbacks(resetLabel);
            copyKey.setOnClickListener(null);qr.setImageDrawable(null);key.setText("");
            if(sheet==shown)sheet=null;
        });
    }
    void form(Token old,boolean edit){
        LinearLayout box=panel(edit?"编辑账号":old!=null?"确认添加":"手动添加");
        EditText service=field("例如 GitHub",false),account=field("例如邮箱或用户名",false),secret=field("Base32 密钥或 otpauth:// 链接",true);
        EditText period=field("30",false);period.setInputType(InputType.TYPE_CLASS_NUMBER);
        final String[] alg={old==null?"SHA1":old.alg};
        final int[] digits={old==null?6:old.digits};
        if(old!=null){service.setText(old.issuer);account.setText(old.account);}
        if(old==null){
            hint(box,"设置密钥或链接");box.addView(secret,lp(-1,52));
            hint(box,"粘贴完整链接可自动读取下列信息，保存前可核对。");
        }
        hint(box,"服务名称");box.addView(service,lp(-1,50));
        hint(box,"账号");box.addView(account,lp(-1,50));
        if(old==null){
            LinearLayout opts=col();
            TextView advanced=button("高级设置  ·  算法、位数和周期",WHITE,GREEN,()->{
                boolean expand=opts.getVisibility()!=View.VISIBLE;
                opts.setVisibility(expand?View.VISIBLE:View.GONE);
                if(expand)Motion.enter(opts,dp(6),165,0,.25f);
            });
            box.addView(advanced,margin(-1,48,0,6,0,0));box.addView(opts); opts.setVisibility(View.GONE);
            LinearLayout buttons=line();
            TextView a=button(alg[0],BG,GREEN,()->{}), d=button("6 位",BG,GREEN,()->{});
            a.setOnClickListener(v->{alg[0]=Token.ALGS[(Arrays.asList(Token.ALGS).indexOf(alg[0])+1)%3];a.setText(alg[0]);});
            d.setOnClickListener(v->{digits[0]=digits[0]==6?8:6;d.setText(digits[0]+" 位");});
            buttons.addView(a,weight());buttons.addView(d,weight());opts.addView(buttons);
            hint(opts,"点击切换算法、位数。下方填写周期（秒）");period.setText("30");opts.addView(period,lp(-1,50));
        }else {
            hint(box,old.alg+"   ·   "+old.digits+" 位   ·   "+old.period+" 秒");
            if(!edit&&!secure())hint(box,"手机尚未设置锁屏密码。请先设置，以保护账号并启用密钥和二维码查看功能。");
        }
        TextView error=txt("",14,RED,false);error.setVisibility(View.GONE);box.addView(error);
        primary(box,edit?"保存修改":old!=null?"确认添加":"下一步",()->{
            try{
                Token t;
                if(old==null){
                    if(Migration.matches(read(secret))){parse(read(secret));return;}
                    if(read(secret).contains("://"))t=Token.parse(read(secret));
                    else {
                        if(!read(period).matches("[0-9]{1,3}"))throw new IllegalArgumentException("请填写正确的周期");
                        t=new Token(read(service),read(account),read(secret),alg[0],digits[0],Integer.parseInt(read(period)),false);
                    }
                }else t=new Token(read(service),read(account),old.key,old.alg,old.digits,old.period,old.star);
                for(Token x:items)if(x!=old&&x.same(t))throw new IllegalArgumentException("此密钥已添加到「"+x.title()+"」");
                if(old==null){form(t,false);return;}
                replace(edit?old:null,t);
            }catch(IllegalArgumentException e){error.setVisibility(View.VISIBLE);error.setText(e.getMessage());}
        });
    }
    void replace(Token old,Token next){
        List<Token> draft=new ArrayList<>(items);
        if(old==null)draft.add(0,next);
        else if(next==null)draft.remove(old);
        else draft.set(draft.indexOf(old),next);
        if(commit(draft))toast(next==null?"账号已删除":old==null?"账号已添加":"已保存");
    }
    boolean commit(List<Token> draft){
        if(locked)return false;
        if(draft.size()>1000){toast("最多支持 1000 个账号");return false;}
        try{vault.save(draft);}
        catch(Exception e){toast("保存未确认，请检查手机存储空间并重新打开验证器");return false;}
        items=draft;close();
        saving=true;try{search.setText("");}finally{saving=false;}
        render(true);return true;
    }
    void openSecurity(){
        try{startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));}
        catch(ActivityNotFoundException ex){toast("请在手机设置中添加锁屏密码");}
    }
    void setAppLock(boolean enable){
        if(locked||!visible||auth!=null)return;
        if(!secure()){openSecurity();return;}
        final Dialog current=sheet;
        final int generation=epoch;
        Runnable save=()->{
            if(locked||!visible||generation!=epoch||current==null||sheet!=current||!current.isShowing())return;
            if(!secure()){toast("请先设置手机锁屏密码");return;}
            try{appLock.write(enable);}
            catch(IOException|RuntimeException e){toast("无法保存应用锁设置，请检查存储空间");manage();return;}
            manage();
            toast(enable?"已开启应用锁":"已关闭应用锁");
        };
        if(enable)save.run();
        else verify("关闭应用锁后可直接查看验证码",save);
    }
    void manage(){
        LinearLayout box=panel("账号管理");
        hint(box,"本机保存  ·  "+items.size()+" 个账号");
        boolean hasLock=secure();
        boolean enabled=appLock.access(hasLock)==AppLock.Access.VERIFY;
        LinearLayout card=col();card.setBackground(round(enabled?MINT:BG,16));pad(card,14,6,14,14);
        Switch toggle=new Switch(this);
        toggle.setText("打开应用时验证身份");toggle.setTextColor(INK);toggle.setTextSize(16);
        toggle.setTypeface(Typeface.DEFAULT_BOLD);toggle.setMinHeight(dp(52));
        toggle.setSwitchPadding(dp(8));toggle.setShowText(false);toggle.setSaveEnabled(false);
        toggle.setChecked(enabled);toggle.setEnabled(hasLock);
        toggle.setOnCheckedChangeListener((view,checked)->{
            if(checked==enabled)return;
            // The control reflects only the committed preference, even if the user cancels.
            view.setChecked(enabled);
            setAppLock(checked);
        });
        card.addView(toggle,lp(-1,-2));
        TextView note=txt(!hasLock?"请先设置手机锁屏密码，即可使用应用锁。":
                enabled?"打开应用或从后台返回时，需用指纹或手机锁屏密码解锁。":
                "任何能使用这部已解锁手机的人，都可以查看和复制动态验证码。",14,SUB,false);
        note.setLineSpacing(dp(3),1);card.addView(note,lp(-1,-2));
        box.addView(card,margin(-1,-2,0,4,0,4));
        if(!hasLock)action(box,"前往手机安全设置",this::openSecurity);
        hint(box,"查看密钥和二维码、导出备份、删除账号始终需要验证身份。");
        if(enabled)primary(box,"立即锁定",()->{
            close();locked=true;ui.removeCallbacks(tick);forgetViews();gate();
        });
        if(!items.isEmpty())action(box,"导出加密备份",()->verify("导出加密备份",()->password(null)));
        action(box,"从备份恢复",()->pick(IN));
        action(box,"使用说明",()->message("使用说明","在「管理」中可切换「打开应用时验证身份」。关闭前需验证一次，随后打开应用可直接查看动态验证码。敏感操作仍需验证。\n\n从 Google 身份验证器迁移时，点「添加账号 → 导入 Google 验证器」，逐张扫码或从相册选择。确认后请核对验证码。\n\n在网站的两步验证设置中选择验证器应用。添加后，请将动态验证码填回网站完成绑定。\n\n点账号详情，验证身份后可查看二维码，点原始密钥旁的「复制密钥」可复制完整密钥。请勿分享给他人。若验证码无效，请检查手机是否启用了自动时间。\n\n账号加密保存在本机。卸载、清除数据或更换手机前请导出备份，并妥善保存网站恢复码和备份密码。\n\n安安验证器 1.3.0  ·  Android 11+\n二维码组件 ZXing Core 3.5.3（Apache 2.0）"));
        hint(box,"卸载或清除数据会删除本机账号。请先备份，并保留各网站的恢复码。");
    }
    void pick(int mode){
        close();
        Intent i=new Intent(mode==OUT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(mode==PHOTO?"image/*":mode==OUT?"application/octet-stream":"*/*");
        if(mode==OUT)i.putExtra(Intent.EXTRA_TITLE,"AnAn-"+System.currentTimeMillis()+".aabackup");
        try{startActivityForResult(i,mode);}catch(ActivityNotFoundException e){export=null;toast("没有可用的系统文件选择器");}
    }
    public void onActivityResult(int mode,int result,Intent data){
        super.onActivityResult(mode,result,data);
        if(result!=RESULT_OK||data==null){if(mode==OUT)export=null;return;}
        Uri uri=data.getData();
        Runnable next=()->{
            if(mode==SCAN){parse(data.getStringExtra("qr"));return;}
            if(uri==null||!"content".equals(uri.getScheme())){toast("无法打开文件");return;}
            if(mode==PHOTO)photo(uri);
            if(mode==IN)password(uri);
            if(mode==OUT){
                byte[] bytes=export;export=null;
                if(bytes==null){toast("请重新导出备份");return;}
                task("正在写入备份…","写入失败，请重新导出",()->{
                    try(OutputStream stream=getContentResolver().openOutputStream(uri,"wt")){
                        if(stream==null)throw new IOException();
                        stream.write(bytes);stream.flush();
                    }
                    return ()->toast("已导出加密备份");
                });
            }
        };
        if(locked||!visible)pending=next;else next.run();
    }
    void parse(String value){
        try{
            if(value==null)throw new IllegalArgumentException("没有读取到二维码");
            if(Migration.matches(value)){review(Migration.read(value,items));return;}
            form(Token.parse(value),false);
        }
        catch(IllegalArgumentException e){message("无法添加",e.getMessage());}
    }
    void photo(Uri uri){
        task("正在识别二维码…","请选清晰原图，可裁去二维码以外的文字并保留四周白边。",()->{
            Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,src)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                if(w>12000||h>12000)throw new IllegalArgumentException();
                decoder.setTargetSampleSize(Math.max(1,(Math.max(w,h)+2047)/2048));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            int w=bitmap.getWidth(),h=bitmap.getHeight();
            int[] p=new int[w*h];bitmap.getPixels(p,0,w,0,0,w,h);bitmap.recycle();
            String value=Qr.photo(new RGBLuminanceSource(w,h,p));
            return ()->parse(value);
        });
    }
    void password(Uri source){
        boolean out=source==null;
        LinearLayout box=panel(out?"导出加密备份":"恢复账号");
        hint(box,out?"请设置至少 12 个字符的独立密码。忘记密码将无法恢复。":"请输入导出备份时设置的密码。会保留现有账号，并跳过重复的密钥。");
        EditText pwd=field("备份密码",true),again=field("再次输入密码",true);
        box.addView(pwd,margin(-1,52,0,12,0,0));
        if(out)box.addView(again,margin(-1,52,0,10,0,0));
        primary(box,out?"加密并选择保存位置":"解密并检查",()->{
            String p=pwd.getText().toString();
            if(p.length()<12||p.trim().isEmpty()){toast("请输入至少 12 个字符的密码");return;}
            if(out&&!p.contentEquals(again.getText())){toast("两次输入的密码不一致");return;}
            char[] chars=p.toCharArray();pwd.setText("");again.setText("");
            List<Token> snapshot=new ArrayList<>(items);
            task(out?"正在加密…":"正在解密…",out?"加密失败，请重试":"无法恢复，请检查备份文件和密码",()->{
                if(out){
                    byte[] blob=Safe.backup(snapshot,chars);
                    return ()->{export=blob;pick(OUT);};
                }
                List<Token> backup=Safe.restore(Safe.read(getContentResolver().openInputStream(source)),chars);
                return ()->merge(backup);
            });
        });
    }
    void merge(List<Token> backup){
        List<Token> draft=new ArrayList<>(items);
        outer:for(Token t:backup){
            for(Token x:draft)if(t.same(x))continue outer;
            draft.add(t);
        }
        int added=draft.size()-items.size();
        if(added==0){message("无需恢复","备份中没有新账号。");return;}
        LinearLayout box=panel("确认恢复");
        hint(box,"新增 "+added+" 个账号，跳过 "+(backup.size()-added)+" 个重复账号。现有账号将保留。");
        primary(box,"确认恢复",()->{if(commit(draft))toast("已恢复 "+added+" 个账号");});
    }
    void task(String title,String err,Callable<Runnable> fn){
        LinearLayout box=panel(title);Dialog wait=sheet;int generation=epoch;
        box.addView(new ProgressBar(this),lp(-1,48));
        worker.execute(()->{
            try{
                Runnable done=fn.call();
                ui.post(()->{if(generation==epoch&&sheet==wait&&!locked){close();done.run();}});
            }catch(Exception e){
                ui.post(()->{if(generation==epoch&&sheet==wait&&!locked)message("操作未完成",err);});
            }
        });
    }
    LinearLayout panel(String title){
        // Reuse the dim layer when advancing between steps, dropping old content immediately.
        boolean reuse=sheet!=null&&sheet.isShowing();
        Dialog dialog=reuse?sheet:new Dialog(this){
            @Override public void onWindowFocusChanged(boolean focused){
                super.onWindowFocusChanged(focused);
                if(focused)SecretClipboard.onFocus();
            }
        };
        sheet=dialog;
        Window win=dialog.getWindow();
        if(!reuse){
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            win.setWindowAnimations(Motion.enabled()?R.style.PanelMotion:0);
            win.setBackgroundDrawable(round(WHITE,24));
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            dialog.setOnDismissListener(d->{if(sheet==dialog)sheet=null;});
        }else{
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(win.getDecorView().getWindowToken(),0);
        }
        LinearLayout box=col();pad(box,20,16,20,22);
        LinearLayout row=line();row.addView(txt(title,21,INK,true),weight());
        TextView x=button("×",BG,SUB,this::close);x.setTextSize(23);x.setContentDescription("关闭");
        row.addView(x,lp(42,42));box.addView(row,margin(-1,-2,0,0,0,14));
        ScrollView holder=new ScrollView(this);holder.addView(box);holder.setFocusableInTouchMode(true);
        dialog.setContentView(holder);
        if(reuse){
            holder.requestFocus();
            Motion.enter(box,dp(9),180,0,.18f);
        }else{
            dialog.show();
            win.setLayout(Math.min(dp(458),getWindowManager().getCurrentWindowMetrics().getBounds().width()-dp(30)),-2);
        }
        return box;
    }
    void close(){
        Dialog d=sheet;sheet=null;
        if(d!=null){
            if(!visible||!Motion.enabled())d.getWindow().setWindowAnimations(0);
            d.dismiss();
        }
    }
    void message(String title,String s){LinearLayout b=panel(title);hint(b,s);primary(b,"知道了",this::close);}
    void hint(LinearLayout b,String s){
        TextView v=txt(s,14,SUB,false);v.setLineSpacing(dp(3),1);
        b.addView(v,margin(-1,-2,0,9,0,7));
    }
    void action(LinearLayout b,String title,Runnable go){b.addView(button(title,BG,GREEN,go),margin(-1,-2,0,10,0,0));}
    void primary(LinearLayout b,String title,Runnable go){b.addView(button(title,GREEN,WHITE,go),margin(-1,-2,0,18,0,0));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    TextView txt(String str,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(str);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL),Typeface.BOLD);return v;
    }
    TextView center(String str,int size,int color,boolean bold){
        TextView v=txt(str,size,color,bold);v.setGravity(Gravity.CENTER);return v;
    }
    TextView button(String s,int bg,int fg,Runnable go){
        TextView v=center(s,15,fg,true);v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x30009784),round(bg,14),null));
        Motion.press(v);v.setMinHeight(dp(49));pad(v,4,5,4,5);v.setOnClickListener(x->go.run());v.setFocusable(true);return v;
    }
    EditText field(String hint,boolean secret){
        EditText v=new EditText(this);v.setHint(hint);v.setTextColor(INK);v.setHintTextColor(SUB);v.setTextSize(15);
        v.setSingleLine(true);v.setSaveEnabled(false);v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        v.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:0));
        v.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8193)});
        v.setBackground(round(BG,13));pad(v,14,5,14,5);return v;
    }
    String read(EditText v){return v.getText().toString().trim();}
    void ellip(TextView v){v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);}
    ImageView logo(){
        if(portrait==null){
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=4;
            portrait=BitmapFactory.decodeResource(getResources(),R.drawable.portrait,opts);
        }
        ImageView v=new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);v.setImageBitmap(portrait);
        v.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline shape){
                shape.setRoundRect(0,0,view.getWidth(),view.getHeight(),view.getWidth()*.26f);
            }
        });
        v.setClipToOutline(true);return v;
    }
    LinearLayout col(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    LinearLayout line(){LinearLayout v=new LinearLayout(this);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    LinearLayout.LayoutParams margin(int w,int h,int l,int t,int r,int b){
        LinearLayout.LayoutParams params=lp(w,h);params.setMargins(dp(l),dp(t),dp(r),dp(b));return params;
    }
    GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
}
