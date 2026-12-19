package ir.robino.releasewatch;

import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Dashboard {
    interface Actions {
        void settings();
        void setPre(boolean on);
        void scan();
        void setOnlyUpdates(boolean enabled);
        void release(String repo, String tag);
        void files(String repo, boolean pre);
        void notifications();
    }
    private final MainActivity a;
    private final Engine engine;
    private final Actions actions;
    private final VisualStyle ui;
    private final boolean dark;
    private final int bg,surface,subtle,outline,ink,muted,accent,onAccent;
    final LinearLayout root;
    private final LinearLayout items;
    private final ScrollView scroller;
    private final TextView subtitle, progress, metric, metricLabel, betaNote;
    private final Button scan,allApps,onlyUpdates;
    private Boolean priorFilter;
    private final Switch preSwitch;
    private boolean updatingSwitch;

    Dashboard(MainActivity a, Engine e, Actions actions){
        this.a=a;this.engine=e;this.actions=actions;ui=new VisualStyle(a);
        dark=ui.dark; bg=ui.bg; surface=ui.surface; subtle=ui.subtle; outline=ui.outline;
        ink=ui.ink; muted=ui.muted; accent=ui.accent; onAccent=ui.onAccent;
        root=col();root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);root.setBackgroundColor(bg);
        scroller=new ScrollView(a);scroller.setFillViewport(true);scroller.setClipToPadding(false);
        scroller.setVerticalScrollBarEnabled(false);
        LinearLayout body=col();body.setPadding(dp(16),dp(10),dp(16),dp(24));
        LinearLayout toolbar=row();toolbar.setGravity(Gravity.CENTER_VERTICAL);place(body,toolbar,0);
        ImageView mark=new ImageView(a);
        mark.setImageResource(R.drawable.rw_launcher_flat);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams markSize=new LinearLayout.LayoutParams(dp(42),dp(42));
        markSize.setMarginEnd(dp(10));toolbar.addView(mark,markSize);
        LinearLayout heading=col();
        toolbar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView title=text("آپدیت‌بان",24,ink,true);
        markHeading(title);heading.addView(title);
        heading.addView(text("مرکز به‌روزرسانی گیت‌هاب",12,muted,false));
        Button settings=ui.button("تنظیمات",surface,ink,R.drawable.rw_settings,()->actions.settings());
        ui.style(settings,surface,ink,14,outline);toolbar.addView(settings);

        LinearLayout hero=col();
        hero.setPadding(dp(16),dp(13),dp(16),dp(14));
        hero.setBackground(ui.gradient(0xff184b40,0xff122932,24));
        LinearLayout summary=row();summary.setGravity(Gravity.CENTER_VERTICAL);hero.addView(summary);
        LinearLayout summaryCopy=col();
        summary.addView(summaryCopy,new LinearLayout.LayoutParams(0,-2,1));
        metricLabel=text("آپدیت‌های موجود",18,0xfff0fcf8,true);
        summaryCopy.addView(metricLabel);
        subtitle=text("",13,0xffc7e9dd,false);summaryCopy.addView(subtitle);
        metric=text("۰",34,0xffbff4d9,true);metric.setGravity(Gravity.CENTER);
        metric.setMinWidth(dp(64));metric.setPadding(dp(10),dp(4),dp(10),dp(4));
        metric.setBackground(ui.round(0xff26554e,16,0xff4b7168));
        summary.addView(metric);
        scan=ui.button("",0xffb5f0d0,0xff102f25,R.drawable.rw_refresh,()->actions.scan());
        place(hero,scan,10);
        progress=text("",12,0xffc7e9dd,false);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        place(hero,progress,7);
        place(body,hero,13);

        LinearLayout filters=row();
        filters.setPadding(dp(4),dp(4),dp(4),dp(4));filters.setBackground(ui.round(subtle,19,0));
        allApps=button("همهٔ برنامه‌ها",false,()->actions.setOnlyUpdates(false));
        onlyUpdates=button("فقط آپدیت‌دارها",false,()->actions.setOnlyUpdates(true));
        weighted(filters,allApps);weighted(filters,onlyUpdates);place(body,filters,13);

        LinearLayout preferences=row();preferences.setGravity(Gravity.CENTER_VERTICAL);
        preferences.setPadding(dp(12),dp(3),dp(12),dp(3));
        preferences.setBackground(ui.round(surface,16,outline));
        LinearLayout prefCopy=col();preferences.addView(prefCopy,new LinearLayout.LayoutParams(0,-2,1));
        prefCopy.addView(text("پیش‌انتشارها",14,ink,true));
        betaNote=text("",12,muted,false);prefCopy.addView(betaNote);
        preSwitch=new Switch(a);
        preSwitch.setShowText(false);preSwitch.setMinWidth(dp(48));preSwitch.setMinHeight(dp(48));
        preSwitch.setContentDescription("بررسی پیش‌انتشارها");
        preSwitch.setOnCheckedChangeListener((v,on)->{if(!updatingSwitch)actions.setPre(on);});
        preferences.addView(preSwitch);
        prefCopy.setOnClickListener(v->{if(preSwitch.isEnabled())preSwitch.toggle();});
        place(body,preferences,8);

        items=col();place(body,items,3);
        scroller.addView(body);root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
    }

    private int dp(int d){return ui.dp(d);}
    private LinearLayout col(){LinearLayout v=new LinearLayout(a);v.setOrientation(1);return v;}
    private LinearLayout row(){return new LinearLayout(a);}
    private void place(LinearLayout parent,View view,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(view,p);
    }
    private void markHeading(View v){if(android.os.Build.VERSION.SDK_INT>=28)v.setAccessibilityHeading(true);}
    private TextView text(String value,int sp,int color,boolean bold){return ui.text(value,sp,color,bold);}
    private Button button(String text,boolean prominent,Runnable fn){
        return ui.button(text,prominent?accent:subtle,prominent?onAccent:ink,0,fn);
    }
    private void weighted(LinearLayout row,View v){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginStart(dp(2));p.setMarginEnd(dp(2));row.addView(v,p);
    }
    private static String number(int n){
        StringBuilder out=new StringBuilder();for(char c:Integer.toString(n).toCharArray())out.append((char)('۰'+c-'0'));
        return out.toString();
    }

    void render(boolean busy,boolean busyPre,boolean scheduled){
        boolean pre=engine.includesPre(), only=engine.onlyUpdates();
        List<WatchList.Row> rows=engine.dashboardRows(pre);
        int updateCount=0;
        for(WatchList.Row row:rows)if(row.newer)updateCount++;
        int old=priorFilter!=null&&priorFilter!=only?0:scroller.getScrollY();
        priorFilter=only;
        updatingSwitch=true;
        preSwitch.setChecked(pre);
        updatingSwitch=false;
        preSwitch.setEnabled(!busy);
        metric.setText(number(updateCount));
        metric.setContentDescription(number(updateCount)+" آپدیت موجود");
        subtitle.setText(rows.isEmpty()?"برای شروع، یک ریپو اضافه کن":number(rows.size())+" برنامه تحت پیگیری");
        betaNote.setText(pre?"پایدار و آزمایشی بررسی می‌شوند":"فقط نسخه‌های پایدار بررسی می‌شوند");
        boolean blocked=System.currentTimeMillis()<engine.p.getLong("blockedUntil",0);
        scan.setEnabled(!rows.isEmpty()&&!busy&&!blocked);
        scan.setAlpha(scan.isEnabled()?1f:.62f);
        scan.setText(pre?"بررسی پایدار و پیش‌انتشار":"بررسی نسخه‌های پایدار");
        String summary=busy?(busyPre?"در حال بررسی پایدار و پیش‌انتشار…":"در حال بررسی نسخه‌های پایدار…")
            :blocked?"گیت‌هاب موقتاً تعداد درخواست‌ها را محدود کرده."
            :scheduled?(pre?"بررسی دوره‌ای هر دو نسخه؛ اعلان فقط برای پایدار":"بررسی دوره‌ای نسخه‌های پایدار حدود هر ۱۲ ساعت")
            :"بررسی خودکار فعال نیست.";
        progress.setText(summary);

        allApps.setSelected(!only);
        onlyUpdates.setSelected(only);
        ui.style(allApps,only?Color.TRANSPARENT:surface,only?muted:ink,14,only?0:outline);
        ui.style(onlyUpdates,only?surface:Color.TRANSPARENT,only?ink:muted,14,only?outline:0);
        onlyUpdates.setText("آپدیت‌دارها ("+number(updateCount)+")");

        items.removeAllViews();
        List<WatchList.Row> visible=WatchList.visible(rows,only);
        if(rows.isEmpty()){
            LinearLayout empty=newCard();
            empty.addView(text("هنوز ریپویی نداری",19,ink,true));
            empty.addView(text("برای افزودن برنامه به تنظیمات ← ریپوهای اضافه‌شده برو.",14,muted,false));
            place(empty,button("رفتن به تنظیمات",false,()->actions.settings()),12);
        }else if(visible.isEmpty()){
            LinearLayout empty=newCard();
            empty.addView(text("آپدیت جدیدی پیدا نشد",19,ink,true));
            empty.addView(text("فقط نسخه‌هایی اینجا می‌آیند که جدیدتر بودنشان مشخص است. برای دیدن نتیجهٔ بقیه، «همهٔ برنامه‌ها» را بزن.",14,muted,false));
            place(empty,button("نمایش همهٔ برنامه‌ها",false,()->actions.setOnlyUpdates(false)),12);
        }else{
            boolean first=true, previouslyNew=false;
            for(WatchList.Row row:visible){
                if(first||row.newer!=previouslyNew)heading(row.newer?"آپدیت‌های موجود":
                    updateCount>0?"سایر برنامه‌ها":"برنامه‌های تحت پیگیری");
                addCard(row.repo,pre);first=false;previouslyNew=row.newer;
            }
        }
        if(!rows.isEmpty()&&!engine.notificationsEnabled()){
            items.addView(button("فعال‌کردن اعلان آپدیت‌ها",false,()->actions.notifications()));
        }
        scroller.post(()->scroller.scrollTo(0,old));
    }

    private void heading(String name){
        TextView header=text(name,16,ink,true);
        header.setPadding(dp(2),dp(15),dp(2),dp(1));
        if(android.os.Build.VERSION.SDK_INT>=28)header.setAccessibilityHeading(true);
        items.addView(header);
    }

    private LinearLayout newCard(){
        LinearLayout c=col();c.setPadding(dp(14),dp(13),dp(14),dp(13));
        c.setBackground(ui.round(surface,22,outline));
        place(items,c,9);return c;
    }
    private void addCard(String repo,boolean pre){
        LinearLayout c=newCard(); LinearLayout identity=row();identity.setGravity(Gravity.CENTER_VERTICAL);c.addView(identity);
        ImageView icon=new ImageView(a);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(engine.read(repo,"pkg").isEmpty()){
            icon.setImageResource(R.drawable.rw_package);
            icon.setColorFilter(accent);icon.setPadding(dp(11),dp(11),dp(11),dp(11));
        }else{
            icon.setImageDrawable(engine.appIcon(repo));icon.setPadding(dp(5),dp(5),dp(5),dp(5));
        }
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setBackground(ui.round(subtle,13,0));
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(45),dp(45));ip.setMarginEnd(dp(10));identity.addView(icon,ip);
        LinearLayout labels=col();identity.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        TextView title=text(engine.appLabel(repo),17,ink,true);markHeading(title);labels.addView(title);
        TextView source=text(repo,12,muted,false);source.setTextDirection(View.TEXT_DIRECTION_LTR);source.setGravity(Gravity.RIGHT);labels.addView(source);
        Button github=ui.button("",subtle,ink,R.drawable.rw_external,()->actions.release(repo,""));
        github.setContentDescription("انتشارهای گیت‌هاب: "+engine.appLabel(repo));
        github.setPadding(dp(14),0,dp(14),0);identity.addView(github,new LinearLayout.LayoutParams(dp(48),dp(48)));

        String local=engine.local(repo);
        TextView installed=text("نسخهٔ نصب‌شده: "+(local.isEmpty()?"نامشخص":"\u2066"+local+"\u2069"),13,muted,false);
        place(c,installed,9);
        addRelease(c,repo,false);
        if(pre)addRelease(c,repo,true);
    }

    private void addRelease(LinearLayout card,String repo,boolean pre){
        String tag=engine.tag(repo,pre);
        List<ApkAssets.Choice> choices=engine.candidates(repo,pre);
        ReleaseStatus state=engine.releaseStatus(repo,pre,choices.size());
        String channel=pre?"پیش‌انتشار":"پایدار";
        LinearLayout panel=col();panel.setPadding(dp(11),dp(8),dp(11),dp(9));
        panel.setBackground(ui.round(bg,15,0));
        place(card,panel,8);
        LinearLayout head=row();head.setGravity(Gravity.CENTER_VERTICAL);panel.addView(head);
        TextView title=text(channel,14,ink,true);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView version=text(tag.isEmpty()?"—":tag,13,ink,true);
        version.setTextDirection(View.TEXT_DIRECTION_LTR);version.setMaxLines(2);
        version.setMaxWidth(dp(170));version.setPadding(dp(8),dp(3),dp(8),dp(3));
        version.setBackground(ui.round(surface,9,outline));head.addView(version);
        TextView chip=text(describe(repo,pre,state),12,toneInk(state.tone()),true);
        chip.setPadding(dp(8),dp(4),dp(8),dp(4));chip.setBackground(ui.round(toneBg(state.tone()),9,0));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.topMargin=dp(7);panel.addView(chip,cp);
        if(state.files){
            String pick=choices.get(0).abi;
            Button download=ui.button("دانلود "+channel,state.isUpdate()?accent:surface,
                state.isUpdate()?onAccent:ink,R.drawable.rw_download,()->actions.files(repo,pre));
            boolean stacked=a.getResources().getConfiguration().fontScale>=1.3f||
                a.getResources().getConfiguration().screenWidthDp<350;
            LinearLayout actionsRow=stacked?col():row();actionsRow.setGravity(Gravity.CENTER_VERTICAL);
            if(stacked)place(actionsRow,download,0);else actionsRow.addView(download);
            TextView abi=text(pick.equals("universal")?"Universal":pick,12,muted,false);
            abi.setTextDirection(View.TEXT_DIRECTION_LTR);abi.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,-2,1);ap.setMarginStart(dp(5));
            if(stacked)place(actionsRow,abi,5);else actionsRow.addView(abi,ap);
            place(panel,actionsRow,8);
        }else if(!tag.isEmpty()){
            place(panel,button("جزئیات "+channel,false,()->actions.files(repo,pre)),8);
        }
    }

    private int toneBg(ReleaseStatus.Tone state){
        switch(state){
            case UPDATE:return dark?0xff1a4533:0xffd9f5e5;
            case CURRENT:return dark?0xff203a50:0xffe6f0fb;
            case OLDER:return dark?0xff3d344e:0xfff0e9fb;
            case ATTENTION:return dark?0xff4a361d:0xfffff0d7;
            case ERROR:return dark?0xff532e31:0xfffce6e6;
            default:return subtle;
        }
    }
    private int toneInk(ReleaseStatus.Tone state){
        switch(state){
            case UPDATE:return dark?0xffb6f3ca:0xff155239;
            case CURRENT:return dark?0xffc7e4ff:0xff234e75;
            case OLDER:return dark?0xffe1cff9:0xff533a73;
            case ATTENTION:return dark?0xffffdc9e:0xff744407;
            case ERROR:return dark?0xffffc6cb:0xff842d36;
            default:return muted;
        }
    }

    private String describe(String repo,boolean pre,ReleaseStatus state){
        if(state.newer){
            if(state.files)return "نسخهٔ جدیدتر · آمادهٔ دانلود";
            if(!engine.assetListLoaded(repo,pre))return "نسخهٔ جدیدتر · فهرست فایل‌ها هنوز آماده نیست";
            return state.kind==ReleaseStatus.Kind.NO_APK?
                "نسخهٔ جدیدتر · این انتشار APK ندارد":"نسخهٔ جدیدتر · فایل سازگار پیدا نشد";
        }
        switch(state.kind){
            case ERROR: return "خطای بررسی · "+engine.error(repo,pre);
            case WAITING: return "هنوز بررسی نشده";
            case NONE: return "در انتشارهای اخیر پیش‌انتشاری پیدا نشد";
            case NO_APK: return engine.assetListLoaded(repo,pre)?"این انتشار APK ندارد":"فهرست فایل‌ها هنوز آماده نیست";
            case CURRENT: return "همان نسخهٔ نصب‌شده"+(state.files?"":" · فایل سازگار نیست");
            case OLDER: return "از نسخهٔ نصب‌شده قدیمی‌تر است";
            case UNKNOWN: return "جدیدتر بودن نسخه مشخص نیست";
            default: return "وضعیت نسخه مشخص نیست";
        }
    }
}
