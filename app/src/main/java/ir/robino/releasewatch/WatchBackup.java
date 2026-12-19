package ir.robino.releasewatch;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import org.json.*;

final class WatchBackup {
    static final int MAX_BYTES=256*1024, MAX_ENTRIES=500;
    private static final String KIND="releasewatch.watch-list";
    static final class Entry {
        final String repo,pkg,version;
        Entry(String r,String p,String v){repo=r;pkg=p;version=v;}
    }
    private static boolean fields(JSONObject o,String... names){
        if(o.length()!=names.length)return false;
        for(String name:names)if(!o.has(name))return false;
        return true;
    }
    private static Entry validated(String raw,String pkg,String version)throws JSONException{
        String repo=Rules.repo(raw);
        if(repo==null||!repo.equals(raw.toLowerCase(Locale.ROOT))||
            pkg.length()>255||(!pkg.isEmpty()&&!pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*"))||
            version.length()>128||version.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT))
            throw new JSONException("Invalid record");
        return new Entry(repo,pkg,version);
    }
    static byte[] encode(List<Entry> rows)throws JSONException{
        if(rows.size()>MAX_ENTRIES)throw new JSONException("List too large");
        JSONArray apps=new JSONArray();
        Set<String> seen=new HashSet<>();
        for(Entry item:rows){
            Entry e=validated(item.repo,item.pkg,item.version);
            if(!seen.add(e.repo))throw new JSONException("Duplicate repository");
            apps.put(new JSONObject().put("repo",e.repo).put("package",e.pkg).put("manualVersion",e.version));
        }
        byte[] output=(new JSONObject().put("kind",KIND).put("schemaVersion",1).put("apps",apps).toString(2)+"\n")
            .getBytes(StandardCharsets.UTF_8);
        if(output.length>MAX_BYTES)throw new JSONException("List too large");
        return output;
    }
    static List<Entry> decode(InputStream in)throws IOException,JSONException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buffer=new byte[4096];int n;
        while((n=in.read(buffer))!=-1){
            if(data.size()+n>MAX_BYTES)throw new IOException("Backup too large");
            data.write(buffer,0,n);
        }
        String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data.toByteArray())).toString();
        if(text.startsWith("\uFEFF"))text=text.substring(1);
        JSONTokener tok=new JSONTokener(text);
        Object root=tok.nextValue();
        if(!(root instanceof JSONObject)||tok.nextClean()!=0||text.indexOf('\0')!=-1)throw new JSONException("Invalid backup");
        JSONObject object=(JSONObject)root;
        if(!fields(object,"kind","schemaVersion","apps")||!KIND.equals(object.opt("kind"))||
            !Integer.valueOf(1).equals(object.opt("schemaVersion")))throw new JSONException("Unknown backup");
        JSONArray apps=object.getJSONArray("apps");
        if(apps.length()>MAX_ENTRIES)throw new JSONException("List too large");
        Set<String> seen=new HashSet<>();
        List<Entry> result=new ArrayList<>();
        for(int i=0;i<apps.length();i++){
            JSONObject row=apps.getJSONObject(i);
            if(!fields(row,"repo","package","manualVersion")||!(row.opt("repo") instanceof String)||
                !(row.opt("package") instanceof String)||!(row.opt("manualVersion") instanceof String))
                throw new JSONException("Invalid record");
            Entry e=validated(row.getString("repo"),row.getString("package"),row.getString("manualVersion"));
            if(!seen.add(e.repo))throw new JSONException("Duplicate repository");
            result.add(e);
        }
        return result;
    }
    static List<Entry> additions(Set<String> existing,List<Entry> incoming){
        Set<String> known=new HashSet<>();
        for(String repo:existing)known.add(repo.toLowerCase(Locale.ROOT));
        List<Entry> fresh=new ArrayList<>();
        for(Entry e:incoming)if(known.add(e.repo))fresh.add(e);
        return fresh;
    }
}
