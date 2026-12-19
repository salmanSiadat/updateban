package ir.robino.releasewatch;

public final class ThemeModeTest {
    private static int checked;
    private static void yes(boolean actual){
        if(!actual)throw new AssertionError("Theme assertion "+(checked+1));
        checked++;
    }
    public static void main(String[] args){
        yes(ThemeMode.parse("system")==ThemeMode.SYSTEM);
        yes(ThemeMode.parse("dark")==ThemeMode.DARK);
        yes(ThemeMode.parse("light")==ThemeMode.LIGHT);
        yes(ThemeMode.parse(null)==ThemeMode.SYSTEM);
        yes(ThemeMode.parse("")==ThemeMode.SYSTEM);
        yes(ThemeMode.parse("unknown")==ThemeMode.SYSTEM);
        yes(ThemeMode.SYSTEM.isDark(true));
        yes(!ThemeMode.SYSTEM.isDark(false));
        yes(!ThemeMode.LIGHT.isDark(true));
        yes(!ThemeMode.LIGHT.isDark(false));
        yes(ThemeMode.DARK.isDark(true));
        yes(ThemeMode.DARK.isDark(false));
        for(ThemeMode mode:ThemeMode.values())yes(ThemeMode.parse(mode.key)==mode);
        System.out.println("Theme preference checks passed: "+checked);
    }
}
