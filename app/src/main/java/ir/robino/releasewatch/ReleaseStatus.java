package ir.robino.releasewatch;

final class ReleaseStatus {
    enum Kind { WAITING, ERROR, NONE, NO_APK, UNKNOWN, CURRENT, OLDER, NEWER }
    final Kind kind;
    final boolean files,newer;
    ReleaseStatus(Kind k,boolean f,boolean n){kind=k;files=f;newer=n;}
    static ReleaseStatus resolve(String tag,String installed,boolean checked,boolean hasApk,int matching,String error){
        boolean files=!tag.isEmpty()&&matching>0;
        if(!error.isEmpty())return new ReleaseStatus(Kind.ERROR,files,false);
        if(tag.isEmpty())return new ReleaseStatus(checked?Kind.NONE:Kind.WAITING,false,false);
        Integer cmp=Rules.releaseCompare(tag,installed);
        boolean newer=cmp!=null&&cmp>0;
        if(!hasApk&&!files)return new ReleaseStatus(Kind.NO_APK,false,newer);
        return new ReleaseStatus(cmp==null?Kind.UNKNOWN:newer?Kind.NEWER:cmp==0?Kind.CURRENT:Kind.OLDER,files,newer);
    }
    boolean isUpdate(){return files&&newer;}
    enum Tone { UPDATE, CURRENT, OLDER, ATTENTION, ERROR, NEUTRAL }
    Tone tone(){
        if(kind==Kind.ERROR)return Tone.ERROR;
        if(isUpdate())return Tone.UPDATE;
        if(newer||kind==Kind.NO_APK||kind==Kind.UNKNOWN)return Tone.ATTENTION;
        if(kind==Kind.CURRENT)return Tone.CURRENT;
        if(kind==Kind.OLDER)return Tone.OLDER;
        return Tone.NEUTRAL;
    }
}
