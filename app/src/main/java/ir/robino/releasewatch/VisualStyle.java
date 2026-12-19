package ir.robino.releasewatch;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;

final class VisualStyle {
    final Context ctx;
    final boolean dark;
    final int bg,surface,subtle,outline,ink,muted,accent,onAccent;
    VisualStyle(Context ctx){
        this.ctx=ctx;
        dark=isDark(ctx);
        bg=dark?0xff0e181c:0xfff1f5f4; surface=dark?0xff152328:0xffffffff;
        subtle=dark?0xff22343a:0xffe6efec; outline=dark?0xff31484b:0xffd5e3df;
        ink=dark?0xffeff8f5:0xff122822; muted=dark?0xffaec6be:0xff496159;
        accent=dark?0xff91e6be:0xff00684b; onAccent=dark?0xff112e24:0xffffffff;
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
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
}
