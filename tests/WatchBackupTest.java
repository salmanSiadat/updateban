package ir.robino.releasewatch;

import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class WatchBackupTest {
    private static int checks;
    private static void require(boolean good){checks++;if(!good)throw new AssertionError("case "+checks);}
    private static String wrap(String rows){
        return "{\"kind\":\"releasewatch.watch-list\",\"schemaVersion\":1,\"apps\":["+rows+"]}";
    }
    private static List<WatchBackup.Entry> read(String text)throws Exception{
        return WatchBackup.decode(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
    private static void rejects(String text)throws Exception{
        boolean failed=false;try{read(text);}catch(org.json.JSONException|IOException expected){failed=true;}
        require(failed);
    }
    public static void main(String[] args)throws Exception{
        List<WatchBackup.Entry> input=Arrays.asList(
            new WatchBackup.Entry("own/test","org.example.app",""),
            new WatchBackup.Entry("example/second","","1.۲.3"));
        byte[] json=WatchBackup.encode(input);
        List<WatchBackup.Entry> parsed=read(new String(json,StandardCharsets.UTF_8));
        require(parsed.size()==2);
        require(parsed.get(0).repo.equals("own/test"));
        require(parsed.get(0).pkg.equals("org.example.app"));
        require(parsed.get(1).version.equals("1.۲.3"));
        require(read("\uFEFF"+new String(json,StandardCharsets.UTF_8)).size()==2);
        require(WatchBackup.additions(Collections.singleton("OWN/TEST"),parsed).size()==1);
        require(WatchBackup.additions(Collections.singleton("OWN/TEST"),parsed).get(0).repo.equals("example/second"));
        require(WatchBackup.additions(new HashSet<>(Arrays.asList("own/test","example/second")),parsed).isEmpty());
        require(read(wrap("")).isEmpty());
        String r="{\"repo\":\"OWN/Test\",\"package\":\"\",\"manualVersion\":\"\"}";
        require(read(wrap(r)).get(0).repo.equals("own/test"));
        rejects(wrap(r+","+r.toLowerCase(Locale.ROOT)));
        rejects(wrap(r.replace("OWN/Test","https://github.com/own/test")));
        rejects(wrap(r.replace("OWN/Test","own/test/releases")));
        rejects(wrap(r.replace("OWN/Test","own/..")));
        rejects(wrap(r.replace("\"package\":\"\"","\"package\":\"not a package\"")));
        rejects(wrap(r.replace("\"package\":\"\"","\"package\":7")));
        rejects(wrap(r.replace("\"manualVersion\":\"\"","\"manualVersion\":\"a\\n\"")));
        rejects(wrap(r.replace("\"manualVersion\":\"\"","\"manualVersion\":\"a\\u202e\"")));
        rejects(wrap(r).replace("\"schemaVersion\":1","\"schemaVersion\":2"));
        rejects(wrap(r).replace("\"schemaVersion\":1","\"schemaVersion\":\"1\""));
        rejects(wrap(r)+"{}");
        rejects(wrap(r.replace("\"repo\"","\"url\"")));
        rejects(wrap(r.replace("{","{\"token\":\"synthetic\",")));
        boolean tooBig=false;
        try{WatchBackup.decode(new ByteArrayInputStream(new byte[WatchBackup.MAX_BYTES+1]));}
        catch(IOException expected){tooBig=true;}
        require(tooBig);
        byte[] invalidUtf8={(byte)0xC0,(byte)0x80};
        boolean badUtf8=false;
        try{WatchBackup.decode(new ByteArrayInputStream(invalidUtf8));}
        catch(IOException expected){badUtf8=true;}
        require(badUtf8);
        System.out.println("PASS "+checks+" backup/merge checks");
    }
}
