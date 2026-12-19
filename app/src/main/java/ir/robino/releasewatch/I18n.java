package ir.robino.releasewatch;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.text.TextUtils;
import java.text.NumberFormat;
import java.util.Locale;

final class I18n {
    static final String FA="fa", EN="en";
    private static final String PREFS="appearance", KEY="language";
    private I18n(){}
    private static SharedPreferences prefs(Context context){return context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static String language(Context context){return EN.equals(prefs(context).getString(KEY,FA))?EN:FA;}
    static boolean select(Context context,String language){
        if(!FA.equals(language)&&!EN.equals(language))return false;
        return prefs(context).edit().putString(KEY,language).commit();
    }
    static Locale locale(Context context){return Locale.forLanguageTag(language(context));}
    static Context context(Context base){
        Locale locale=locale(base);
        Configuration config=new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }
    static int direction(Context context){return TextUtils.getLayoutDirectionFromLocale(locale(context));}
    static String integer(Context context,int n){return NumberFormat.getIntegerInstance(locale(context)).format(n);}
}
