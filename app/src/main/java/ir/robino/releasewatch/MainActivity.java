package ir.robino.releasewatch;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;

public class MainActivity extends Activity {
    private Engine engine;
    private VisualStyle visual;
    private Dashboard dashboard;
    private LinearLayout recoveryList;
    private String dashboardError="";
    private boolean busy,checkingPre,scheduleOk,watching,backupBusy;
    private static final int SAVE_LIST=61, OPEN_LIST=62;
    private final Handler uiHandler=new Handler(Looper.getMainLooper());
    private final Runnable redraw=()->{if(watching&&!isDestroyed())render();};
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,key)->{
        if(key==null||key.endsWith(":tag")||key.endsWith(":preTag")||key.endsWith(":assetData")
            ||key.endsWith(":preAssetData")||key.endsWith(":error")||key.endsWith(":preError")
            ||key.equals("blockedUntil")||key.equals("repos")||key.equals(Engine.PRE_CHECK)||key.equals(Engine.ARCH)
            ||key.equals(Engine.ONLY_UPDATES)||key.endsWith(":preChecked")||key.endsWith(":pkg")||key.endsWith(":version")){
            uiHandler.removeCallbacks(redraw);uiHandler.postDelayed(redraw,180);
        }
    };
    @Override public void onCreate(Bundle b){
        setTheme(VisualStyle.isDark(this)?R.style.RwDark:R.style.RwLight);
        super.onCreate(b);
        visual=new VisualStyle(this);
        engine=new Engine(this);
        try{Engine.channel(this);scheduleOk=CheckJob.schedule(this);}
        catch(RuntimeException e){android.util.Log.w("UpdateWatch","Periodic checks unavailable",e);}
        try{
        dashboard=new Dashboard(this,engine,new Dashboard.Actions(){
            public void settings(){showSettings();}
            public void setPre(boolean on){engine.setIncludesPre(on);render();}
            public void scan(){check();}
            public void setOnlyUpdates(boolean enabled){engine.setOnlyUpdates(enabled);render();}
            public void release(String repo,String tag){
                openRelease(repo,tag);
            }
            public void files(String repo,boolean pre){showFiles(repo,pre);}
            public void notifications(){requestNotifications();}
        });
        setContentView(dashboard.root);
        }catch(RuntimeException | LinkageError e){recover(e);}
        render();
        if(b==null)share(getIntent());
        new Thread(()->{
            try{engine.hydrateStableAssets();}
            catch(RuntimeException e){android.util.Log.w("UpdateWatch","Asset refresh unavailable",e);}
        },"cached-release-assets").start();
    }
    @Override protected void onStart(){
        super.onStart();watching=true;engine.p.registerOnSharedPreferenceChangeListener(changes);
    }
    @Override protected void onStop(){
        watching=false;engine.p.unregisterOnSharedPreferenceChangeListener(changes);uiHandler.removeCallbacks(redraw);super.onStop();
    }
    @Override protected void onResume(){super.onResume();render();}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);share(i);}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);if(r==19)render();
    }
    private void share(Intent i){
        if(i==null||!Intent.ACTION_SEND.equals(i.getAction()))return;
        String t=i.getStringExtra(Intent.EXTRA_TEXT);
        if(t!=null){
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("https://github\\.com/[^\\s]+",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(t);
            if(m.find())edit(null,m.group(),null);
        }
    }
    private int dp(int d){return (int)(d*getResources().getDisplayMetrics().density+.5f);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private TextView label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);return v;}
    private Button button(String t,View.OnClickListener cb){Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setOnClickListener(cb);return b;}
    private void check(){
        if(busy||engine.repos().isEmpty()||System.currentTimeMillis()<engine.p.getLong("blockedUntil",0))return;
        final boolean pre=engine.includesPre();
        busy=true;checkingPre=pre;render();
        new Thread(()->{
            try{engine.check(pre);}
            catch(RuntimeException e){android.util.Log.w("UpdateWatch","Manual check failed",e);}
            finally{runOnUiThread(()->{
                busy=false;if(!isFinishing()&&!isDestroyed())render();
            });}
        },"release-manual").start();
    }
    private void render(){
        if(dashboard!=null)try{
            dashboard.render(busy,checkingPre,scheduleOk);
            return;
        }catch(RuntimeException | LinkageError e){recover(e);}
        renderRecovery();
    }
    private void recover(Throwable e){
        android.util.Log.e("UpdateWatch","Dashboard failed; using compatibility view",e);
        dashboard=null;dashboardError=e.getClass().getSimpleName();
        for(StackTraceElement frame:e.getStackTrace()){
            if(frame.getClassName().startsWith("ir.robino.releasewatch.")){
                String type=frame.getClassName().substring("ir.robino.releasewatch.".length());
                dashboardError+=" · "+type+"."+frame.getMethodName()+":"+frame.getLineNumber();
                break;
            }
        }
        LinearLayout outer=column();outer.setPadding(dp(16),dp(10),dp(16),dp(10));
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.addView(label("آپدیت‌بان · نمای ساده",21));
        outer.addView(label("صفحهٔ اصلی باز نشد. فهرست و تنظیمات محفوظ‌اند. کد: "+dashboardError,14));
        ScrollView scroll=new ScrollView(this);
        recoveryList=column();scroll.addView(recoveryList);
        outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(outer);
    }
    private void renderRecovery(){
        if(recoveryList==null)return;
        recoveryList.removeAllViews();
        recoveryList.addView(button("تنظیمات",v->showSettings()));
        boolean pre=engine.includesPre();
        Switch toggle=new Switch(this);
        toggle.setText("بررسی پیش‌انتشارها");
        toggle.setChecked(pre);toggle.setEnabled(!busy);
        toggle.setOnCheckedChangeListener((v,on)->{engine.setIncludesPre(on);render();});
        recoveryList.addView(toggle);
        Button scan=button(pre?"بررسی پایدار و پیش‌انتشار":"بررسی نسخه‌های پایدار",v->check());
        scan.setEnabled(!busy&&!engine.repos().isEmpty()&&System.currentTimeMillis()>=engine.p.getLong("blockedUntil",0));
        recoveryList.addView(scan);
        if(busy)recoveryList.addView(label("در حال بررسی…",14));
        Switch filter=new Switch(this);
        filter.setText("فقط آپدیت‌دارها");filter.setChecked(engine.onlyUpdates());
        filter.setOnCheckedChangeListener((v,on)->{engine.setOnlyUpdates(on);render();});
        recoveryList.addView(filter);
        List<WatchList.Row> visible=WatchList.visible(engine.dashboardRows(pre),engine.onlyUpdates());
        if(visible.isEmpty())recoveryList.addView(label(engine.onlyUpdates()?"آپدیت جدیدی پیدا نشد":"از تنظیمات ریپو اضافه کن.",14));
        for(WatchList.Row row:visible){
            String repo=row.repo;
            recoveryList.addView(label(row.label+"  ·  "+repo,17));
            if(row.newer)recoveryList.addView(label(row.ready?"نسخهٔ جدیدتر · آمادهٔ دانلود":"نسخهٔ جدیدتر · بدون فایل پیشنهادی",14));
            recoveryList.addView(label("نسخهٔ نصب‌شده: "+engine.local(repo),14));
            recoveryChannel(repo,false);
            if(pre)recoveryChannel(repo,true);
            recoveryList.addView(button("انتشارهای گیت‌هاب",v->openRelease(repo,"")));
        }
    }
    private void recoveryChannel(String repo,boolean pre){
        String tag=engine.tag(repo,pre), error=engine.error(repo,pre), channel=pre?"پیش‌انتشار":"پایدار";
        List<ApkAssets.Choice> files=engine.candidates(repo,pre);
        recoveryList.addView(label(channel+": "+(tag.isEmpty()?"—":tag),14));
        if(!error.isEmpty())recoveryList.addView(label(error,14));
        if(!tag.isEmpty())recoveryList.addView(button((files.isEmpty()?"جزئیات ":"دانلود ")+channel,v->showFiles(repo,pre)));
    }
    private LinearLayout dialogContent(){
        LinearLayout l=column();l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        l.setPadding(dp(20),dp(10),dp(20),dp(12));return l;
    }
    private ScrollView scrollContent(LinearLayout l){
        ScrollView scroll=new ScrollView(this);scroll.addView(l);return scroll;
    }
    private void section(LinearLayout l,String text){
        TextView header=label(text,17);header.setTypeface(null,android.graphics.Typeface.BOLD);
        if(Build.VERSION.SDK_INT>=28)header.setAccessibilityHeading(true);header.setPadding(0,dp(12),0,dp(5));l.addView(header);
    }
    private LinearLayout surfaceGroup(LinearLayout parent){
        LinearLayout group=column();group.setPadding(dp(13),dp(10),dp(13),dp(12));
        group.setBackground(visual.round(visual.subtle,17,0));
        LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(-1,-2);slot.bottomMargin=dp(10);
        parent.addView(group,slot);return group;
    }
    private void intro(LinearLayout parent,String title,String description){
        TextView header=visual.text(title,17,visual.ink,true);
        if(Build.VERSION.SDK_INT>=28)header.setAccessibilityHeading(true);
        parent.addView(header);
        TextView note=visual.text(description,13,visual.muted,false);
        note.setPadding(0,dp(4),0,dp(8));parent.addView(note);
    }
    private Button settingButton(String title,int icon,Runnable action){
        Button b=visual.button(title,visual.surface,visual.ink,icon,action);
        visual.style(b,visual.surface,visual.ink,12,visual.outline);return b;
    }
    private void showSettings(){
        LinearLayout form=dialogContent();
        LinearLayout repos=surfaceGroup(form);
        intro(repos,"مدیریت برنامه‌ها","افزودن، ویرایش یا حذف ریپوهای فهرست پیگیری");
        repos.addView(settingButton("ریپوهای اضافه‌شده",R.drawable.rw_package,()->showRepoManager()));
        LinearLayout arch=surfaceGroup(form);
        String[] abis=Engine.abis();
        intro(arch,"معماری دانلود",abis.length==0?"معماری گوشی قابل تشخیص نیست.":"معماری‌های این گوشی: "+String.join("، ",abis));
        Button picker=settingButton(architectureLabel(),0,()->{});
        picker.setOnClickListener(v->chooseArchitecture(picker));
        arch.addView(picker);
        TextView fallback=visual.text("اگر فایل معماری انتخاب‌شده نباشد، Universal پیشنهاد می‌شود.",12,visual.muted,false);
        fallback.setPadding(0,dp(6),0,0);arch.addView(fallback);
        LinearLayout backup=surfaceGroup(form);
        intro(backup,"پشتیبان فهرست","ریپوها را با JSON منتقل کن. ورود فایل موارد قبلی را بازنویسی نمی‌کند.");
        Button export=settingButton("خروجی JSON",R.drawable.rw_download,()->{});
        Button importFile=settingButton("ورود JSON",R.drawable.rw_package,()->{});
        LinearLayout backupActions=new LinearLayout(this);
        LinearLayout.LayoutParams exportSlot=new LinearLayout.LayoutParams(0,-2,1);exportSlot.setMarginEnd(dp(6));
        backupActions.addView(export,exportSlot);
        backupActions.addView(importFile,new LinearLayout.LayoutParams(0,-2,1));
        backup.addView(backupActions);
        AlertDialog confirm=new AlertDialog.Builder(this).setTitle("تنظیمات")
            .setView(scrollContent(form)).setNegativeButton("بستن",null).create();
        export.setOnClickListener(v->{if(!backupBusy){confirm.dismiss();chooseBackup(true);}});
        importFile.setOnClickListener(v->{if(!backupBusy){confirm.dismiss();chooseBackup(false);}});
        confirm.show();
    }
    private void showRepoManager(){
        LinearLayout form=dialogContent();
        TextView summary=label("",15);form.addView(summary);
        TextView empty=label("فهرست خالی است. با «افزودن ریپو» شروع کن.",15);form.addView(empty);
        ListView list=new ListView(this);
        list.setDividerHeight(dp(1));
        List<String> keys=new ArrayList<>();
        ArrayAdapter<String> rows=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());
        list.setAdapter(rows);
        int height=Math.max(dp(120),Math.min(dp(370),getResources().getDisplayMetrics().heightPixels/2));
        Runnable refresh=()->{
            keys.clear();keys.addAll(engine.repos());
            keys.sort(Comparator.comparing((String r)->engine.appLabel(r),String.CASE_INSENSITIVE_ORDER).thenComparing(r->r));
            List<String> names=new ArrayList<>();
            for(String repo:keys)names.add(engine.appLabel(repo)+"\n\u2068"+repo+"\u2069");
            rows.setNotifyOnChange(false);rows.clear();rows.addAll(names);rows.notifyDataSetChanged();
            summary.setText(keys.size()+" ریپو · برای ویرایش یا حذف، روی ریپو بزن.");
            empty.setVisibility(keys.isEmpty()?View.VISIBLE:View.GONE);
            list.setVisibility(keys.isEmpty()?View.GONE:View.VISIBLE);
        };
        form.addView(visual.button("افزودن ریپو",visual.accent,visual.onAccent,R.drawable.rw_package,()->edit(null,null,refresh)));
        form.addView(list,new LinearLayout.LayoutParams(-1,height));
        list.setOnItemClickListener((parent,view,position,id)->{
            if(position<keys.size())showRepoActions(keys.get(position),refresh);
        });
        refresh.run();
        new AlertDialog.Builder(this).setTitle("ریپوهای اضافه‌شده").setView(form)
            .setNegativeButton("بستن",null).show();
    }
    private void showRepoActions(String repo,Runnable refresh){
        new AlertDialog.Builder(this).setTitle(repo)
            .setItems(new String[]{"ویرایش ریپو","حذف ریپو"},(d,i)->{
                if(i==0){edit(repo,null,refresh);return;}
                new AlertDialog.Builder(this).setTitle("حذف از فهرست پیگیری")
                    .setMessage(repo+"\n\nخودِ برنامه روی گوشی حذف نمی‌شود.")
                    .setNegativeButton("انصراف",null).setPositiveButton("حذف ریپو",(dd,w)->{
                        engine.remove(repo);render();refresh.run();
                    }).show();
            }).setNegativeButton("بستن",null).show();
    }
    private String architectureLabel(){
        String mode=engine.architecture();
        return ApkAssets.AUTO.equals(mode)?"انتخاب معماری: خودکار (گوشی)":"انتخاب معماری: "+mode;
    }
    private void chooseArchitecture(Button display){
        String[] modes=ApkAssets.supportedPreferences(), abis=Engine.abis();
        String[] choices=modes.clone();
        choices[0]="خودکار (پیشنهادی)";
        Set<String> supported=new HashSet<>(Arrays.asList(abis));
        for(int i=1;i<choices.length;i++)if(abis.length>0&&!supported.contains(modes[i])) choices[i]+="  ·  خارج از فهرست این گوشی";
        int current=Arrays.asList(modes).indexOf(engine.architecture());
        new AlertDialog.Builder(this).setTitle("معماری فایل APK").setSingleChoiceItems(choices,current,(d,i)->{
            engine.setArchitecture(modes[i]);display.setText(architectureLabel());d.dismiss();render();
        }).setNegativeButton("انصراف",null).show();
    }
    private void chooseBackup(boolean export){
        Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(export?"application/json":"*/*");
        if(export)i.putExtra(Intent.EXTRA_TITLE,"ReleaseWatch-list.json");
        try{startActivityForResult(i,export?SAVE_LIST:OPEN_LIST);}
        catch(ActivityNotFoundException e){toast("فایل‌گردان اندروید در دسترس نیست.");}
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request!=SAVE_LIST&&request!=OPEN_LIST)||result!=RESULT_OK||data==null||backupBusy)return;
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme())){toast("فایل قابل دسترسی نیست.");return;}
        backupBusy=true;
        new Thread(()->{
            List<WatchBackup.Entry> imported=null;String error=null;boolean success=false;
            try{
                if(request==SAVE_LIST){
                    byte[] content=WatchBackup.encode(engine.backupRows());
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();
                        out.write(content);
                    }
                }else{
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new IOException();
                        imported=WatchBackup.decode(in);
                    }
                }
                success=true;
            }catch(Exception e){error=request==SAVE_LIST?"ذخیرهٔ فایل انجام نشد.":"فایل با پشتیبان آپدیت‌بان سازگار نیست یا خوانده نشد.";}
            final List<WatchBackup.Entry> rows=imported;final String message=error;final boolean ok=success;
            runOnUiThread(()->{
                backupBusy=false;if(isFinishing()||isDestroyed())return;
                if(!ok){toast(message);return;}
                if(request==SAVE_LIST)toast("فهرست در فایل JSON ذخیره شد.");
                else previewImport(rows);
            });
        },"watch-list-file").start();
    }
    private void previewImport(List<WatchBackup.Entry> rows){
        int added=WatchBackup.additions(engine.repos(),rows).size();
        if(added==0){toast(rows.isEmpty()?"فهرست فایل خالی است.":"همهٔ ریپوهای این فایل از قبل در فهرست هستند.");return;}
        new AlertDialog.Builder(this).setTitle("ورود فهرست")
            .setMessage(added+" مورد جدید اضافه می‌شود. "+(rows.size()-added)+" مورد تکراری دست‌نخورده می‌ماند. هیچ برنامه‌ای نصب نمی‌شود.")
            .setNegativeButton("انصراف",null).setPositiveButton("افزودن",(dialog,w)->{
                if(backupBusy)return;backupBusy=true;
                new Thread(()->{
                    int outcome;
                    try{outcome=engine.importRows(rows);}
                    catch(RuntimeException e){outcome=-2;}
                    final int saved=outcome;
                    runOnUiThread(()->{
                        backupBusy=false;if(isFinishing()||isDestroyed())return;
                        if(saved<0){toast(saved==-1?"فهرست از سقف ۵۰۰ مورد عبور می‌کند.":"ذخیرهٔ فهرست تأیید نشد.");return;}
                        toast(saved+" مورد اضافه شد.");render();
                    });
                },"watch-list-import").start();
            }).show();
    }
    private void requestNotifications(){
        if(Build.VERSION.SDK_INT>=33&&!engine.p.getBoolean("asked",false)){
            engine.p.edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},19);
        }else startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));
    }
    private void showFiles(String repo,boolean pre){
        if(pre&&!engine.includesPre())return;
        String tag=engine.tag(repo,pre), channel=pre?"پیش‌انتشار":"پایدار";
        List<ApkAssets.Choice> choices=engine.candidates(repo,pre);
        ReleaseStatus status=engine.releaseStatus(repo,pre,choices.size());
        LinearLayout details=dialogContent();
        LinearLayout release=surfaceGroup(details);
        intro(release,engine.appLabel(repo),architectureLabel());
        TextView version=visual.text(tag.isEmpty()?"—":tag,20,visual.ink,true);
        version.setTextDirection(View.TEXT_DIRECTION_LTR);version.setGravity(Gravity.RIGHT);release.addView(version);
        if(!choices.isEmpty()){
            if("universal".equals(choices.get(0).abi))
                details.addView(label("فایل اختصاصی پیدا نشد؛ نسخهٔ عمومی (Universal) نمایش داده می‌شود.",14));
            if(status.kind==ReleaseStatus.Kind.ERROR)details.addView(label("این فایل مربوط به آخرین بررسی موفق است.",14));
            if(status.kind==ReleaseStatus.Kind.OLDER)details.addView(label("این انتشار از نسخهٔ نصب‌شده قدیمی‌تر است.",14));
            if(status.kind==ReleaseStatus.Kind.UNKNOWN)details.addView(label("جدیدتر بودن این نسخه مشخص نیست.",14));
            section(details,"۱. فایل APK را دانلود کن");
            details.addView(label("دکمهٔ دانلود، فایل رسمی را در مرورگر باز می‌کند.",14));
            for(ApkAssets.Choice c:choices){
                LinearLayout file=surfaceGroup(details);
                TextView name=visual.text(c.name,14,visual.ink,true);
                name.setTextDirection(View.TEXT_DIRECTION_LTR);name.setGravity(Gravity.RIGHT);file.addView(name);
                String size=c.bytes<=0?"":String.format(Locale.ROOT,"  ·  %.1f MB",c.bytes/1000000.0);
                TextView variant=visual.text(c.abi+size,13,visual.muted,false);
                variant.setTextDirection(View.TEXT_DIRECTION_LTR);variant.setGravity(Gravity.RIGHT);
                variant.setPadding(0,dp(3),0,dp(8));file.addView(variant);
                Button download=visual.button("شروع دانلود در مرورگر",visual.accent,visual.onAccent,R.drawable.rw_download,()->open(Uri.parse(c.url)));
                download.setContentDescription("شروع دانلود در مرورگر: "+c.name);
                file.addView(download);
            }
            section(details,"۲. فایل دانلودشده را باز کن");
            details.addView(label("از بخش دانلودهای مرورگر، APK را باز کن و پیام نصب اندروید را بررسی کن. نصب خودکار نیست؛ معماری از نام فایل تشخیص داده می‌شود و سازگاری نصب به امضا و نسخه هم بستگی دارد.",14));
        }else{
            section(details,"فایل قابل دانلود پیدا نشد");
            String why=!engine.assetListLoaded(repo,pre)?"فهرست فایل‌ها آماده نیست؛ دوباره نسخه‌ها را بررسی کن.":
                status.kind==ReleaseStatus.Kind.NO_APK?"این انتشار APK ندارد.":
                "فایل معماری انتخابی یا Universal پیدا نشد؛ فایل معماری دیگری پیشنهاد نمی‌شود.";
            details.addView(label(why,14));
        }
        new AlertDialog.Builder(this).setTitle("دانلود "+channel)
            .setView(scrollContent(details))
            .setNeutralButton("صفحهٔ انتشار",(d,w)->openRelease(repo,tag))
            .setNegativeButton("بستن",null).show();
    }
    private void openRelease(String repo,String tag){
        open(Uri.parse("https://github.com/"+repo+(tag.isEmpty()?"/releases":"/releases/tag/"+Uri.encode(tag))));
    }
    private void open(Uri uri){
        try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}
        catch(ActivityNotFoundException e){Toast.makeText(this,"مرورگر در دسترس نیست",Toast.LENGTH_SHORT).show();}
    }
    private EditText field(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextDirection(View.TEXT_DIRECTION_LTR);return e;}
    private void edit(String repo,String prefill,Runnable onSaved){
        EditText url=field("https://github.com/owner/repo");
        EditText ver=field("نسخهٔ نصب‌شده برای ورود دستی (اختیاری)");
        String[] pkg={repo==null?"":engine.read(repo,"pkg")};
        if(repo!=null){url.setText("https://github.com/"+repo);ver.setText(engine.read(repo,"version"));}
        else if(prefill!=null)url.setText(prefill);
        LinearLayout wrap=column();wrap.setPadding(dp(16),0,dp(16),0);
        wrap.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);wrap.addView(url);
        TextView selected=label(pkg[0].isEmpty()?"برنامه‌ای انتخاب نشده":pkg[0],14);
        final String[] appName={""};
        Button suggest=button("پیشنهاد ریپو از گیت‌هاب",v->{});
        suggest.setEnabled(false);
        suggest.setOnClickListener(v->suggestRepo(pkg[0],appName[0],pkg,url,suggest));
        wrap.addView(button("انتخاب از برنامه‌های گوشی",v->new AppPicker(this).show((name,label)->{
            pkg[0]=name;appName[0]=label;selected.setText(label+"  ·  "+name);ver.setEnabled(false);
            suggest.setEnabled(repo==null);
        })));
        wrap.addView(selected);
        if(repo==null)wrap.addView(suggest);
        wrap.addView(button("استفاده از نسخهٔ دستی",v->{pkg[0]="";appName[0]="";suggest.setEnabled(false);
            selected.setText("برنامه‌ای انتخاب نشده");ver.setEnabled(true);}));
        wrap.addView(ver);ver.setEnabled(pkg[0].isEmpty());
        ScrollView editScroll=new ScrollView(this);editScroll.addView(wrap);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(repo==null?"پیگیری یک مخزن":"ویرایش مخزن")
            .setView(editScroll).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",null);
        AlertDialog dialog=b.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String r=Rules.repo(url.getText().toString());
            if(r==null){url.setError("لینک معتبر مخزن گیت‌هاب را وارد کن");return;}
            String version=ver.getText().toString().trim();
            if(version.length()>128||version.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT)){
                ver.setError("نسخهٔ دستی باید کوتاه و بدون نویسهٔ کنترلی باشد");return;
            }
            WatchList.Edit result=engine.saveRepo(repo,r,pkg[0],version);
            switch(result){
                case DUPLICATE:url.setError("این مخزن از قبل در فهرست است");return;
                case FULL:toast("فهرست به سقف ۵۰۰ ریپو رسیده.");return;
                case MISSING:toast("این ریپو دیگر در فهرست نیست.");dialog.dismiss();if(onSaved!=null)onSaved.run();return;
                default:
                    dialog.dismiss();render();
                    if(onSaved!=null)onSaved.run();
                    if(result==WatchList.Edit.ADDED||result==WatchList.Edit.MOVED)check();
            }
        });
    }
    private void suggestRepo(String pkg,String label,String[] selected,EditText url,Button trigger){
        if(pkg.isEmpty()||!trigger.isEnabled())return;
        trigger.setEnabled(false);trigger.setText("در حال جست‌وجو در گیت‌هاب…");
        new Thread(()->{
            try{
                List<RepoSearch.Result> results=RepoSearch.search(pkg,label);
                runOnUiThread(()->{
                    if(isDestroyed()||!url.isAttachedToWindow())return;
                    resetSuggestion(trigger,selected);
                    if(!pkg.equals(selected[0]))return;
                    if(results.isEmpty()){Toast.makeText(this,"نتیجه‌ای پیدا نشد؛ لینک رسمی را دستی وارد کن.",Toast.LENGTH_LONG).show();return;}
                    String[] names=new String[results.size()];
                    for(int i=0;i<names.length;i++)names[i]=results.get(i).display();
                    new AlertDialog.Builder(this).setTitle("ریپوهای احتمالی؛ نیاز به تأیید")
                        .setItems(names,(d,w)->{
                            String repo=results.get(w).repo, link="https://github.com/"+repo;
                            new AlertDialog.Builder(this).setTitle(repo)
                                .setMessage("رسمی بودن این ریپو قطعی نیست. قبل از ذخیره ناشر یا صفحهٔ پروژه را بررسی کن.")
                                .setNegativeButton("انصراف",null).setNeutralButton("دیدن ریپو",(dd,ww)->open(Uri.parse(link)))
                                .setPositiveButton("انتخاب ریپو",(dd,ww)->url.setText(link)).show();
                        }).setNegativeButton("انصراف",null).show();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                   if(isDestroyed()||!url.isAttachedToWindow())return;
                   resetSuggestion(trigger,selected);
                   if(!pkg.equals(selected[0]))return;
                   Toast.makeText(this,"جست‌وجوی گیت‌هاب انجام نشد؛ بعداً امتحان کن یا لینک را دستی وارد کن.",Toast.LENGTH_LONG).show();
                });
            }
        },"repo-suggestion").start();
    }
    private void resetSuggestion(Button b,String[] selected){b.setEnabled(!selected[0].isEmpty());b.setText("پیشنهاد ریپو از گیت‌هاب");}
}
