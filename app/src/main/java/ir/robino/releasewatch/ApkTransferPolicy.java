package ir.robino.releasewatch;

import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class ApkTransferPolicy {
    static final long MAX_BYTES = 512L * 1024L * 1024L;
    static final int MAX_REDIRECTS = 5;
    private static final Set<String> CDN = new HashSet<>(Arrays.asList(
            "release-assets.githubusercontent.com", "objects.githubusercontent.com",
            "github-releases.githubusercontent.com"));

    private static final Pattern CACHE_FILENAME =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.apk");

    enum InstalledCheck { MATCH, DIFFERENT_SIGNER, DOWNGRADE }

    private ApkTransferPolicy() {}

    static URI redirect(URI origin, URI previous, String location) {
        if (location == null || location.length() > 8192) return null;
        try {
            URI next = previous.resolve(location);
            if (!"https".equalsIgnoreCase(next.getScheme()) || next.getHost() == null
                    || next.getPort() != -1 || next.getUserInfo() != null
                    || next.getFragment() != null) return null;
            String host = next.getHost().toLowerCase(Locale.ROOT);
            if ("github.com".equals(host)) {
                return origin.equals(next) ? next : null;
            }
            return CDN.contains(host) ? next : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static boolean redirectCode(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    static boolean sizeAllowed(long expected, long advertised) {
        return expected <= MAX_BYTES && advertised <= MAX_BYTES && advertised != 0
                && !(expected > 0 && advertised > 0 && expected != advertised);
    }

    static boolean completeSize(long expected, long advertised, long actual) {
        return actual > 0 && actual <= MAX_BYTES
                && (expected <= 0 || expected == actual)
                && (advertised < 0 || advertised == actual);
    }

    static boolean linkedPackageAllowed(String expected, String candidate) {
        return candidate != null && !candidate.isEmpty()
                && (expected == null || expected.isEmpty() || expected.equals(candidate));
    }

    static InstalledCheck compareInstalled(Set<?> candidateSigners, long candidateVersion,
                                           Set<?> installedSigners, long installedVersion) {
        if (installedSigners.isEmpty() || candidateSigners.isEmpty()
                || !installedSigners.equals(candidateSigners)) {
            return InstalledCheck.DIFFERENT_SIGNER;
        }
        return candidateVersion < installedVersion ? InstalledCheck.DOWNGRADE : InstalledCheck.MATCH;
    }

    static boolean validCacheEntry(String basename, String rawPath) {
        return basename != null && CACHE_FILENAME.matcher(basename).matches()
                && ("/" + basename).equals(rawPath);
    }
}
