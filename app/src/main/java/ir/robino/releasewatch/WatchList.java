package ir.robino.releasewatch;

import java.util.*;

final class WatchList {
    enum Edit { ADDED, UPDATED, MOVED, DUPLICATE, MISSING, FULL }
    static Edit plan(Set<String> repos,String old,String target,int max){
        if(old!=null&&!repos.contains(old))return Edit.MISSING;
        if(target.equals(old))return Edit.UPDATED;
        if(repos.contains(target))return Edit.DUPLICATE;
        if(old!=null)return Edit.MOVED;
        return repos.size()>=max?Edit.FULL:Edit.ADDED;
    }

    static final class Row {
        final String repo, label;
        final boolean newer, ready;
        Row(String repo,String label,ReleaseStatus stable,ReleaseStatus pre,boolean includePre){
            this.repo=repo;this.label=label;
            newer=stable.newer||(includePre&&pre!=null&&pre.newer);
            ready=stable.isUpdate()||(includePre&&pre!=null&&pre.isUpdate());
        }
        int rank(){return ready?0:newer?1:2;}
    }
    static List<Row> visible(List<Row> rows,boolean onlyUpdates){
        List<Row> copy=new ArrayList<>();
        for(Row row:rows)if(!onlyUpdates||row.newer)copy.add(row);
        copy.sort(Comparator.comparingInt(Row::rank)
            .thenComparing(row->row.label,String.CASE_INSENSITIVE_ORDER).thenComparing(row->row.repo));
        return copy;
    }
}
