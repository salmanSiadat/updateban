package ir.robino.releasewatch;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Engine {
    static final String CHANNEL="releases";
    static final Object LOCK=new Object(), RUN=new Object();
    final Context ctx;
    final SharedPreferences p;
    Engine(Context c){ctx=c.getApplicationContext();p=ctx.getSharedPreferences("watch",0);}
    Set<String> repos(){return new TreeSet<>(p.getStringSet("repos",Collections.emptySet()));}
    String read(String r,String k){return p.getString(r+":"+k,"");}
    static final String PRE_CHECK="includePrerelease", ARCH="downloadArchitecture", ONLY_UPDATES="onlyUpdates";
    boolean onlyUpdates(){return p.getBoolean(ONLY_UPDATES,false);}
    void setOnlyUpdates(boolean enabled){p.edit().putBoolean(ONLY_UPDATES,enabled).apply();}
    boolean includesPre(){return p.getBoolean(PRE_CHECK,false);}
    void setIncludesPre(boolean on){p.edit().putBoolean(PRE_CHECK,on).apply();}
    String architecture(){return ApkAssets.preference(p.getString(ARCH,ApkAssets.AUTO));}
    void setArchitecture(String abi){p.edit().putString(ARCH,ApkAssets.preference(abi)).apply();}
    List<ApkAssets.Choice> candidates(String r,boolean pre){
        return ApkAssets.preferred(read(r,pre?"preAssetData":"assetData"),r,
            read(r,pre?"preTag":"tag"),architecture(),abis());
    }
    ReleaseStatus releaseStatus(String r,boolean pre,int count){
        return ReleaseStatus.resolve(tag(r,pre),local(r),pre&&"1".equals(read(r,"preChecked")),
            "1".equals(read(r,pre?"preApk":"apk")),count,error(r,pre));
    }
    String tag(String r,boolean pre){return read(r,pre?"preTag":"tag");}
    String error(String r,boolean pre){
        String stored=read(r,pre?"preError":"error");
        if(stored.isEmpty())return "";
        Context localized=I18n.context(ctx);
        switch(stored){
            case "files":return localized.getString(R.string.l10n_secondary_engine_files);
            case "connect":return localized.getString(R.string.l10n_secondary_engine_connect);
            case "empty_assets":return localized.getString(R.string.l10n_secondary_engine_empty_assets);
            case "limited":return localized.getString(R.string.l10n_secondary_engine_limit);
            case "repo_missing":return localized.getString(R.string.l10n_secondary_engine_repo_missing);
            case "release_missing":return localized.getString(R.string.l10n_secondary_engine_release_missing);
            default:
                if(stored.startsWith("http:")){
                    try{
                        int code=Integer.parseInt(stored.substring(5));
                        if(code>=100&&code<=599)return localized.getString(R.string.l10n_secondary_engine_http,code);
                    }catch(NumberFormatException ignored){}
                }
                // 0.9 and earlier persisted display text. Keep the error state, not its old language.
                return localized.getString(R.string.l10n_secondary_engine_legacy);
        }
    }
    static String[] abis(){
        return Build.SUPPORTED_ABIS==null?new String[0]:Build.SUPPORTED_ABIS.clone();
    }
    boolean notificationsEnabled(){
        try{
            NotificationManager m=ctx.getSystemService(NotificationManager.class);
            return m!=null&&m.areNotificationsEnabled();
        }catch(RuntimeException ignored){return true;}
    }
    boolean assetListLoaded(String r,boolean pre){
        return p.contains(r+(pre?":preAssetData":":assetData"));
    }
    void hydrateStableAssets(){
        synchronized(RUN){
            if(System.currentTimeMillis()<p.getLong("blockedUntil",0))return;
            for(String r:repos()){
                if(Thread.currentThread().isInterrupted()||System.currentTimeMillis()<p.getLong("blockedUntil",0))return;
                if(read(r,"tag").isEmpty()||"2".equals(read(r,"assetSchema")))continue;
                if(assetListLoaded(r,false)&&!read(r,"assetData").equals("[]"))continue;
                long now=System.currentTimeMillis();
                if(now-p.getLong(r+":filesAttempt",0)<3600000)continue;
                p.edit().putLong(r+":filesAttempt",now).apply();
                try{fetch(r,false);}
                catch(Exception e){putError(r,false,"files");}
            }
        }
    }
    String appLabel(String repo){
        String pkg=read(repo,"pkg");
        if(!pkg.isEmpty())try{
            PackageManager pm=ctx.getPackageManager();
            CharSequence value=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0));
            if(value!=null&&value.length()!=0)return value.toString();
        }catch(PackageManager.NameNotFoundException | RuntimeException ignored){}
        return repo.substring(repo.indexOf('/')+1);
    }
    android.graphics.drawable.Drawable appIcon(String repo){
        String pkg=read(repo,"pkg");
        PackageManager pm=ctx.getPackageManager();
        if(!pkg.isEmpty())try{return pm.getApplicationIcon(pkg);}
        catch(PackageManager.NameNotFoundException | RuntimeException ignored){}
        return ctx.getDrawable(android.R.drawable.ic_menu_save);
    }
    List<WatchList.Row> dashboardRows(boolean pre){
        List<WatchList.Row> rows=new ArrayList<>();
        for(String repo:repos()){
            ReleaseStatus stable=releaseStatus(repo,false,candidates(repo,false).size());
            ReleaseStatus beta=pre?releaseStatus(repo,true,candidates(repo,true).size()):null;
            rows.add(new WatchList.Row(repo,appLabel(repo),stable,beta,pre));
        }
        return rows;
    }
    WatchList.Edit saveRepo(String old,String r,String pkg,String version){
        synchronized(LOCK){
            Set<String> s=repos();
            WatchList.Edit op=WatchList.plan(s,old,r,WatchBackup.MAX_ENTRIES);
            if(op!=WatchList.Edit.ADDED&&op!=WatchList.Edit.UPDATED&&op!=WatchList.Edit.MOVED)return op;
            SharedPreferences.Editor e=p.edit();
            if(op==WatchList.Edit.MOVED){
                s.remove(old);
                clearRepo(e,old);
            }
            s.add(r);
            e.putStringSet("repos",s).putString(r+":pkg",pkg).putString(r+":version",version);
            if(op!=WatchList.Edit.UPDATED||!pkg.equals(read(r,"pkg"))||!version.equals(read(r,"version")))
                e.remove(r+":notified");
            e.apply();
            if(op==WatchList.Edit.MOVED)cancelNotification(old);
            return op;
        }
    }
    List<WatchBackup.Entry> backupRows(){
        synchronized(LOCK){
            List<WatchBackup.Entry> rows=new ArrayList<>();
            for(String repo:repos())rows.add(new WatchBackup.Entry(repo,read(repo,"pkg"),read(repo,"version")));
            return rows;
        }
    }
    int importRows(List<WatchBackup.Entry> incoming){
        synchronized(LOCK){
            Set<String> saved=repos();
            List<WatchBackup.Entry> fresh=WatchBackup.additions(saved,incoming);
            if(fresh.isEmpty())return 0;
            if(saved.size()+fresh.size()>WatchBackup.MAX_ENTRIES)return -1;
            SharedPreferences.Editor edit=p.edit();
            for(WatchBackup.Entry row:fresh){
                saved.add(row.repo);
                edit.putString(row.repo+":pkg",row.pkg).putString(row.repo+":version",row.version);
            }
            return edit.putStringSet("repos",saved).commit()?fresh.size():-2;
        }
    }
    private void clearRepo(SharedPreferences.Editor editor,String r){
        for(String key:Arrays.asList("pkg","version","tag","filesAttempt","assetSchema","etag","error","apk",
            "assetData","assetEtag","dashboardEtag","filesEtagV2","notified","preTag","preEtag","preAssetEtag",
            "preDashboardEtag","preAssetData","preError","preApk","preChecked"))editor.remove(r+":"+key);
    }
    private void cancelNotification(String r){
        NotificationManager m=ctx.getSystemService(NotificationManager.class);
        if(m!=null)m.cancel(r,1);
    }
    void remove(String r){
        synchronized(LOCK){
            Set<String> s=repos();
            if(!s.remove(r))return;
            SharedPreferences.Editor e=p.edit().putStringSet("repos",s);
            clearRepo(e,r);
            e.apply();
            cancelNotification(r);
        }
    }
    String local(String r){
        String pkg=read(r,"pkg");
        if(pkg.isEmpty()) return read(r,"version");
        try {
            String version=ctx.getPackageManager().getPackageInfo(pkg,0).versionName;
            return version==null?"":version;
        }catch(PackageManager.NameNotFoundException | RuntimeException ex){return "";}
    }

    void check(){check(includesPre());}
    void check(boolean includePre){
        synchronized(RUN){
            if(blocked())return;
            final String resume=includePre?"resumeBothRepo":"resumeRepo";
            List<String> ordered=new ArrayList<>(repos());
            int start=ordered.indexOf(p.getString(resume,""));
            if(start>0)Collections.rotate(ordered,-start);
            for(String r:ordered){
                if(blocked())return;
                p.edit().putString(resume,r).apply();
                scanChannel(r,false);
                if(blocked())return;
                // Preview uses the same scan but never sends a notification.
                if(includePre&&includesPre())scanChannel(r,true);
                if(blocked())return;
            }
            p.edit().remove(resume).apply();
        }
    }
    private boolean blocked(){
        return Thread.currentThread().isInterrupted()||System.currentTimeMillis()<p.getLong("blockedUntil",0);
    }
    private void scanChannel(String repo,boolean pre){
        try{fetch(repo,pre);}
        catch(Exception ex){putError(repo,pre,"connect");}
        if(!pre&&!blocked())try{maybeNotify(repo);}
        catch(RuntimeException e){android.util.Log.w("UpdateWatch","Notification unavailable",e);}
    }

    private void putError(String r,boolean pre,String msg){
        synchronized(LOCK){if(repos().contains(r))p.edit().putString(r+(pre?":preError":":error"),msg).apply();}
    }
    private void fetch(String r,boolean pre)throws Exception{
        URL url=URI.create("https://api.github.com/repos/"+r+(pre?"/releases?per_page=30":"/releases/latest")).toURL();
        HttpURLConnection c=null;
        try{
            int code=0;
            for(int i=0;i<4;i++){
                c=(HttpURLConnection)url.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(5000);c.setReadTimeout(7000);
                c.setRequestProperty("Accept","application/vnd.github+json");
                c.setRequestProperty("User-Agent","Robino-ReleaseWatch");
                String etag=read(r,pre?"preDashboardEtag":"filesEtagV2");
                if(!etag.isEmpty()&&assetListLoaded(r,pre)) c.setRequestProperty("If-None-Match",etag);
                code=c.getResponseCode();
                if(code!=301&&code!=302&&code!=307&&code!=308)break;
                String location=c.getHeaderField("Location");
                if(location==null)throw new IOException();
                URL next=url.toURI().resolve(location).toURL();
                if(!next.getProtocol().equals("https")||!next.getHost().equalsIgnoreCase("api.github.com")
                    ||next.getPort()!=-1||next.getUserInfo()!=null)throw new IOException();
                c.disconnect();url=next;
            }
            if(code==304){putError(r,pre,assetListLoaded(r,pre)?"":"empty_assets");return;}
            if(code==429||(code==403&&("0".equals(c.getHeaderField("X-RateLimit-Remaining"))
                ||c.getHeaderField("Retry-After")!=null))){
                long now=System.currentTimeMillis(), until=now+3600000;
                try{
                    String retry=c.getHeaderField("Retry-After");
                    long delay=retry!=null?Math.multiplyExact(Long.parseLong(retry),1000):
                       Math.subtractExact(Math.multiplyExact(Long.parseLong(c.getHeaderField("X-RateLimit-Reset")),1000),now);
                    until=now+Math.max(60000,Math.min(delay,86400000));
                }catch(RuntimeException ignored){}
                p.edit().putLong("blockedUntil",until).apply();
                putError(r,pre,"limited");return;
            }
            if(code!=200){
                putError(r,pre,code==404?(pre?"repo_missing":"release_missing"):"http:"+code);
                return;
            }
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||body.size()+n>(pre?4194304:1048576))throw new IOException();
                    body.write(buf,0,n);
                }
            }
            String data=new String(body.toByteArray(),StandardCharsets.UTF_8);
            GitHubRelease release=pre?GitHubRelease.prerelease(data):GitHubRelease.stable(data);
            synchronized(LOCK){
                if(repos().contains(r)){
                    SharedPreferences.Editor e=p.edit()
                        .putString(r+(pre?":preTag":":tag"),release==null?"":release.tag)
                        .putString(r+(pre?":preDashboardEtag":":filesEtagV2"),c.getHeaderField("ETag"))
                        .putString(r+(pre?":preApk":":apk"),release!=null&&release.apk?"1":"0")
                        .remove(r+(pre?":preError":":error"));
                    if(pre)e.putString(r+":preChecked","1").putString(r+":preAssetData",release==null?"":release.assetData);
                    else e.putString(r+":assetData",release.assetData).putString(r+":assetSchema","2");
                    e.apply();
                }
            }
        }finally{if(c!=null)c.disconnect();}
    }
    static void channel(Context c){
        c.getSystemService(NotificationManager.class).createNotificationChannel(
          new NotificationChannel(CHANNEL,I18n.context(c).getString(R.string.l10n_secondary_notification_channel),NotificationManager.IMPORTANCE_DEFAULT));
    }
    private void maybeNotify(String r){
        synchronized(LOCK){
            if(!repos().contains(r)||Thread.currentThread().isInterrupted()||!read(r,"error").isEmpty())return;
            String tag=read(r,"tag");
            Integer cmp=Rules.releaseCompare(tag,local(r));
            NotificationManager m=ctx.getSystemService(NotificationManager.class);
            if(cmp==null||cmp<=0||!read(r,"apk").equals("1")){m.cancel(r,1);return;}
            if(tag.equals(read(r,"notified"))||!m.areNotificationsEnabled())return;
            if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                 !=PackageManager.PERMISSION_GRANTED)return;
            channel(ctx);
            if(m.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)return;
            Intent open=new Intent(ctx,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi=PendingIntent.getActivity(ctx,0,open,PendingIntent.FLAG_IMMUTABLE);
            boolean matched=!candidates(r,false).isEmpty();
            m.notify(r,1,new Notification.Builder(ctx,CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_more).setContentTitle(I18n.context(ctx).getString(matched?R.string.l10n_secondary_notification_update:R.string.l10n_secondary_notification_new,r))
                .setContentText(tag).setContentIntent(pi).setAutoCancel(true).build());
            p.edit().putString(r+":notified",tag).apply();
        }
    }
}

