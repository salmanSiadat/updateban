package ir.robino.releasewatch;

import android.content.Context;
import android.view.*;
import android.widget.*;

/** A common bar, page viewport and navigation for all application-owned routes. */
final class AppShell {
    final LinearLayout root;
    private final VisualStyle ui;
    private final FrameLayout frame;
    private final TextView title, subtitle;
    private final Button back;
    private final ImageView mark;
    private final LinearLayout nav;
    private final Button[] tabs=new Button[3];
    AppShell(Context ctx,VisualStyle style,Runnable onBack,java.util.function.IntConsumer onTab){
        ui=style;
        root=ui.column();root.setLayoutDirection(I18n.direction(ctx));root.setBackgroundColor(ui.bg);
        LinearLayout header=ui.row();
        header.setGravity(Gravity.CENTER_VERTICAL);header.setBackgroundColor(ui.surface);
        header.setPadding(ui.dp(16),ui.dp(7),ui.dp(16),ui.dp(7));
        mark=new ImageView(ctx);mark.setImageResource(R.drawable.rw_launcher_flat);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams ms=new LinearLayout.LayoutParams(ui.dp(39),ui.dp(39));ms.setMarginEnd(ui.dp(12));
        header.addView(mark,ms);
        back=ui.button("",ui.subtle,ui.ink,R.drawable.rw_back,onBack);back.setContentDescription(ctx.getString(R.string.l10n_dash_back));
        back.setPadding(ui.dp(14),0,ui.dp(13),0);
        LinearLayout.LayoutParams bs=new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48));bs.setMarginEnd(ui.dp(10));header.addView(back,bs);
        LinearLayout words=ui.column();
        title=ui.text("",20,ui.ink,true);ui.heading(title);words.addView(title);
        subtitle=ui.text("",12,ui.muted,false);words.addView(subtitle);
        header.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(header);root.addView(ui.rule());
        frame=new FrameLayout(ctx);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        nav=ui.row();nav.setGravity(Gravity.CENTER_VERTICAL);nav.setBackgroundColor(ui.surface);
        nav.setPadding(ui.dp(9),ui.dp(6),ui.dp(9),ui.dp(7));
        String[] labels={ctx.getString(R.string.l10n_dash_tab_updates),ctx.getString(R.string.l10n_dash_tab_repos),ctx.getString(R.string.l10n_dash_tab_settings)};
        int[] icons={R.drawable.rw_home,R.drawable.rw_list,R.drawable.rw_settings};
        for(int i=0;i<tabs.length;i++){
            int index=i;
            Button t=ui.button(labels[i],ui.surface,ui.ink,0,()->onTab.accept(index));
            t.setPadding(ui.dp(3),ui.dp(6),ui.dp(3),ui.dp(6));
            t.setTextSize(12);t.setCompoundDrawablePadding(ui.dp(2));
            android.graphics.drawable.Drawable glyph=ctx.getDrawable(icons[i]);
            if(glyph!=null){glyph=glyph.mutate();glyph.setTint(ui.ink);glyph.setBounds(0,0,ui.dp(18),ui.dp(18));t.setCompoundDrawables(null,glyph,null,null);}
            LinearLayout.LayoutParams w=new LinearLayout.LayoutParams(0,-2,1);w.setMarginStart(ui.dp(3));w.setMarginEnd(ui.dp(3));
            nav.addView(t,w);tabs[i]=t;
        }
        root.addView(nav);
    }
    void show(View screen,String name,String note,int selected){
        title.setText(name);subtitle.setText(note);subtitle.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);
        mark.setVisibility(selected>=0?View.VISIBLE:View.GONE);
        back.setVisibility(selected<0?View.VISIBLE:View.GONE);
        nav.setVisibility(selected>=0?View.VISIBLE:View.GONE);
        for(int i=0;i<tabs.length;i++){
            tabs[i].setSelected(i==selected);
            ui.style(tabs[i],i==selected?ui.subtle:ui.surface,ui.ink,15,0);
        }
        if(frame.getChildCount()==1&&frame.getChildAt(0)==screen)return;
        frame.removeAllViews();
        if(screen.getParent() instanceof ViewGroup)((ViewGroup)screen.getParent()).removeView(screen);
        frame.addView(screen,new FrameLayout.LayoutParams(-1,-1));
    }
}
