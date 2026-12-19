package ir.robino.releasewatch;

import java.util.Objects;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;

public class ReleaseTest {
    static int checks;
    static void eq(Object expected,Object actual){
        checks++;
        if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
    }
    static String item(long id,String tag,String date,boolean pre,boolean draft,String asset,String state){
        return "{\"id\":"+id+",\"tag_name\":\""+tag+"\",\"draft\":"+draft+",\"prerelease\":"+pre+
          ",\"published_at\":"+(date==null?"null":"\""+date+"\"")+
          ",\"assets\":[{\"name\":\""+asset+"\",\"state\":\""+state+"\"}]}";
    }
    public static void main(String[] args)throws Exception{
        String a=item(1,"v2.0.0-beta.1","2026-02-01T10:00:00Z",true,false,"app.apk","uploaded");
        String b=item(2,"v2.0.0-rc.2","2026-02-02T10:00:00Z",true,false,"App.APK","uploaded");
        String stable=item(3,"v2.0.0","2026-02-05T10:00:00Z",false,false,"app.apk","uploaded");
        String draft=item(4,"unpublished","2026-02-06T10:00:00Z",true,true,"app.apk","uploaded");
        String notPublished=item(5,"not-published",null,true,false,"app.apk","uploaded");
        String noApk=item(7,"test-linux","2026-02-03T10:00:00Z",true,false,"test.zip","uploaded");
        String pendingApk=item(8,"test-pending","2026-02-04T10:00:00Z",true,false,"test.apk","open");
        GitHubRelease result=GitHubRelease.prerelease("["+a+","+stable+","+b+","+draft+","+notPublished+"]");
        eq("v2.0.0-rc.2",result.tag);
        eq(true,result.apk);
        eq(null,GitHubRelease.prerelease("["+stable+","+draft+","+notPublished+"]"));
        eq(null,GitHubRelease.prerelease("[]"));
        eq("test-linux",GitHubRelease.prerelease("["+noApk+","+b+"]").tag);
        eq(false,GitHubRelease.prerelease("["+noApk+"]").apk);
        eq(false,GitHubRelease.prerelease("["+pendingApk+"]").apk);
        eq("v2.0.0",GitHubRelease.stable(stable).tag);
        try{GitHubRelease.stable(a);throw new AssertionError("Beta passed stable filter");}
        catch(JSONException expected){checks++;}
        try{GitHubRelease.prerelease("{}");throw new AssertionError("Bad array accepted");}
        catch(JSONException expected){checks++;}
        System.out.println(checks+" release checks passed");
        if(args.length>0){
            String sample=new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8);
            GitHubRelease live=GitHubRelease.prerelease(sample);
            if(live==null)throw new AssertionError("Expected prerelease in live fixture");
            System.out.println("Live API fixture: "+live.tag+", APK="+live.apk);
        }
    }
}
