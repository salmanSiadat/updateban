package ir.robino.releasewatch;

import java.net.URI;
import java.util.*;
import java.util.regex.*;
import org.json.*;

final class ApkAssets {
    private static final String[] ABIS={"arm64-v8a","armeabi-v7a","x86_64","x86","riscv64"};
    private static final Pattern[] MATCH={
        token("arm64[-_.]v8a|aarch64|arm64"),
        token("armeabi[-_.]v7a|armv7l?|arm32"),
        token("x86[-_.]64|amd64|x64"),
        token("x86(?![-_.]64)|i[3-6]86"),
        token("riscv64")
    };
    private static final Pattern UNIVERSAL=token("universal");
    private static final Pattern REJECT=token("unsigned|debug|test|split|splits|config|sources|testonly");
    static final class Choice {
        final String name,url,abi;
        final long bytes;
        Choice(String n,String u,String a,long size){name=n;url=u;abi=a;bytes=size;}
    }
    private static Pattern token(String s){return Pattern.compile("(?<![a-z0-9])(?:"+s+")(?![a-z0-9])");}

    static final String AUTO="auto";
    static String[] supportedPreferences(){
        String[] result=new String[ABIS.length+1];
        result[0]=AUTO;
        System.arraycopy(ABIS,0,result,1,ABIS.length);
        return result;
    }
    static String preference(String value){
        for(String candidate:ABIS)if(candidate.equals(value))return candidate;
        return AUTO;
    }
    // Return one tier only. Universal is a fallback, not an extra download.
    static List<Choice> preferred(String json,String repo,String tag,String selected,String[] device){
        String mode=preference(selected);
        List<Choice> matches=choices(json,repo,tag,AUTO.equals(mode)?device:new String[]{mode});
        if(matches.isEmpty())return matches;
        String tier=matches.get(0).abi;
        List<Choice> result=new ArrayList<>();
        for(Choice c:matches)if(c.abi.equals(tier))result.add(c);
        return result;
    }

    static String abi(String name){
        String s=name.toLowerCase(Locale.ROOT);
        if(!s.endsWith(".apk")||REJECT.matcher(s).find())return "";
        String match="";
        for(int i=0;i<ABIS.length;i++) if(MATCH[i].matcher(s).find()){
            if(!match.isEmpty())return "";
            match=ABIS[i];
        }
        if(UNIVERSAL.matcher(s).find())return match.isEmpty()?"universal":"";
        return match;
    }

    static boolean official(String url,String repo,String tag,String name){
        try{
            if(repo.isEmpty()||tag.isEmpty()||name.isEmpty()||name.contains("/")||name.contains("\\"))return false;
            for(String part:tag.split("/",-1)) if(part.isEmpty()||part.equals(".")||part.equals(".."))return false;
            URI u=URI.create(url);
            String[] chunks=u.getPath().split("/",4);
            return "https".equalsIgnoreCase(u.getScheme())&&"github.com".equalsIgnoreCase(u.getHost())
              &&u.getPort()==-1&&u.getUserInfo()==null&&u.getRawQuery()==null&&u.getRawFragment()==null
              &&chunks.length==4&&(chunks[1]+"/"+chunks[2]).equalsIgnoreCase(repo)
              &&chunks[3].equals("releases/download/"+tag+"/"+name);
        }catch(RuntimeException e){return false;}
    }

    static List<Choice> choices(String json,String repo,String tag,String[] phone){
        Map<String,Integer> ranks=new HashMap<>();
        for(int i=0;i<phone.length;i++)ranks.putIfAbsent(phone[i],i);
        ranks.put("universal",phone.length);
        List<Choice> list=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        try{
            JSONArray arr=new JSONArray(json);
            for(int i=0;i<arr.length();i++){
                JSONObject a=arr.optJSONObject(i);
                if(a==null||!"uploaded".equals(a.optString("state")))continue;
                String name=a.optString("name"), url=a.optString("browser_download_url"), abi=abi(name);
                if(ranks.containsKey(abi)&&official(url,repo,tag,name)&&seen.add(url))
                    list.add(new Choice(name,url,abi,a.optLong("size",0)));
            }
        }catch(JSONException ignored){}
        list.sort(Comparator.comparingInt((Choice a)->ranks.get(a.abi)).thenComparing(a->a.name,String.CASE_INSENSITIVE_ORDER));
        return list;
    }
}

