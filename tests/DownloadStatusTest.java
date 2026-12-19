package ir.robino.releasewatch;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public class DownloadStatusTest {
    static int checks;
    static void eq(Object expected,Object actual){
        checks++;
        if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
    }
    static void state(String local,String tag,boolean checked,boolean hasApk,int variants,String err,ReleaseStatus.Kind kind,boolean files,boolean update){
        ReleaseStatus r=ReleaseStatus.resolve(tag,local,checked,hasApk,variants,err);
        eq(kind,r.kind);eq(files,r.files);eq(update,r.isUpdate());
    }
    public static void main(String[] args)throws Exception{
        state("1.8.4","v1.8.4",true,true,2,"",ReleaseStatus.Kind.CURRENT,true,false);
        state("WhiteVPN stable","v1.8.4",true,true,2,"",ReleaseStatus.Kind.UNKNOWN,true,false);
        state("","v1.8.4",true,true,2,"",ReleaseStatus.Kind.UNKNOWN,true,false);
        state("1.8.3","v1.8.4",true,true,2,"",ReleaseStatus.Kind.NEWER,true,true);
        state("1.8.5","v1.8.4",true,true,2,"",ReleaseStatus.Kind.OLDER,true,false);
        state("1.8.3","v1.8.4",true,true,0,"",ReleaseStatus.Kind.NEWER,false,false);
        state("1.8.3","v1.8.4",true,false,0,"",ReleaseStatus.Kind.NO_APK,false,false);
        state("1.8.3","v1.8.4",true,true,1,"temporary",ReleaseStatus.Kind.ERROR,true,false);
        state("1.8.3","",true,false,0,"temporary",ReleaseStatus.Kind.ERROR,false,false);
        state("1.8.3","",true,false,0,"",ReleaseStatus.Kind.NONE,false,false);
        state("1.8.3","",false,false,0,"",ReleaseStatus.Kind.WAITING,false,false);
        state("2.1.0","2.1.0-beta.3",true,true,1,"",ReleaseStatus.Kind.OLDER,true,false);
        if(args.length>0){
            String data=new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8);
            GitHubRelease white=GitHubRelease.stable(data);
            eq("v1.8.4",white.tag);
            List<ApkAssets.Choice> arm=ApkAssets.choices(white.assetData,"whitedns/whitevpn",white.tag,
                new String[]{"arm64-v8a","armeabi-v7a"});
            eq(3,arm.size());
            eq("WhiteVPN-V1.8.4-arm64-v8a.apk",arm.get(0).name);
            eq("armeabi-v7a",arm.get(1).abi);
            eq("universal",arm.get(2).abi);
            eq(80430651L,arm.get(0).bytes);
            for(String installed:new String[]{"1.7.1","1.8.3","1.8.4","","WhiteVPN V1.8.4"}){
                ReleaseStatus decision=ReleaseStatus.resolve(white.tag,installed,true,white.apk,arm.size(),"");
                eq(true,decision.files);eq(installed.equals("1.7.1")||installed.equals("1.8.3"),decision.isUpdate());
            }
            System.out.println("Live WhiteVPN fixture: "+white.tag+" → "+arm.get(0).name+"; download visible for equal/unknown local version");
        }
        System.out.println(checks+" download-status checks passed");
    }
}
