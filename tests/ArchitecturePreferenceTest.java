package ir.robino.releasewatch;

import java.util.*;
import org.json.*;

public class ArchitecturePreferenceTest {
    static int checks;
    static final String REPO="example/demo";
    static final String STABLE="v1.8.4", PRE="v1.9.0-beta.1";
    static final String[] PHONE={"arm64-v8a","armeabi-v7a"};
    static void same(Object expected,Object actual){
        checks++;
        if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
    }
    static String assets(String tag,String... names)throws Exception{
        JSONArray list=new JSONArray();
        for(String name:names)list.put(new JSONObject().put("name",name).put("state","uploaded")
            .put("browser_download_url","https://github.com/"+REPO+"/releases/download/"+tag+"/"+name));
        return list.toString();
    }
    static List<String> select(String json,String tag,String mode,String... device){
        List<String> result=new ArrayList<>();
        for(ApkAssets.Choice choice:ApkAssets.preferred(json,REPO,tag,mode,device))result.add(choice.name);
        return result;
    }
    public static void main(String[] args)throws Exception{
        String stable=assets(STABLE,"app-arm64-v8a.apk","app-armeabi-v7a.apk","app-x86_64.apk","app-universal.apk");
        String pre=assets(PRE,"beta-x86.apk","beta-universal.apk","beta-split-arm64.apk","beta.apk");
        same("auto",ApkAssets.preference(null));
        same("auto",ApkAssets.preference("wrong"));
        same(6,ApkAssets.supportedPreferences().length);
        same(List.of("app-arm64-v8a.apk"),select(stable,STABLE,"auto",PHONE));
        same(List.of("app-armeabi-v7a.apk"),select(stable,STABLE,"armeabi-v7a",PHONE));
        same(List.of("app-x86_64.apk"),select(stable,STABLE,"x86_64",PHONE));
        same(List.of("app-universal.apk"),select(stable,STABLE,"x86",PHONE));
        same(List.of("beta-universal.apk"),select(pre,PRE,"arm64-v8a",PHONE));
        same(List.of("beta-x86.apk"),select(pre,PRE,"x86",PHONE));
        same(List.of(),select(pre,STABLE,"x86",PHONE));
        same(List.of("app-universal.apk"),select(stable,STABLE,"auto"));
        same(List.of("second-arm32.apk"),select(assets(STABLE,"second-arm32.apk","universal.apk"),STABLE,"auto",PHONE));
        same(List.of("universal.apk"),select(assets(STABLE,"second-arm32.apk","universal.apk"),STABLE,"arm64-v8a",PHONE));
        same(List.of(),select(assets(STABLE,"second-arm32.apk"),STABLE,"arm64-v8a",PHONE));
        same(List.of(),select(assets(STABLE,"demo.apk","demo-debug-universal.apk"),STABLE,"auto",PHONE));
        same(List.of("aaa-arm64.apk","bbb-arm64.apk"),select(assets(STABLE,"bbb-arm64.apk","aaa-arm64.apk","universal.apk"),STABLE,"auto",PHONE));
        same(List.of(),select(stable.replace("github.com","example.invalid"),STABLE,"auto",PHONE));
        same(List.of(),select(pre.replace("/example/demo/","/example/another/"),PRE,"auto",PHONE));
        System.out.println(checks+" architecture and separate-channel checks passed");
    }
}
