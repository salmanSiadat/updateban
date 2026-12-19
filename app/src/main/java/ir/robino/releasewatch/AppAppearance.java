package ir.robino.releasewatch;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

final class AppAppearance {
    private static final String PREFS="appearance", KEY="theme";
    private AppAppearance(){}
    private static SharedPreferences prefs(Context context){
        return context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }
    static ThemeMode theme(Context context){
        return ThemeMode.parse(prefs(context).getString(KEY,ThemeMode.SYSTEM.key));
    }
    static boolean selectTheme(Context context,ThemeMode mode){
        return mode!=null&&prefs(context).edit().putString(KEY,mode.key).commit();
    }
    static Context context(Context base){
        Context localized=I18n.context(base);
        Configuration config=new Configuration(localized.getResources().getConfiguration());
        Context application=base.getApplicationContext();
        Configuration system=(application==null?base:application).getResources().getConfiguration();
        boolean systemDark=(system.uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        int night=theme(base).isDark(systemDark)?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO;
        config.uiMode=(config.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|night;
        return localized.createConfigurationContext(config);
    }
}
