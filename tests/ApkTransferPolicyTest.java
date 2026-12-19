package ir.robino.releasewatch;

import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class ApkTransferPolicyTest {
    private static int count;
    private static void test(boolean condition) {
        ++count;
        if(!condition) throw new AssertionError("case " + count);
    }
    public static void main(String[] args) {
        URI origin = URI.create("https://github.com/project/android/releases/download/v1.0/app-universal.apk");
        for (String host : new String[] {"release-assets.githubusercontent.com", "objects.githubusercontent.com",
                 "github-releases.githubusercontent.com"}) {
            URI signed = URI.create("https://" + host + "/asset?token=synthetic");
            test(signed.equals(ApkTransferPolicy.redirect(origin, origin, signed.toString())));
        }
        URI cdn = URI.create("https://release-assets.githubusercontent.com/asset?token=synthetic");
        test(origin.equals(ApkTransferPolicy.redirect(origin, cdn, origin.toString())));
        test(URI.create("https://release-assets.githubusercontent.com/path.apk").equals(
                ApkTransferPolicy.redirect(origin, cdn, "/path.apk")));
        for (String rejected : new String[] {
                "http://objects.githubusercontent.com/asset", "https://objects.githubusercontent.com:443/asset",
                "https://release-assets.githubusercontent.com.example.test/a",
                "https://release-assets.githubusercontent.com@outside.example/a",
                "https://id@release-assets.githubusercontent.com/a", 
                "https://release-assets.githubusercontent.com/a#f", "https://github.com/?q=test",
                "https://github.com/different/project/releases/download/v1.0/app-universal.apk",
                "data:text/html,test", "file:///test.apk", "http://127.0.0.1/test.apk", "https://[::1]/test.apk",
                "", "%%"
        }) {
            URI from = rejected.isEmpty() ? origin : cdn;
            test(ApkTransferPolicy.redirect(origin, from, rejected) == null);
        }
        test(ApkTransferPolicy.redirect(origin, origin, null) == null);
        for (int c : new int[] {301, 302, 303, 307, 308}) test(ApkTransferPolicy.redirectCode(c));
        for (int c : new int[] {200, 201, 304, 400, 500}) test(!ApkTransferPolicy.redirectCode(c));
        long max = ApkTransferPolicy.MAX_BYTES;
        test(ApkTransferPolicy.sizeAllowed(128, 128));
        test(ApkTransferPolicy.sizeAllowed(128, -1));
        test(ApkTransferPolicy.sizeAllowed(0, -1));
        test(!ApkTransferPolicy.sizeAllowed(128, 127));
        test(!ApkTransferPolicy.sizeAllowed(max + 1, -1));
        test(!ApkTransferPolicy.sizeAllowed(0, max + 1));
        test(!ApkTransferPolicy.sizeAllowed(0, 0));
        test(ApkTransferPolicy.completeSize(128, 128, 128));
        test(ApkTransferPolicy.completeSize(0, -1, 128));
        test(!ApkTransferPolicy.completeSize(128, -1, 127));
        test(!ApkTransferPolicy.completeSize(0, 128, 127));
        test(!ApkTransferPolicy.completeSize(0, -1, 0));
        test(!ApkTransferPolicy.completeSize(0, -1, max + 1));
        test(ApkTransferPolicy.linkedPackageAllowed("test.example", "test.example"));
        test(ApkTransferPolicy.linkedPackageAllowed(null, "test.example"));
        test(!ApkTransferPolicy.linkedPackageAllowed("test.example", "new.example"));
        test(!ApkTransferPolicy.linkedPackageAllowed("test.example", "Test.example"));
        test(!ApkTransferPolicy.linkedPackageAllowed("", ""));
        test(!ApkTransferPolicy.linkedPackageAllowed("", null));

        String file = "5b2a1cf0-36df-4c9f-bf43-a0917a010010.apk";
        test(ApkTransferPolicy.validCacheEntry(file, "/" + file));
        test(!ApkTransferPolicy.validCacheEntry(file, file));
        test(!ApkTransferPolicy.validCacheEntry(file, "/subdir/" + file));
        test(!ApkTransferPolicy.validCacheEntry(file, "/../" + file));
        test(!ApkTransferPolicy.validCacheEntry(file, "/" + file.replace(".", "%2E")));
        test(!ApkTransferPolicy.validCacheEntry(file, "/" + file + "/"));
        test(!ApkTransferPolicy.validCacheEntry(file + ".part", "/" + file + ".part"));
        test(!ApkTransferPolicy.validCacheEntry("other.apk", "/other.apk"));
        test(!ApkTransferPolicy.validCacheEntry(null, "/" + file));
        test(!ApkTransferPolicy.validCacheEntry(file, null));

        Set<String> ab = new LinkedHashSet<>(Arrays.asList("signer-a", "signer-b"));
        Set<String> ba = new LinkedHashSet<>(Arrays.asList("signer-b", "signer-a"));
        Set<String> a = Collections.singleton("signer-a");
        Set<String> empty = Collections.emptySet();
        test(ApkTransferPolicy.compareInstalled(ab, 8, ba, 7) == ApkTransferPolicy.InstalledCheck.MATCH);
        test(ApkTransferPolicy.compareInstalled(ab, 7, ba, 7) == ApkTransferPolicy.InstalledCheck.MATCH);
        test(ApkTransferPolicy.compareInstalled(ab, 6, ba, 7) == ApkTransferPolicy.InstalledCheck.DOWNGRADE);
        test(ApkTransferPolicy.compareInstalled(ab, 9L << 32, ba, 8L << 32) == ApkTransferPolicy.InstalledCheck.MATCH);
        test(ApkTransferPolicy.compareInstalled(a, 8, ba, 7) == ApkTransferPolicy.InstalledCheck.DIFFERENT_SIGNER);
        test(ApkTransferPolicy.compareInstalled(ab, 8, a, 7) == ApkTransferPolicy.InstalledCheck.DIFFERENT_SIGNER);
        test(ApkTransferPolicy.compareInstalled(empty, 8, ba, 7) == ApkTransferPolicy.InstalledCheck.DIFFERENT_SIGNER);
        test(ApkTransferPolicy.compareInstalled(ab, 8, empty, 7) == ApkTransferPolicy.InstalledCheck.DIFFERENT_SIGNER);
        test(ApkTransferPolicy.compareInstalled(empty, 8, empty, 7) == ApkTransferPolicy.InstalledCheck.DIFFERENT_SIGNER);
        System.out.println("Transfer checks passed: " + count);
    }
}
