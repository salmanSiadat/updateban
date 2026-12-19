package ir.robino.releasewatch;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class VisualStyle {
    final Context ctx;
    final boolean dark;
    final int bg,surface,subtle,outline,ink,muted,accent,onAccent;
    VisualStyle(Context ctx){
        this.ctx=ctx;
        dark=isDark(ctx);
        bg=dark?0xff10191f:0xfff3f6f7; surface=dark?0xff18252d:0xffffffff;
        subtle=dark?0xff233a3b:0xffe1f1ea; outline=dark?0xff344a52:0xffd9e3e5;
        ink=dark?0xffeef7f7:0xff102631; muted=dark?0xffadc2c7:0xff4a616a;
        accent=dark?0xff9bebc1:0xff00664c; onAccent=dark?0xff112e24:0xffffffff;
    }
    static boolean isDark(Context ctx){
        return (ctx.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
    }
    int dp(int d){return Math.round(d*ctx.getResources().getDisplayMetrics().density);}
    GradientDrawable round(int fill,int radius,int border){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));
        if(border!=0)g.setStroke(dp(1),border);return g;
    }
    GradientDrawable gradient(int start,int end,int radius){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TR_BL,new int[]{start,end});
        g.setCornerRadius(dp(radius));return g;
    }
    void style(Button button,int fill,int foreground,int radius,int border){
        GradientDrawable mask=round(Color.WHITE,radius,0);
        button.setBackgroundTintList(null);
        int ripple=(foreground&0x00ffffff)|0x33000000;
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple),round(fill,radius,border),mask));
        button.setTextColor(foreground);
    }
    Button button(String text,int fill,int foreground,int glyph,Runnable fn){
        Button b=new Button(ctx);b.setAllCaps(false);b.setText(text);b.setTextSize(14);
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setPadding(dp(13),dp(8),dp(13),dp(8));b.setStateListAnimator(null);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        style(b,fill,foreground,14,0);
        if(glyph!=0){
            Drawable icon=ctx.getDrawable(glyph);
            if(icon!=null){
                icon=icon.mutate();icon.setTint(foreground);icon.setBounds(0,0,dp(19),dp(19));
                b.setCompoundDrawablesRelative(icon,null,null,null);b.setCompoundDrawablePadding(dp(6));
            }
        }
        b.setOnClickListener(v->fn.run());return b;
    }
    TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(ctx);t.setText(value);t.setTextSize(sp);t.setTextColor(color);
        t.setGravity(Gravity.START);
        t.setLineSpacing(dp(2),1f);
        if(bold)t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));return t;
    }
    LinearLayout column(){LinearLayout v=new LinearLayout(ctx);v.setOrientation(1);return v;}
    LinearLayout row(){return new LinearLayout(ctx);}
    View rule(){View v=new View(ctx);v.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(1)));v.setBackgroundColor(outline);return v;}
    void place(LinearLayout parent,View child,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(child,p);
    }
    void heading(View v){if(android.os.Build.VERSION.SDK_INT>=28)v.setAccessibilityHeading(true);}
    LinearLayout canvas(){
        LinearLayout page=column();page.setLayoutDirection(I18n.direction(ctx));
        page.setPadding(dp(16),dp(15),dp(16),dp(22));page.setBackgroundColor(bg);return page;
    }
    ScrollView scroll(LinearLayout content){
        ScrollView out=new ScrollView(ctx);out.setFillViewport(true);out.setVerticalScrollBarEnabled(false);
        out.addView(content);return out;
    }
    LinearLayout card(LinearLayout parent){
        LinearLayout card=column();card.setPadding(dp(15),dp(13),dp(15),dp(14));
        card.setBackground(round(surface,20,outline));place(parent,card,parent.getChildCount()==0?0:10);return card;
    }
    void field(EditText e){
        e.setBackground(round(bg,14,outline));e.setTextColor(ink);e.setHintTextColor(muted);
        e.setTextSize(15);e.setMinHeight(dp(52));e.setPadding(dp(12),dp(9),dp(12),dp(9));
    }
}
