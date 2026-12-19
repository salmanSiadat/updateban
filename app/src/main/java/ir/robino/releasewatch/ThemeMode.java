package ir.robino.releasewatch;

enum ThemeMode {
    SYSTEM("system"), LIGHT("light"), DARK("dark");
    final String key;
    ThemeMode(String key){this.key=key;}
    static ThemeMode parse(String key){
        for(ThemeMode mode:values())if(mode.key.equals(key))return mode;
        return SYSTEM;
    }
    boolean isDark(boolean systemDark){
        return this==DARK||(this==SYSTEM&&systemDark);
    }
}
