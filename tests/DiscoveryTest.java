package ir.robino.releasewatch;

import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public class DiscoveryTest {
    static int checks;
    static void eq(Object expected,Object actual){
        checks++;
        if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
    }
    static String asset(String name){
        return "https://github.com/proj/android/releases/download/v2.0.0/"+name;
    }
    static JSONObject apk(String name,String url)throws Exception{
        return new JSONObject().put("name",name).put("browser_download_url",url).put("state","uploaded");
    }
    public static void main(String[] args)throws Exception{
        eq("arm64-v8a",ApkAssets.abi("app-arm64-v8a-v2.0.0.apk"));
        eq("arm64-v8a",ApkAssets.abi("App_AARCH64.APK"));
        eq("armeabi-v7a",ApkAssets.abi("app-armeabi-v7a.apk"));
        eq("x86_64",ApkAssets.abi("app_x86_64.apk"));
        eq("x86",ApkAssets.abi("app-x86.apk"));
        eq("universal",ApkAssets.abi("app-v2-universal.apk"));
        for(String bad:new String[]{"app.apk","split-arm64.apk","app-config.arm64.apk","app-x86_64-unsigned.apk",
                                    "app-debug-arm64.apk","app-arm64-universal.apk","app-arm64.zip","app-x86-x86_64.apk"})
            eq("",ApkAssets.abi(bad));
        eq(false,ApkAssets.official("https://github.com@wrong.example/proj/android/releases/download/v2.0.0/app.apk",
                                   "proj/android","v2.0.0","app.apk"));
        eq(false,ApkAssets.official(asset("app.apk").replace("proj/android","other/android"),"proj/android","v2.0.0","app.apk"));
        eq(true,ApkAssets.official(asset("app-v2%20universal.apk"),"proj/android","v2.0.0","app-v2 universal.apk"));
        JSONArray assets=new JSONArray();
        for(String n:new String[]{"app-universal.apk","app-x86_64.apk","app-arm64.apk","app-armeabi-v7a.apk",
                                  "app-oss-arm64.apk","app-arm64.apk","app-debug-arm64.apk"})
            assets.put(apk(n,asset(n)));
        assets.put(apk("evil-arm64.apk","https://bad.example/x.apk"));
        List<ApkAssets.Choice> phone=ApkAssets.choices(assets.toString(),"proj/android","v2.0.0",new String[]{"arm64-v8a","armeabi-v7a"});
        eq(4,phone.size());
        eq("app-arm64.apk",phone.get(0).name);
        eq("app-oss-arm64.apk",phone.get(1).name);
        eq("armeabi-v7a",phone.get(2).abi);
        eq("universal",phone.get(3).abi);
        eq(1,ApkAssets.choices(assets.toString(),"proj/android","v2.0.0",new String[]{"riscv64"}).size());
        eq(0,ApkAssets.choices("[]","proj/android","v2.0.0",new String[]{"riscv64"}).size());
        eq(true,RepoSearch.matches(RepoSearch.filter("پيام‌رسان بله org.bale"),"پیام رسان BALE"));
        eq(false,RepoSearch.matches(RepoSearch.filter("بله org.bale"),"رسـان"));
        eq(true,RepoSearch.matches(RepoSearch.filter("Music Box com.music"),"BOx com.mu"));
        eq(Arrays.asList("\"dev.foo.client\" in:readme","\"Foo Bar\" in:name"),RepoSearch.queries("dev.foo.client","Foo: Bar"));
        eq(Collections.emptyList(),RepoSearch.queries("bad/../x","!!"));
        Map<String,RepoSearch.Result> parsed=new LinkedHashMap<>();
        RepoSearch.parse("{\"items\":[{\"full_name\":\"Foo/Bar\",\"description\":null},{\"full_name\":\"foo/bar\"},{\"full_name\":\"x/y\",\"private\":true},{\"full_name\":\"evil.com/x/y\"}]}",parsed);
        eq(1,parsed.size());eq("",parsed.get("foo/bar").desc);
        eq(-1,Rules.releaseCompare("2.0.4","2.1.0-beta.3"));
        eq(1,Rules.releaseCompare("2.1.0","2.1.0-beta.3"));
        eq(-1,Rules.releaseCompare("2.0.0-rc","2.1.0"));
        eq(1,Rules.releaseCompare("2.1.0-beta.10","2.1.0-beta.3"));
        eq(null,Rules.releaseCompare("Tweaked-Snapshot","Different-Snapshot"));
        System.out.println(checks+" discovery, version, search and ABI checks passed");
        if(args.length==2){
            parsed.clear();
            RepoSearch.parse(read(args[0]),parsed);
            if(!parsed.containsKey("imranr98/obtainium"))throw new AssertionError("Obtainium not in live suggestions");
            GitHubRelease r=GitHubRelease.stable(read(args[1]));
            List<ApkAssets.Choice> real=ApkAssets.choices(r.assetData,"breezy-weather/breezy-weather",r.tag,
                                                         new String[]{"arm64-v8a","armeabi-v7a"});
            if(real.isEmpty()||!real.get(0).abi.equals("arm64-v8a"))throw new AssertionError("No matching live ARM64 asset");
            System.out.println("Live search: "+parsed.get("imranr98/obtainium").repo);
            System.out.println("Live compatible filename: "+real.get(0).name);
        }
    }
    static String read(String path)throws Exception{return new String(Files.readAllBytes(Paths.get(path)),StandardCharsets.UTF_8);}
}
