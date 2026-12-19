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
    private AppShell shell;
    private Runnable backAction;
    private DownloadPage downloadPage;
    private int currentTab=0;
    private LinearLayout recoveryList,recoveryRoot;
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
    @Override protected void attachBaseContext(Context base){
        super.attachBaseContext(AppAppearance.context(base));
    }
    @Override public void onCreate(Bundle b){
        setTheme(VisualStyle.isDark(this)?R.style.RwDark:R.style.RwLight);
        super.onCreate(b);
        visual=new VisualStyle(this);
        engine=new Engine(this);
        shell=new AppShell(this,visual,()->onBackPressed(),n->showPrimary(n));
        setContentView(shell.root);
        try{Engine.channel(this);scheduleOk=CheckJob.schedule(this);}
        catch(RuntimeException e){android.util.Log.w("UpdateWatch","Periodic checks unavailable",e);}
        try{
        dashboard=new Dashboard(this,engine,new Dashboard.Actions(){
            public void settings(){showPrimary(1);}
            public void setPre(boolean on){engine.setIncludesPre(on);render();}
            public void scan(){check();}
            public void setOnlyUpdates(boolean enabled){engine.setOnlyUpdates(enabled);render();}
            public void release(String repo,String tag){
                openRelease(repo,tag);
            }
            public void files(String repo,boolean pre){showFiles(repo,pre);}
            public void notifications(){requestNotifications();}
        });
        showPrimary(b==null?0:b.getInt("primary",0));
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
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("primary",currentTab);}
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed(){
        if(backAction!=null){backAction.run();return;}
        if(currentTab!=0&&dashboard!=null){showPrimary(0);return;}
        super.onBackPressed();
    }
    @Override protected void onDestroy(){
        if(downloadPage!=null){downloadPage.close();downloadPage=null;}
        super.onDestroy();
    }
    private void screen(View view,String title,String subtitle,Runnable back){
        backAction=back;shell.show(view,title,subtitle,-1);
    }
    private void showPrimary(int selected){
        currentTab=selected<0||selected>2?0:selected;
        backAction=null;
        if(currentTab==1){showRepoManager();return;}
        if(currentTab==2){showSettings();return;}
        if(dashboard!=null){
            shell.show(dashboard.root,getString(R.string.l10n_main_app),getString(R.string.l10n_main_home_note),0);
            render();
        }else if(recoveryRoot!=null){
            shell.show(recoveryRoot,getString(R.string.l10n_main_app),getString(R.string.l10n_main_recovery_note),0);renderRecovery();
        }
    }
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
    private LinearLayout column(){return visual.column();}
    private TextView label(String t,int size){return visual.text(t,size,visual.ink,false);}
    private Button button(String t,View.OnClickListener cb){
        Button b=visual.button(t,visual.subtle,visual.ink,0,()->{});b.setOnClickListener(cb);return b;
    }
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
        outer.setLayoutDirection(I18n.direction(this));
        outer.addView(label(getString(R.string.l10n_main_recovery_title),21));
        outer.addView(label(getString(R.string.l10n_main_recovery_error, dashboardError),14));
        ScrollView scroll=new ScrollView(this);
        recoveryList=column();scroll.addView(recoveryList);
        outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        recoveryRoot=outer;
        if(currentTab==0&&backAction==null) shell.show(outer,getString(R.string.l10n_main_app),getString(R.string.l10n_main_recovery_note),0);
    }
    private void renderRecovery(){
        if(recoveryList==null)return;
        recoveryList.removeAllViews();
        recoveryList.addView(button(getString(R.string.l10n_main_settings),v->showSettings()));
        boolean pre=engine.includesPre();
        Switch toggle=new Switch(this);
        toggle.setText(getString(R.string.l10n_main_check_pre));
        toggle.setChecked(pre);toggle.setEnabled(!busy);
        toggle.setOnCheckedChangeListener((v,on)->{engine.setIncludesPre(on);render();});
        recoveryList.addView(toggle);
        Button scan=button(pre?getString(R.string.l10n_main_check_both):getString(R.string.l10n_main_check_stable),v->check());
        scan.setEnabled(!busy&&!engine.repos().isEmpty()&&System.currentTimeMillis()>=engine.p.getLong("blockedUntil",0));
        recoveryList.addView(scan);
        if(busy)recoveryList.addView(label(getString(R.string.l10n_main_checking),14));
        Switch filter=new Switch(this);
        filter.setText(getString(R.string.l10n_main_updates_only));filter.setChecked(engine.onlyUpdates());
        filter.setOnCheckedChangeListener((v,on)->{engine.setOnlyUpdates(on);render();});
        recoveryList.addView(filter);
        List<WatchList.Row> visible=WatchList.visible(engine.dashboardRows(pre),engine.onlyUpdates());
        if(visible.isEmpty())recoveryList.addView(label(engine.onlyUpdates()?getString(R.string.l10n_main_no_updates):getString(R.string.l10n_main_add_from_settings),14));
        for(WatchList.Row row:visible){
            String repo=row.repo;
            recoveryList.addView(label(row.label+"  ·  "+repo,17));
            if(row.newer)recoveryList.addView(label(row.ready?getString(R.string.l10n_main_new_ready):getString(R.string.l10n_main_new_unavailable),14));
            recoveryList.addView(label(getString(R.string.l10n_main_installed_detail, engine.local(repo)),14));
            recoveryChannel(repo,false);
            if(pre)recoveryChannel(repo,true);
            recoveryList.addView(button(getString(R.string.l10n_main_github_releases),v->openRelease(repo,"")));
        }
    }
    private void recoveryChannel(String repo,boolean pre){
        String tag=engine.tag(repo,pre), error=engine.error(repo,pre), channel=pre?getString(R.string.l10n_main_prerelease):getString(R.string.l10n_main_stable);
        List<ApkAssets.Choice> files=engine.candidates(repo,pre);
        recoveryList.addView(label(channel+": "+(tag.isEmpty()?"—":tag),14));
        if(!error.isEmpty())recoveryList.addView(label(error,14));
        if(!tag.isEmpty())recoveryList.addView(button(getString(files.isEmpty()?R.string.l10n_main_details_channel:R.string.l10n_main_download_channel, channel),v->showFiles(repo,pre)));
    }
    private void intro(LinearLayout parent,String title,String description){
        TextView header=visual.text(title,17,visual.ink,true);visual.heading(header);parent.addView(header);
        if(!description.isEmpty()) visual.place(parent,visual.text(description,13,visual.muted,false),4);
    }
    private Button primary(String title,int icon,Runnable action){
        return visual.button(title,visual.accent,visual.onAccent,icon,action);
    }
    private Button secondary(String title,int icon,Runnable action){
        Button b=visual.button(title,visual.surface,visual.ink,icon,action);
        visual.style(b,visual.surface,visual.ink,14,visual.outline);return b;
    }
    private void showSettings(){
        LinearLayout form=visual.canvas();
        LinearLayout language=visual.card(form);
        intro(language,getString(R.string.l10n_theme_appearance),getString(R.string.l10n_theme_appearance_help));
        visual.place(language,secondary(getString(R.string.l10n_theme_selected,themeName(AppAppearance.theme(this))),
            0,()->showTheme()),10);
        visual.place(language,secondary(getString(R.string.l10n_main_language_selected,
            getString(I18n.EN.equals(I18n.language(this))?R.string.l10n_main_english:R.string.l10n_main_persian)),
            0,()->showLanguage()),10);
        LinearLayout arch=visual.card(form);
        intro(arch,getString(R.string.l10n_main_download),getString(R.string.l10n_main_download_settings));
        visual.place(arch,secondary(architectureLabel(),R.drawable.rw_package,()->showArchitecture()),10);
        visual.place(arch,visual.text(getString(R.string.l10n_main_architecture_policy),13,visual.muted,false),8);
        LinearLayout notices=visual.card(form);
        intro(notices,getString(R.string.l10n_main_notifications),getString(R.string.l10n_main_notification_scope));
        visual.place(notices,secondary(getString(R.string.l10n_main_notification_settings),0,()->requestNotifications()),10);
        LinearLayout backup=visual.card(form);
        intro(backup,getString(R.string.l10n_main_backup),getString(R.string.l10n_main_backup_help));
        visual.place(backup,secondary(getString(R.string.l10n_main_export_json),R.drawable.rw_download,()->chooseBackup(true)),10);
        visual.place(backup,secondary(getString(R.string.l10n_main_import_json),R.drawable.rw_package,()->chooseBackup(false)),7);
        LinearLayout about=visual.card(form);
        intro(about,getString(R.string.l10n_main_about),getString(R.string.l10n_main_about_help));
        visual.place(about,secondary(getString(R.string.l10n_main_view_source),R.drawable.rw_external,
            ()->open(Uri.parse("https://github.com/salmanSiadat/updateban"))),10);
        shell.show(visual.scroll(form),getString(R.string.l10n_main_settings),getString(R.string.l10n_main_settings_note),2);
    }
    private String themeName(ThemeMode mode){
        switch(mode){
            case LIGHT:return getString(R.string.l10n_theme_light);
            case DARK:return getString(R.string.l10n_theme_dark);
            default:return getString(R.string.l10n_theme_system);
        }
    }
    private void showTheme(){
        LinearLayout page=visual.canvas();
        LinearLayout card=visual.card(page);
        intro(card,getString(R.string.l10n_theme_title),getString(R.string.l10n_theme_help));
        ThemeMode selected=AppAppearance.theme(this);
        for(ThemeMode mode:ThemeMode.values()){
            boolean active=mode==selected;
            Button choice=secondary(themeName(mode),active?R.drawable.rw_check:0,()->changeTheme(mode));
            choice.setSelected(active);
            visual.place(card,choice,8);
        }
        screen(visual.scroll(page),getString(R.string.l10n_theme_title),"",()->showPrimary(2));
    }
    private void changeTheme(ThemeMode mode){
        if(AppAppearance.theme(this)==mode){showPrimary(2);return;}
        if(!AppAppearance.selectTheme(this,mode)){toast(getString(R.string.l10n_theme_save_failed));return;}
        currentTab=2;backAction=null;
        recreate();
    }
    private void showLanguage(){
        LinearLayout page=visual.canvas();
        LinearLayout card=visual.card(page);
        intro(card,getString(R.string.l10n_main_language),getString(R.string.l10n_main_language_pick));
        String current=I18n.language(this);
        visual.place(card,secondary(getString(R.string.l10n_main_persian),I18n.FA.equals(current)?R.drawable.rw_check:0,
              ()->changeLanguage(I18n.FA)),10);
        visual.place(card,secondary(getString(R.string.l10n_main_english),I18n.EN.equals(current)?R.drawable.rw_check:0,
              ()->changeLanguage(I18n.EN)),7);
        screen(visual.scroll(page),getString(R.string.l10n_main_language),"",()->showPrimary(2));
    }
    private void changeLanguage(String language){
        if(I18n.language(this).equals(language)){showPrimary(2);return;}
        if(!I18n.select(this,language)){toast(getString(R.string.l10n_main_language_failed));return;}
        currentTab=2;backAction=null;
        recreate();
    }
    private void showRepoManager(){
        LinearLayout form=visual.canvas();
        LinearLayout lead=visual.card(form);
        intro(lead,getString(R.string.l10n_main_watchlist),getString(R.string.l10n_main_watchlist_help));
        visual.place(lead,primary(getString(R.string.l10n_main_repo_add),R.drawable.rw_plus,()->edit(null,null,()->showPrimary(1))),11);
        EditText search=field(getString(R.string.l10n_main_repo_search));search.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        visual.place(form,search,10);
        TextView summary=visual.text("",13,visual.muted,false);visual.place(form,summary,8);
        ListView list=new ListView(this);list.setDividerHeight(dp(1));list.setCacheColorHint(android.graphics.Color.TRANSPARENT);
        list.setBackground(visual.round(visual.surface,20,visual.outline));
        final List<String> all=new ArrayList<>(engine.repos()), visible=new ArrayList<>();
        final Map<String,String> labels=new HashMap<>();
        for(String repo:all)labels.put(repo,engine.appLabel(repo));
        all.sort(Comparator.comparing(labels::get,String.CASE_INSENSITIVE_ORDER));
        BaseAdapter adapter=new BaseAdapter(){
            @Override public int getCount(){return visible.size();}
            @Override public Object getItem(int i){return visible.get(i);}
            @Override public long getItemId(int i){return i;}
            @Override public View getView(int i,View unused,ViewGroup parent){
                String repo=visible.get(i);
                LinearLayout line=visual.row();line.setLayoutDirection(I18n.direction(MainActivity.this));
                line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(13),dp(10),dp(11),dp(10));line.setMinimumHeight(dp(65));
                LinearLayout names=column();line.addView(names,new LinearLayout.LayoutParams(0,-2,1));
                names.addView(visual.text(labels.get(repo),15,visual.ink,true));
                TextView id=visual.text(repo,12,visual.muted,false);id.setTextDirection(View.TEXT_DIRECTION_LTR);id.setGravity(I18n.direction(MainActivity.this)==View.LAYOUT_DIRECTION_RTL?Gravity.RIGHT:Gravity.LEFT);names.addView(id);
                ImageView arrow=new ImageView(MainActivity.this);arrow.setImageResource(R.drawable.rw_chevron);arrow.setColorFilter(visual.muted);
                arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                line.addView(arrow,new LinearLayout.LayoutParams(dp(20),dp(20)));return line;
            }
        };
        list.setAdapter(adapter);
        LinearLayout.LayoutParams listSlot=new LinearLayout.LayoutParams(-1,0,1);listSlot.topMargin=dp(8);form.addView(list,listSlot);
        Runnable filter=()->{
            visible.clear();
            String query=search.getText().toString();
            for(String repo:all)if(RepoSearch.matches(RepoSearch.filter(labels.get(repo)+" "+repo),query))visible.add(repo);
            summary.setText(visible.isEmpty()?all.isEmpty()?getString(R.string.l10n_main_repo_empty):getString(R.string.l10n_main_no_search_result):getString(R.string.l10n_main_repo_count, I18n.integer(this,visible.size())));
            list.setVisibility(visible.isEmpty()?View.GONE:View.VISIBLE);adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
            public void afterTextChanged(android.text.Editable e){}
        });
        list.setOnItemClickListener((parent,view,position,id)->{
            if(position<visible.size()){hideKeyboard(search);showRepoActions(visible.get(position));}
        });
        form.setFocusableInTouchMode(true);form.requestFocus();
        filter.run();shell.show(form,getString(R.string.l10n_main_repositories),getString(R.string.l10n_main_repositories_note),1);
    }
    private void showRepoActions(String repo){
        LinearLayout form=visual.canvas();
        LinearLayout card=visual.card(form);
        intro(card,engine.appLabel(repo),repo);
        visual.place(card,primary(getString(R.string.l10n_main_repo_edit),0,()->edit(repo,null,()->showPrimary(1))),12);
        visual.place(card,secondary(getString(R.string.l10n_main_github_releases),R.drawable.rw_external,()->openRelease(repo,"")),8);
        visual.place(card,secondary(getString(R.string.l10n_main_repo_remove),0,()->new AlertDialog.Builder(this)
            .setTitle(getString(R.string.l10n_main_repo_remove_prompt)).setMessage(getString(R.string.l10n_main_repo_remove_help))
            .setNegativeButton(getString(R.string.l10n_main_cancel),null).setPositiveButton(getString(R.string.l10n_main_delete),(d,w)->{
                engine.remove(repo);showPrimary(1);
            }).show()),8);
        screen(visual.scroll(form),getString(R.string.l10n_main_repo_details),getString(R.string.l10n_main_repo_details_note),()->showPrimary(1));
    }
    private String architectureLabel(){
        String mode=engine.architecture();
        return ApkAssets.AUTO.equals(mode)?getString(R.string.l10n_main_arch_auto):getString(R.string.l10n_main_arch_value, mode);
    }
    private void showArchitecture(){
        LinearLayout page=visual.canvas();
        LinearLayout card=visual.card(page);
        Set<String> supported=new HashSet<>(Arrays.asList(Engine.abis()));
        intro(card,getString(R.string.l10n_main_device_priority),supported.isEmpty()?getString(R.string.l10n_main_abi_unavailable):getString(R.string.l10n_main_arch_list, String.join(getString(R.string.l10n_main_separator),Engine.abis())));
        for(String mode:ApkAssets.supportedPreferences()){
            String name=ApkAssets.AUTO.equals(mode)?getString(R.string.l10n_main_auto_recommended):mode;
            if(!ApkAssets.AUTO.equals(mode)&&!supported.isEmpty()&&!supported.contains(mode))name+=getString(R.string.l10n_main_abi_outside);
            boolean current=mode.equals(engine.architecture());
            visual.place(card,secondary(name,current?R.drawable.rw_check:0,()->{engine.setArchitecture(mode);showPrimary(2);}),8);
        }
        screen(visual.scroll(page),getString(R.string.l10n_main_download_arch),getString(R.string.l10n_main_download_arch_note),()->showPrimary(2));
    }
    private void hideKeyboard(View reference){
        android.view.inputmethod.InputMethodManager m=getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(m!=null)m.hideSoftInputFromWindow(reference.getWindowToken(),0);
    }
    private void chooseBackup(boolean export){
        Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(export?"application/json":"*/*");
        if(export)i.putExtra(Intent.EXTRA_TITLE,"ReleaseWatch-list.json");
        try{startActivityForResult(i,export?SAVE_LIST:OPEN_LIST);}
        catch(ActivityNotFoundException e){toast(getString(R.string.l10n_main_file_picker_unavailable));}
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request!=SAVE_LIST&&request!=OPEN_LIST)||result!=RESULT_OK||data==null||backupBusy)return;
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme())){toast(getString(R.string.l10n_main_file_unavailable));return;}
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
            }catch(Exception e){error=request==SAVE_LIST?getString(R.string.l10n_main_file_save_failed):getString(R.string.l10n_main_file_invalid);}
            final List<WatchBackup.Entry> rows=imported;final String message=error;final boolean ok=success;
            runOnUiThread(()->{
                backupBusy=false;if(isFinishing()||isDestroyed())return;
                if(!ok){toast(message);return;}
                if(request==SAVE_LIST)toast(getString(R.string.l10n_main_json_saved));
                else previewImport(rows);
            });
        },"watch-list-file").start();
    }
    private void previewImport(List<WatchBackup.Entry> rows){
        int added=WatchBackup.additions(engine.repos(),rows).size();
        if(added==0){toast(rows.isEmpty()?getString(R.string.l10n_main_empty_backup):getString(R.string.l10n_main_duplicates_only));return;}
        new AlertDialog.Builder(this).setTitle(getString(R.string.l10n_main_watchlist_import))
            .setMessage(getString(R.string.l10n_main_import_summary, I18n.integer(this,added), I18n.integer(this,rows.size()-added)))
            .setNegativeButton(getString(R.string.l10n_main_cancel),null).setPositiveButton(getString(R.string.l10n_main_add),(dialog,w)->{
                if(backupBusy)return;backupBusy=true;
                new Thread(()->{
                    int outcome;
                    try{outcome=engine.importRows(rows);}
                    catch(RuntimeException e){outcome=-2;}
                    final int saved=outcome;
                    runOnUiThread(()->{
                        backupBusy=false;if(isFinishing()||isDestroyed())return;
                        if(saved<0){toast(saved==-1?getString(R.string.l10n_main_limit_import):getString(R.string.l10n_main_save_unconfirmed));return;}
                        toast(getString(R.string.l10n_main_imported_count, I18n.integer(this,saved)));render();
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
        if(downloadPage!=null)downloadPage.close();
        String tag=engine.tag(repo,pre), channel=pre?getString(R.string.l10n_main_prerelease):getString(R.string.l10n_main_stable);
        List<ApkAssets.Choice> choices=engine.candidates(repo,pre);
        ReleaseStatus status=engine.releaseStatus(repo,pre,choices.size());
        downloadPage=new DownloadPage(this,visual,repo,tag,channel,engine.appLabel(repo),engine.read(repo,"pkg"),
            architectureLabel(),choices,status,engine.assetListLoaded(repo,pre),()->openRelease(repo,tag));
        screen(downloadPage.view(),getString(R.string.l10n_main_download_channel_title, channel),getString(R.string.l10n_main_download_note),()->{
            DownloadPage page=downloadPage;
            if(page!=null&&page.inProgress()){
                new AlertDialog.Builder(this).setTitle(getString(R.string.l10n_main_cancel_download))
                    .setMessage(getString(R.string.l10n_main_cancel_download_info))
                    .setNegativeButton(getString(R.string.l10n_main_continue_download),null).setPositiveButton(getString(R.string.l10n_main_stop),(d,w)->closeDownload()).show();
            }else closeDownload();
        });
    }
    private void closeDownload(){
        if(downloadPage!=null){downloadPage.close();downloadPage=null;}
        showPrimary(0);
    }
    private void openRelease(String repo,String tag){
        open(Uri.parse("https://github.com/"+repo+(tag.isEmpty()?"/releases":"/releases/tag/"+Uri.encode(tag))));
    }
    private void open(Uri uri){
        try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}
        catch(ActivityNotFoundException e){Toast.makeText(this,getString(R.string.l10n_main_browser_unavailable),Toast.LENGTH_SHORT).show();}
    }
    private EditText field(String hint){
        EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextDirection(View.TEXT_DIRECTION_LTR);visual.field(e);return e;
    }
    private void edit(String repo,String prefill,Runnable onSaved){
        EditText url=field("https://github.com/owner/repo");
        EditText ver=field(getString(R.string.l10n_main_version_example));
        String[] pkg={repo==null?"":engine.read(repo,"pkg")};
        if(repo!=null){url.setText("https://github.com/"+repo);ver.setText(engine.read(repo,"version"));}
        else if(prefill!=null)url.setText(prefill);
        LinearLayout form=visual.canvas();
        LinearLayout identity=visual.card(form);
        intro(identity,getString(R.string.l10n_main_repo_github),getString(R.string.l10n_main_repo_github_help));
        visual.place(identity,url,10);
        LinearLayout app=visual.card(form);
        intro(app,getString(R.string.l10n_main_installed),getString(R.string.l10n_main_installed_help));
        TextView selected=visual.text(pkg[0].isEmpty()?getString(R.string.l10n_main_no_linked_app):pkg[0],13,visual.muted,false);
        visual.place(app,selected,8);
        final String[] appName={""};
        Button suggest=secondary(getString(R.string.l10n_main_suggest_repo),R.drawable.rw_external,()->{});
        suggest.setEnabled(!pkg[0].isEmpty());
        suggest.setAlpha(suggest.isEnabled()?1f:.5f);
        suggest.setOnClickListener(v->suggestRepo(pkg[0],appName[0],pkg,url,suggest));
        View page=visual.scroll(form);
        Runnable back=repo==null?()->showPrimary(1):()->showRepoActions(repo);
        Runnable showEditor=()->screen(page,repo==null?getString(R.string.l10n_main_repo_add):getString(R.string.l10n_main_repo_edit),getString(R.string.l10n_main_tracking),back);
        visual.place(app,secondary(getString(R.string.l10n_main_select_installed),R.drawable.rw_package,()->{
            hideKeyboard(url);
            View choices=new AppPicker(this).view((name,display)->{
                pkg[0]=name;appName[0]=display;selected.setText(display+"  ·  "+name);ver.setEnabled(false);ver.setAlpha(.5f);
                suggest.setEnabled(true);suggest.setAlpha(1f);showEditor.run();
            });
            screen(choices,getString(R.string.l10n_main_device_apps),getString(R.string.l10n_main_device_apps_help),showEditor);
        }),9);
        if(repo==null)visual.place(app,suggest,7);
        visual.place(app,secondary(getString(R.string.l10n_main_use_manual),0,()->{
            pkg[0]="";appName[0]="";suggest.setEnabled(false);suggest.setAlpha(.5f);
            selected.setText(getString(R.string.l10n_main_no_linked_app));ver.setEnabled(true);ver.setAlpha(1f);
        }),7);
        visual.place(app,visual.text(getString(R.string.l10n_main_manual_version),13,visual.muted,false),10);
        visual.place(app,ver,6);ver.setEnabled(pkg[0].isEmpty());ver.setAlpha(pkg[0].isEmpty()?1f:.5f);
        visual.place(form,primary(getString(R.string.l10n_main_save_repo),R.drawable.rw_check,()->{
            String r=Rules.repo(url.getText().toString());
            if(r==null){url.setError(getString(R.string.l10n_main_repo_url_invalid));return;}
            String version=ver.getText().toString().trim();
            if(version.length()>128||version.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT)){
                ver.setError(getString(R.string.l10n_main_version_invalid));return;
            }
            WatchList.Edit result=engine.saveRepo(repo,r,pkg[0],version);
            switch(result){
                case DUPLICATE:url.setError(getString(R.string.l10n_main_repo_exists));return;
                case FULL:toast(getString(R.string.l10n_main_repo_full));return;
                case MISSING:toast(getString(R.string.l10n_main_repo_missing));showPrimary(1);return;
                default:
                    hideKeyboard(url);showPrimary(1);toast(getString(R.string.l10n_main_repo_saved));
                    if(result==WatchList.Edit.ADDED||result==WatchList.Edit.MOVED)check();
            }
        }),12);
        form.setFocusableInTouchMode(true);form.requestFocus();showEditor.run();
    }
    private void suggestRepo(String pkg,String label,String[] selected,EditText url,Button trigger){
        if(pkg.isEmpty()||!trigger.isEnabled())return;
        trigger.setEnabled(false);trigger.setText(getString(R.string.l10n_main_repo_searching));
        new Thread(()->{
            try{
                List<RepoSearch.Result> results=RepoSearch.search(pkg,label);
                runOnUiThread(()->{
                    if(isDestroyed()||!url.isAttachedToWindow())return;
                    resetSuggestion(trigger,selected);
                    if(!pkg.equals(selected[0]))return;
                    if(results.isEmpty()){Toast.makeText(this,getString(R.string.l10n_main_no_suggestions),Toast.LENGTH_LONG).show();return;}
                    String[] names=new String[results.size()];
                    for(int i=0;i<names.length;i++)names[i]=results.get(i).display(getString(R.string.l10n_main_repo_fork),getString(R.string.l10n_main_repo_archived));
                    new AlertDialog.Builder(this).setTitle(getString(R.string.l10n_main_uncertain_suggestions))
                        .setItems(names,(d,w)->{
                            String repo=results.get(w).repo, link="https://github.com/"+repo;
                            new AlertDialog.Builder(this).setTitle(repo)
                                .setMessage(getString(R.string.l10n_main_uncertain_suggestion_help))
                                .setNegativeButton(getString(R.string.l10n_main_cancel),null).setNeutralButton(getString(R.string.l10n_main_view_repo),(dd,ww)->open(Uri.parse(link)))
                                .setPositiveButton(getString(R.string.l10n_main_select_repo),(dd,ww)->url.setText(link)).show();
                        }).setNegativeButton(getString(R.string.l10n_main_cancel),null).show();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                   if(isDestroyed()||!url.isAttachedToWindow())return;
                   resetSuggestion(trigger,selected);
                   if(!pkg.equals(selected[0]))return;
                   Toast.makeText(this,getString(R.string.l10n_main_suggest_fail),Toast.LENGTH_LONG).show();
                });
            }
        },"repo-suggestion").start();
    }
    private void resetSuggestion(Button b,String[] selected){b.setEnabled(!selected[0].isEmpty());b.setText(getString(R.string.l10n_main_suggest_repo));}
}
