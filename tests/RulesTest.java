package ir.robino.releasewatch;
import java.util.Objects;
public class RulesTest {
  static int count;
  static void eq(Object expected,Object actual){
    count++;
    if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
  }
  public static void main(String[] args) {
    eq("imranr98/obtainium", Rules.repo("https://github.com/ImranR98/Obtainium/releases/latest"));
    eq("owner/repo", Rules.repo("Owner/repo.git"));
    eq("owner/repo", Rules.repo("github.com/Owner/repo/"));
    eq("owner/a.b-c_", Rules.repo("https://github.com/owner/a.b-c_?hello=world"));
    eq(null,Rules.repo("https://github.com.evil.example/o/r"));
    eq(null,Rules.repo("https://github.com@evil.example/o/r"));
    eq(null,Rules.repo("https://evil@github.com/o/r"));
    eq(null,Rules.repo("http://github.com/o/r"));
    eq(null,Rules.repo("https://github.com/o/%2e%2e"));
    eq(null,Rules.repo("https://github.com/o/.."));
    eq(null,Rules.repo("https://github.com:443/o/r"));
    eq(null,Rules.repo(""));
    eq(1,Rules.compare("v1.10.0","1.9.9"));
    eq(0,Rules.compare("v1.2","1.2.0"));
    eq(-1,Rules.compare("v1.2","1.2.1"));
    eq(0,Rules.compare("  V7.2 ","7.2"));
    eq(null,Rules.compare("release-26.4","25.3"));
    eq(null,Rules.compare("2.0","2.0-beta"));
    eq(null,Rules.compare("1.2",""));
    eq(0,Rules.compare("build_123","build_123"));
    eq(1,Rules.compare("99999999999999999999","99999999999999999998"));
    System.out.println(count+" checks passed");
  }
}
