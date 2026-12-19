package ir.robino.releasewatch;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.text.NumberFormat;

final class DownloadPage {
    private final Activity activity;
    private final VisualStyle ui;
    private final String repo,tag,expectedPackage;
    private final ScrollView root;
    private final LinearLayout live;
    private final List<Button> triggers=new ArrayList<>();
    private ApkTransfer.Job job;
    private ApkTransfer.Ready ready;
    private boolean closed,handedOff;
    private TextView progressLabel;
    private ProgressBar meter;

    DownloadPage(Activity activity,VisualStyle ui,String repo,String tag,String channel,String label,
                 String expectedPackage,String architecture,List<ApkAssets.Choice> choices,
                 ReleaseStatus status,boolean assetsLoaded,Runnable releaseLink){
        this.activity=activity;this.ui=ui;this.repo=repo;this.tag=tag;this.expectedPackage=expectedPackage;
        LinearLayout page=ui.canvas();
        LinearLayout header=ui.card(page);
        heading(header,label,19);
        ui.place(header,ui.text(activity.getString(R.string.l10n_secondary_download_summary,channel,architecture),13,ui.muted,false),4);
        TextView version=leftToRight(tag.isEmpty()?"—":tag,19,ui.ink,true);
        ui.place(header,version,6);
        if(status.kind==ReleaseStatus.Kind.ERROR)note(header,activity.getString(R.string.l10n_secondary_download_latest_check));
        if(status.kind==ReleaseStatus.Kind.OLDER)note(header,activity.getString(R.string.l10n_secondary_download_older));
        if(status.kind==ReleaseStatus.Kind.UNKNOWN)note(header,activity.getString(R.string.l10n_secondary_download_unknown_version));

        live=ui.column();ui.place(page,live,8);live.setVisibility(View.GONE);
        if(choices.isEmpty()){
            LinearLayout empty=ui.card(page);
            heading(empty,activity.getString(R.string.l10n_secondary_download_no_compatible),16);
            note(empty,!assetsLoaded?activity.getString(R.string.l10n_secondary_download_reload):
                status.kind==ReleaseStatus.Kind.NO_APK?activity.getString(R.string.l10n_secondary_download_no_apk):
                activity.getString(R.string.l10n_secondary_download_abi_missing));
        }else{
            for(ApkAssets.Choice choice:choices){
                LinearLayout file=ui.card(page);
                heading(file,activity.getString(R.string.l10n_secondary_download_file),16);
                ui.place(file,leftToRight(choice.name,14,ui.ink,true),6);
                String size=choice.bytes<=0?"":activity.getString(R.string.l10n_secondary_download_size,choice.bytes/1000000.0);
                ui.place(file,leftToRight(size.isEmpty()?choice.abi:activity.getString(R.string.l10n_secondary_download_summary,choice.abi,size),13,ui.muted,false),3);
                Button download=ui.button(activity.getString(R.string.l10n_secondary_download_in_app),ui.accent,ui.onAccent,R.drawable.rw_download,()->start(choice));
                download.setContentDescription(activity.getString(R.string.l10n_secondary_download_file_a11y,choice.name));
                ui.place(file,download,10);triggers.add(download);
            }
            LinearLayout guide=ui.card(page);
            heading(guide,activity.getString(R.string.l10n_secondary_download_control_title),16);
            note(guide,activity.getString(R.string.l10n_secondary_download_control_body));
        }
        ui.place(page,ui.button(activity.getString(R.string.l10n_secondary_download_release_page),ui.subtle,ui.ink,R.drawable.rw_external,releaseLink),10);
        root=ui.scroll(page);
    }
    View view(){return root;}
    boolean inProgress(){return job!=null;}
    void close(){
        closed=true;
        if(job!=null){job.cancel();job=null;}
        if(ready!=null&&!handedOff)ApkTransfer.discard(ready);
        ready=null;
    }
    private void heading(LinearLayout card,String caption,int size){
        TextView h=ui.text(caption,size,ui.ink,true);ui.heading(h);card.addView(h);
    }
    private void note(LinearLayout card,String value){
        ui.place(card,ui.text(value,13,ui.muted,false),6);
    }
    private TextView leftToRight(String text,int size,int color,boolean bold){
        TextView label=ui.text(text,size,color,bold);
        label.setTextDirection(View.TEXT_DIRECTION_LTR); label.setGravity(android.view.Gravity.START);return label;
    }
    private LinearLayout replaceStatus(){
        live.removeAllViews();live.setVisibility(View.VISIBLE);return ui.card(live);
    }
    private void enableDownloads(boolean enabled){
        for(Button b:triggers){b.setEnabled(enabled);b.setAlpha(enabled?1f:.55f);}
    }
    private void start(ApkAssets.Choice choice){
        if(job!=null||closed)return;
        if(ready!=null&&!handedOff)ApkTransfer.discard(ready);
        ready=null;handedOff=false;enableDownloads(false);
        LinearLayout card=replaceStatus();
        heading(card,activity.getString(R.string.l10n_secondary_download_receiving),17);
        progressLabel=ui.text(activity.getString(R.string.l10n_secondary_download_connecting),13,ui.muted,false);
        progressLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.place(card,progressLabel,7);
        meter=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
        meter.setProgressTintList(ColorStateList.valueOf(ui.accent));meter.setIndeterminateTintList(ColorStateList.valueOf(ui.accent));
        meter.setIndeterminate(true);
        ui.place(card,meter,6);
        ui.place(card,ui.button(activity.getString(R.string.l10n_secondary_download_cancel),ui.subtle,ui.ink,0,()->{if(job!=null)job.cancel();}),9);
        root.post(()->root.smoothScrollTo(0,0));
        try{
            job=ApkTransfer.start(activity,repo,tag,choice,expectedPackage,new ApkTransfer.Listener(){
                public void onProgress(long received,long total){
                    if(closed)return;
                    String bytes=activity.getString(R.string.l10n_secondary_download_size,received/1000000.0);
                    if(total<=0){meter.setIndeterminate(true);progressLabel.setText(activity.getString(R.string.l10n_secondary_download_received,bytes));return;}
                    int percent=(int)Math.min(100,(received*100.0)/total);
                    meter.setIndeterminate(false);meter.setProgress(percent);
                    NumberFormat format=NumberFormat.getPercentInstance(
                        activity.getResources().getConfiguration().getLocales().get(0));
                    progressLabel.setText(activity.getString(R.string.l10n_secondary_download_summary,format.format(percent/100.0),bytes));
                }
                public void onReady(ApkTransfer.Ready result){
                    job=null;
                    if(closed){ApkTransfer.discard(result);return;}
                    ready=result;enableDownloads(true);ready(result);
                }
                public void onError(String message){
                    job=null;if(!closed)result(activity.getString(R.string.l10n_secondary_download_failed_title),message);
                }
                public void onCancelled(){
                    job=null;if(!closed)result(activity.getString(R.string.l10n_secondary_download_cancelled_title),activity.getString(R.string.l10n_secondary_download_retry));
                }
            });
        }catch(RuntimeException e){
            job=null;result(activity.getString(R.string.l10n_secondary_download_start_failed),activity.getString(R.string.l10n_secondary_download_recheck));
        }
    }
    private void result(String title,String message){
        enableDownloads(true);
        LinearLayout card=replaceStatus();heading(card,title,17);note(card,message);
    }
    private void ready(ApkTransfer.Ready apk){
        LinearLayout card=replaceStatus();
        heading(card,activity.getString(R.string.l10n_secondary_download_ready_title),17);
        ui.place(card,leftToRight(apk.packageName,13,ui.muted,false),4);
        if(apk.versionName!=null&&!apk.versionName.isEmpty()){
            ui.place(card,leftToRight(apk.versionName,14,ui.ink,true),3);
        }
        note(card,apk.verifiedAgainstInstalled?
            activity.getString(R.string.l10n_secondary_download_matched):
            activity.getString(R.string.l10n_secondary_download_not_matched));
        ui.place(card,ui.button(activity.getString(R.string.l10n_secondary_download_open_installer),ui.accent,ui.onAccent,R.drawable.rw_lock,()->{
            try{
                if(ApkTransfer.launchInstaller(activity,apk))handedOff=true;
                else Toast.makeText(activity,activity.getString(R.string.l10n_secondary_download_install_return),Toast.LENGTH_LONG).show();
            }catch(RuntimeException e){
                Toast.makeText(activity,activity.getString(R.string.l10n_secondary_download_no_installer),Toast.LENGTH_LONG).show();
            }
        }),10);
    }
}
