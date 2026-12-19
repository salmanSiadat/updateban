package ir.robino.releasewatch;

import java.util.*;

public class WatchListTest {
    static int checks;
    static void same(Object expected,Object actual){
        checks++;
        if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
    }
    static ReleaseStatus state(String remote,String local,int candidates,boolean apk,String error){
        return ReleaseStatus.resolve(remote,local,true,apk,candidates,error);
    }
    static List<String> names(List<WatchList.Row> rows){
        List<String> result=new ArrayList<>();
        for(WatchList.Row row:rows)result.add(row.repo);
        return result;
    }
    public static void main(String[] args){
        ReleaseStatus newer=state("v2.0.0","1.0",1,true,"");
        ReleaseStatus blocked=state("v2.0.0","1.0",0,true,"");
        ReleaseStatus noApk=state("v2.0.0","1.0",0,false,"");
        ReleaseStatus sameVersion=state("v1.0.0","1.0",1,true,"");
        ReleaseStatus older=state("v0.9.9","1.0",1,true,"");
        ReleaseStatus unknown=state("nightly","1.0",1,true,"");
        ReleaseStatus error=state("v2.0.0","1.0",1,true,"timeout");
        ReleaseStatus wait=ReleaseStatus.resolve("","1.0",false,false,0,"");

        same(ReleaseStatus.Tone.UPDATE,newer.tone());
        same(ReleaseStatus.Tone.ATTENTION,blocked.tone());
        same(ReleaseStatus.Tone.ATTENTION,noApk.tone());
        same(ReleaseStatus.Tone.CURRENT,sameVersion.tone());
        same(ReleaseStatus.Tone.OLDER,older.tone());
        same(ReleaseStatus.Tone.ATTENTION,unknown.tone());
        same(ReleaseStatus.Tone.ERROR,error.tone());
        same(ReleaseStatus.Tone.NEUTRAL,wait.tone());
        same(true,noApk.newer);
        same(false,noApk.isUpdate());
        same(false,error.newer);
        same(true,error.files);
        same(false,error.isUpdate());
        same(false,new WatchList.Row("a/b","Beta",sameVersion,newer,false).newer);
        same(true,new WatchList.Row("a/b","Beta",sameVersion,newer,true).ready);
        List<WatchList.Row> rows=Arrays.asList(
            new WatchList.Row("repo/1","A",sameVersion,null,false),
            new WatchList.Row("repo/2","B",blocked,null,false),
            new WatchList.Row("repo/3","C",newer,null,false),
            new WatchList.Row("repo/4","A",error,null,false),
            new WatchList.Row("repo/5","A1",unknown,null,false),
            new WatchList.Row("repo/6","Beta",sameVersion,newer,true)
        );
        same(List.of("repo/6","repo/3","repo/2","repo/1","repo/4","repo/5"),names(WatchList.visible(rows,false)));
        same(List.of("repo/6","repo/3","repo/2"),names(WatchList.visible(rows,true)));
        same(List.of("repo/1","repo/2","repo/3","repo/4","repo/5","repo/6"),names(rows));
        same(List.of(),WatchList.visible(Collections.singletonList(rows.get(0)),true));
        Set<String> saved=new HashSet<>(Arrays.asList("org/a","org/b"));
        same(WatchList.Edit.ADDED,WatchList.plan(saved,null,"org/c",3));
        same(WatchList.Edit.FULL,WatchList.plan(saved,null,"org/c",2));
        same(WatchList.Edit.UPDATED,WatchList.plan(saved,"org/a","org/a",2));
        same(WatchList.Edit.MOVED,WatchList.plan(saved,"org/a","org/c",2));
        same(WatchList.Edit.DUPLICATE,WatchList.plan(saved,"org/a","org/b",3));
        same(WatchList.Edit.DUPLICATE,WatchList.plan(saved,null,"org/a",3));
        same(WatchList.Edit.MISSING,WatchList.plan(saved,"org/removed","org/c",3));
        same(Set.of("org/a","org/b"),saved);
        System.out.println(checks+" status, filter, sorting and repo management checks passed");
    }
}
