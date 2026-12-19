package ir.robino.releasewatch;

import java.net.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

final class RepoSearch {
    static final class Result {
        final String repo,desc;
        final boolean fork,archived;
        Result(String r,String d,boolean f,boolean a){repo=r;desc=d;fork=f;archived=a;}
        String display(String forkLabel,String archivedLabel){return repo+(fork?"  ·  "+forkLabel:"")+(archived?"  ·  "+archivedLabel:"")+
            (desc.isEmpty()?"":"\n"+desc);}
    }
    static String filter(String s){
        return s.toLowerCase(Locale.ROOT).replace('ي','ی').replace('ى','ی').replace('ك','ک')
            .replace("\u200c"," ").replaceAll("\\p{M}","").trim();
    }
    static boolean matches(String normalized,String query){
        for(String word:filter(query).split("\\s+"))if(!normalized.contains(word))return false;
        return true;
    }
    static List<String> queries(String pkg,String label){
        List<String> q=new ArrayList<>();
        if(pkg.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))
            q.add("\""+pkg+"\" in:readme");
        String safe=label.replaceAll("[^\\p{L}\\p{N}\\s-]"," ").trim().replaceAll("\\s+"," ");
        if(safe.length()>45)safe=safe.substring(0,45).trim();
        if(safe.length()>=2)q.add("\""+safe+"\" in:name");
        return q;
    }
    static void parse(String data,Map<String,Result> into)throws JSONException{
        JSONArray list=new JSONObject(data).getJSONArray("items");
        for(int i=0;i<list.length();i++){
            JSONObject o=list.optJSONObject(i);
            if(o==null||o.optBoolean("private"))continue;
            String name=o.optString("full_name"), repo=Rules.repo(name);
            if(repo==null||!repo.equalsIgnoreCase(name))continue;
            String desc=o.isNull("description")?"":o.optString("description").replaceAll("[\\r\\n\\t]"," ").trim();
            if(desc.length()>105)desc=desc.substring(0,105)+"…";
            into.putIfAbsent(repo,new Result(repo,desc,o.optBoolean("fork"),o.optBoolean("archived")));
        }
    }
    static List<Result> search(String pkg,String label)throws Exception{
        Map<String,Result> found=new LinkedHashMap<>();
        Exception failure=null;
        for(String q:queries(pkg,label)){
            try{parse(request(q),found);}
            catch(Exception e){failure=e;}
        }
        if(found.isEmpty()&&failure!=null)throw failure;
        List<Result> list=new ArrayList<>(found.values());
        return list.subList(0,Math.min(list.size(),8));
    }
    private static String request(String q)throws Exception{
        URL u=URI.create("https://api.github.com/search/repositories?per_page=6&q="+URLEncoder.encode(q,"UTF-8")).toURL();
        HttpURLConnection c=(HttpURLConnection)u.openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5000);c.setReadTimeout(7000);
        c.setRequestProperty("Accept","application/vnd.github+json");c.setRequestProperty("User-Agent","Robino-ReleaseWatch");
        try{
            int status=c.getResponseCode();
            if(status==429||status==403)throw new IOException("limit");
            if(status!=200)throw new IOException("HTTP "+status);
            try(InputStream in=c.getInputStream()){
                ByteArrayOutputStream buf=new ByteArrayOutputStream();
                byte[] b=new byte[4096];int n;
                while((n=in.read(b))!=-1){
                    if(buf.size()+n>1048576)throw new IOException("response too large");
                    buf.write(b,0,n);
                }
                return new String(buf.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{c.disconnect();}
    }
}

