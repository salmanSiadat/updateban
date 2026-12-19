package ir.robino.releasewatch;

import java.net.URI;
import java.math.BigInteger;
import java.util.Locale;

final class Rules {
    static String repo(String raw) {
        try {
            String s = raw.trim();
            if (!s.contains("://"))
                s = "https://"+(s.startsWith("github.com/") ? s : "github.com/"+s);
            URI u = URI.create(s);
            if (!"https".equalsIgnoreCase(u.getScheme()) || !"github.com".equalsIgnoreCase(u.getHost())
                || u.getUserInfo()!=null || u.getPort()!=-1) return null;
            String[] p = u.getRawPath().split("/", -1);
            if (p.length<3 || !p[1].matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}")) return null;
            String name = p[2].replaceFirst("\\.git$", "");
            if (!name.matches("[A-Za-z0-9_.-]{1,100}") || name.equals(".") || name.equals("..")) return null;
            return (p[1]+"/"+name).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException ex) { return null; }
    }

    // Returns null when unequal versions use a naming convention we cannot order safely.
    static Integer compare(String remote, String local) {
        String a = remote.trim().replaceFirst("^[vV](?=[0-9])", "");
        String b = local.trim().replaceFirst("^[vV](?=[0-9])", "");
        if (a.isEmpty() || b.isEmpty()) return null;
        if (a.equals(b)) return 0;
        String pat = "[0-9]{1,20}(\\.[0-9]{1,20}){0,7}";
        if (!a.matches(pat) || !b.matches(pat)) return null;
        String[] x = a.split("\\."), y = b.split("\\.");
        for(int i=0;i<Math.max(x.length,y.length);i++){
            int c = new BigInteger(i<x.length?x[i]:"0").compareTo(new BigInteger(i<y.length?y[i]:"0"));
            if(c!=0) return c;
        }
        return 0;
    }
    // Recognize strict numeric triplets with optional SemVer pre-release labels; keep unknown tags incomparable.
    static Integer releaseCompare(String remote,String local){
        Integer plain=compare(remote,local);
        if(plain!=null)return plain;
        java.util.regex.Pattern p=java.util.regex.Pattern.compile(
            "[vV]?((?:0|[1-9][0-9]{0,19})(?:\\.(?:0|[1-9][0-9]{0,19})){2})(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?");
        java.util.regex.Matcher a=p.matcher(remote.trim()),b=p.matcher(local.trim());
        if(!a.matches()||!b.matches())return null;
        int base=compare(a.group(1),b.group(1));
        if(base!=0)return base;
        String suffixA=a.group(2),suffixB=b.group(2);
        // Stable outranks pre-release with the same core version.
        if(suffixA==null&&suffixB!=null)return 1;
        if(suffixA!=null&&suffixB==null)return -1;
        String[] x=suffixA.split("\\."),y=suffixB.split("\\.");
        for(int i=0;i<Math.min(x.length,y.length);i++){
            if(x[i].equals(y[i]))continue;
            boolean xn=x[i].matches("[0-9]+"),yn=y[i].matches("[0-9]+");
            if(xn&&yn){
                int c=new BigInteger(x[i]).compareTo(new BigInteger(y[i]));if(c!=0)return c;
            }else if(xn!=yn)return xn?-1:1;
            else return Integer.signum(x[i].compareTo(y[i]));
        }
        return Integer.compare(x.length,y.length);
    }
}

