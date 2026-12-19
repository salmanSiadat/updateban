package ir.robino.releasewatch;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

final class AppPicker {
    interface Selection { void picked(String pkg,String label); }
    private final Activity a;
    private final PackageManager pm;
    private final boolean dark;
    private final List<Row> all=new ArrayList<>(), shown=new ArrayList<>();
    private TextView count;
    private BaseAdapter adapter;
    private static final class Row {
        final String pkg,label,search;
        Row(String p,String l){pkg=p;label=l;search=RepoSearch.filter(l+" "+p);}
    }
    AppPicker(Activity a){
        this.a=a;pm=a.getPackageManager();
        dark=(a.getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    private int dp(int d){return Math.round(d*a.getResources().getDisplayMetrics().density);}
    @SuppressWarnings("deprecation")
    void show(Selection selection){
        Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> names=new HashSet<>();
        for(ResolveInfo info:pm.queryIntentActivities(i,0)){
            if(info.activityInfo==null)continue;
            ApplicationInfo ai=info.activityInfo.applicationInfo;
            if(ai==null||ai.packageName.equals(a.getPackageName())||!names.add(ai.packageName))continue;
            all.add(new Row(ai.packageName,pm.getApplicationLabel(ai).toString()));
        }
        all.sort(Comparator.comparing((Row r)->r.label,String.CASE_INSENSITIVE_ORDER).thenComparing(r->r.pkg));
        shown.addAll(all);
        LinearLayout wrap=new LinearLayout(a);wrap.setOrientation(1);wrap.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        wrap.setPadding(dp(18),dp(13),dp(18),dp(6));
        EditText search=new EditText(a);search.setSingleLine(true);search.setTextSize(15);
        search.setHint("جست‌وجو با نام برنامه یا پکیج");
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setPadding(dp(12),0,dp(12),0);
        GradientDrawable border=new GradientDrawable();border.setColor(dark?0xff25342c:0xfff1f7f4);border.setCornerRadius(dp(14));
        border.setStroke(dp(1),dark?0xff4b6355:0xffcfddd6);search.setBackground(border);
        wrap.addView(search,new LinearLayout.LayoutParams(-1,dp(49)));
        count=new TextView(a);count.setTextColor(dark?0xffb3c5b9:0xff52645c);count.setPadding(0,dp(10),0,dp(5));wrap.addView(count);
        ListView list=new ListView(a);list.setDividerHeight(dp(1));list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x224f9473),null,new android.graphics.drawable.ColorDrawable(Color.WHITE)));
        int h=Math.max(110,Math.min(390,a.getResources().getConfiguration().screenHeightDp-310));
        wrap.addView(list,new LinearLayout.LayoutParams(-1,dp(h)));
        adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Object getItem(int pos){return shown.get(pos);}
            public long getItemId(int pos){return pos;}
            public View getView(int pos,View view,android.view.ViewGroup parent){
                Row row=shown.get(pos);
                if(view==null){
                    LinearLayout line=new LinearLayout(a);line.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                    line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(4),dp(9),dp(4),dp(9));
                    ImageView icon=new ImageView(a);
                    LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(42),dp(42));ip.setMarginEnd(dp(12));line.addView(icon,ip);
                    LinearLayout stack=new LinearLayout(a);stack.setOrientation(1);
                    line.addView(stack,new LinearLayout.LayoutParams(0,-2,1));
                    TextView title=new TextView(a);title.setTextSize(16);title.setTextColor(dark?0xffedf5ef:0xff18231d);title.setTypeface(null,Typeface.BOLD);
                    title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);stack.addView(title);
                    TextView sub=new TextView(a);sub.setTextDirection(View.TEXT_DIRECTION_LTR);sub.setGravity(Gravity.RIGHT);
                    sub.setTextSize(12);sub.setTextColor(dark?0xffb3c5b9:0xff57665e);sub.setMaxLines(1);
                    sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);stack.addView(sub);
                    line.setTag(new Object[]{icon,title,sub});view=line;
                }
                Object[] v=(Object[])view.getTag();
                try{((ImageView)v[0]).setImageDrawable(pm.getApplicationIcon(row.pkg));}
                catch(PackageManager.NameNotFoundException ex){((ImageView)v[0]).setImageDrawable(pm.getDefaultActivityIcon());}
                ((TextView)v[1]).setText(row.label);((TextView)v[2]).setText(row.pkg);
                return view;
            }
        };
        list.setAdapter(adapter);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("انتخاب برنامهٔ نصب‌شده").setView(wrap)
          .setNegativeButton("انصراف",null).create();
        list.setOnItemClickListener((parent,v,pos,id)->{
            Row row=shown.get(pos);
            ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
            d.dismiss();selection.picked(row.pkg,row.label);
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){refresh(e.toString());}
        });
        wrap.setFocusableInTouchMode(true);wrap.requestFocus();
        d.show();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        refresh("");
    }
    private void refresh(String s){
        shown.clear();
        for(Row r:all)if(RepoSearch.matches(r.search,s))shown.add(r);
        count.setText(shown.isEmpty()?"برنامه‌ای پیدا نشد":shown.size()+" برنامه");
        adapter.notifyDataSetChanged();
    }
}

