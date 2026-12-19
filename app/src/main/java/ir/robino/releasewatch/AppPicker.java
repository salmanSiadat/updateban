package ir.robino.releasewatch;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

final class AppPicker {
    interface Selection { void picked(String pkg,String label); }
    private final Activity a;
    private final PackageManager pm;
    private final VisualStyle ui;
    private final List<Row> all=new ArrayList<>(), shown=new ArrayList<>();
    private TextView count;
    private BaseAdapter adapter;
    private static final class Row {
        final String pkg,label,search;
        Row(String p,String l){pkg=p;label=l;search=RepoSearch.filter(l+" "+p);}
    }
    AppPicker(Activity a){
        this.a=a;pm=a.getPackageManager();
        ui=new VisualStyle(a);
    }
    private int dp(int d){return Math.round(d*a.getResources().getDisplayMetrics().density);}
    View view(Selection selection){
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
        LinearLayout wrap=ui.canvas();
        EditText search=new EditText(a);search.setSingleLine(true);search.setTextSize(15);
        search.setHint(a.getString(R.string.l10n_secondary_picker_search));
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ui.field(search);wrap.addView(search);
        count=ui.text("",13,ui.muted,false);ui.place(wrap,count,10);
        ListView list=new ListView(a);list.setDividerHeight(dp(1));list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x224f9473),null,new android.graphics.drawable.ColorDrawable(Color.WHITE)));
        list.setPadding(dp(10),0,dp(10),0);list.setBackground(ui.round(ui.surface,20,ui.outline));
        LinearLayout.LayoutParams listSlot=new LinearLayout.LayoutParams(-1,0,1);listSlot.topMargin=dp(8);wrap.addView(list,listSlot);
        adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Object getItem(int pos){return shown.get(pos);}
            public long getItemId(int pos){return pos;}
            public View getView(int pos,View view,android.view.ViewGroup parent){
                Row row=shown.get(pos);
                if(view==null){
                    LinearLayout line=new LinearLayout(a);line.setLayoutDirection(I18n.direction(a));
                    line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(4),dp(9),dp(4),dp(9));
                    ImageView icon=new ImageView(a);
                    LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(42),dp(42));ip.setMarginEnd(dp(12));line.addView(icon,ip);
                    LinearLayout stack=new LinearLayout(a);stack.setOrientation(1);
                    line.addView(stack,new LinearLayout.LayoutParams(0,-2,1));
                    TextView title=new TextView(a);title.setTextSize(16);title.setTextColor(ui.ink);title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);title.setTypeface(null,Typeface.BOLD);
                    title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);stack.addView(title);
                    TextView sub=new TextView(a);sub.setTextDirection(View.TEXT_DIRECTION_LTR);sub.setGravity(Gravity.START);
                    sub.setTextSize(12);sub.setTextColor(ui.muted);sub.setMaxLines(1);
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
        list.setOnItemClickListener((parent,v,pos,id)->{
            Row row=shown.get(pos);
            ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
            selection.picked(row.pkg,row.label);
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){refresh(e.toString());}
        });
        wrap.setFocusableInTouchMode(true);wrap.requestFocus();
        refresh("");return wrap;
    }
    private void refresh(String s){
        shown.clear();
        for(Row r:all)if(RepoSearch.matches(r.search,s))shown.add(r);
        count.setText(shown.isEmpty()?a.getString(R.string.l10n_secondary_picker_empty):a.getResources().getQuantityString(R.plurals.l10n_secondary_picker_count,shown.size(),shown.size()));
        adapter.notifyDataSetChanged();
    }
}

