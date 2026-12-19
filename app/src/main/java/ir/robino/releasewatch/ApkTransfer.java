package ir.robino.releasewatch;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.HttpsURLConnection;

/** Downloads only a user-selected release asset; Android remains the installer and trust authority. */
final class ApkTransfer {
    interface Listener {
        void onProgress(long received, long total);
        void onReady(Ready ready);
        void onError(String message);
        void onCancelled();
    }

    static final class Ready {
        private final File file;
        final String packageName, versionName;
        final long versionCode, size;
        final boolean verifiedAgainstInstalled;

        private Ready(File file, PackageInfo apk, long size, boolean matched) {
            this.file = file;
            packageName = apk.packageName;
            versionName = apk.versionName == null ? "" : apk.versionName;
            versionCode = versionCode(apk);
            this.size = size;
            verifiedAgainstInstalled = matched;
        }
    }

    static final class Job {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private Thread thread;
        private volatile HttpsURLConnection connection;

        void cancel() {
            if (!cancelled.compareAndSet(false, true)) return;
            if (thread != null) thread.interrupt();
            HttpsURLConnection active = connection;
            if (active != null) {
                Thread close = new Thread(active::disconnect, "releasewatch-apk-cancel");
                close.setDaemon(true);
                close.start();
            }
        }
    }

    private static final class TransferException extends IOException {
        private static final long serialVersionUID = 1L;
        final int message;
        final Object[] args;
        TransferException(int message, Object... args) {
            this.message = message;
            this.args = args;
        }
    }

    private static final long MAX_AGE_MS = 24L * 60L * 60L * 1000L;
    private static final int TIMEOUT_MS = 15000;
    private static final long CACHE_BUDGET = ApkTransferPolicy.MAX_BYTES * 2L;
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ApkTransfer() {}

    static Job start(Context context, String repo, String tag, ApkAssets.Choice choice,
                     String expectedPackage, Listener listener) {
        Context app = context.getApplicationContext();
        Job job = new Job();
        job.thread = new Thread(() -> perform(app, job, repo, tag, choice, expectedPackage, listener),
                "releasewatch-apk");
        job.thread.setDaemon(true);
        job.thread.start();
        return job;
    }

    private static void perform(Context context, Job job, String repo, String tag, ApkAssets.Choice choice,
                                String expectedPackage, Listener listener) {
        File part = null, completed = null;
        Ready ready = null;
        TransferException error = null;
        boolean ownsSlot = false;
        try {
            checkCancelled(job);
            ownsSlot = ACTIVE.compareAndSet(false, true);
            if (!ownsSlot) throw new TransferException(R.string.l10n_secondary_apk_active);
            if (choice == null || !ApkAssets.official(choice.url, repo, tag, choice.name)
                    || ApkAssets.abi(choice.name).isEmpty()) {
                throw new TransferException(R.string.l10n_secondary_apk_origin);
            }
            if (choice.bytes > ApkTransferPolicy.MAX_BYTES) {
                throw new TransferException(R.string.l10n_secondary_apk_max_size);
            }
            File folder = ApkDownloadProvider.directory(context);
            if (!folder.mkdirs() && !folder.isDirectory()) {
                throw new TransferException(R.string.l10n_secondary_apk_storage_unavailable);
            }
            long space = remainingCacheBudget(folder);
            if (space <= 0 || choice.bytes > space) {
                throw new TransferException(R.string.l10n_secondary_apk_storage_insufficient);
            }
            String base = UUID.randomUUID().toString();
            part = new File(folder, base + ".part");
            if (!part.createNewFile()) throw new IOException("Private path collision");
            long bytes = stream(job, URI.create(choice.url), choice.bytes, space, part, listener);
            checkCancelled(job);
            completed = new File(folder, base + ".apk");
            if (!part.renameTo(completed)) throw new IOException("Cannot finalize private APK");
            part = null;
            ready = inspect(context, completed, bytes, expectedPackage);
        } catch (TransferException ex) {
            error = ex;
        } catch (IOException | RuntimeException ex) {
            error = new TransferException(R.string.l10n_secondary_apk_interrupted);
        } finally {
            if (part != null) part.delete();
            if (ready == null && completed != null) completed.delete();
            if (ownsSlot) ACTIVE.set(false);
        }
        final Ready result = ready;
        final TransferException reason = error;
        MAIN.post(() -> {
            if (job.cancelled.get()) {
                discard(result);
                listener.onCancelled();
            } else if (result != null) {
                listener.onReady(result);
            } else {
                Context localized=I18n.context(context);
                listener.onError(reason == null ? localized.getString(R.string.l10n_secondary_apk_failed)
                        : localized.getString(reason.message, reason.args));
            }
        });
    }

    private static long stream(Job job, URI origin, long expected, long budget, File output, Listener listener)
            throws IOException {
        URI current = origin;
        for (int i = 0; i <= ApkTransferPolicy.MAX_REDIRECTS; i++) {
            checkCancelled(job);
            HttpsURLConnection http = (HttpsURLConnection) current.toURL().openConnection();
            try {
                job.connection = http;
                checkCancelled(job);
                http.setInstanceFollowRedirects(false);
                http.setConnectTimeout(TIMEOUT_MS);
                http.setReadTimeout(TIMEOUT_MS);
                http.setUseCaches(false);
                http.setRequestProperty("Accept-Encoding", "identity");
                int code = http.getResponseCode();
                if (ApkTransferPolicy.redirectCode(code)) {
                    URI target = ApkTransferPolicy.redirect(origin, current, http.getHeaderField("Location"));
                    if (target == null || i == ApkTransferPolicy.MAX_REDIRECTS) {
                        throw new TransferException(R.string.l10n_secondary_apk_redirect);
                    }
                    current = target;
                    continue;
                }
                if (code != 200) throw new TransferException(R.string.l10n_secondary_apk_http, code);
                String encoding = http.getHeaderField("Content-Encoding");
                if (encoding != null && !"identity".equalsIgnoreCase(encoding)) {
                    throw new TransferException(R.string.l10n_secondary_apk_format);
                }
                long advertised = http.getContentLengthLong();
                if (advertised > budget || !ApkTransferPolicy.sizeAllowed(expected, advertised)) {
                    throw new TransferException(R.string.l10n_secondary_apk_size_mismatch);
                }
                long total = advertised > 0 ? advertised : expected > 0 ? expected : -1;
                report(job, listener, 0, total);
                long received = 0, nextReport = 0;
                try (InputStream input = http.getInputStream();
                     FileOutputStream file = new FileOutputStream(output)) {
                    byte[] buffer = new byte[32768];
                    for (int count; (count = input.read(buffer)) != -1;) {
                        checkCancelled(job);
                        received += count;
                        if (received > budget || received > ApkTransferPolicy.MAX_BYTES
                                || (total > 0 && received > total)) {
                            throw new TransferException(R.string.l10n_secondary_apk_size_limit);
                        }
                        file.write(buffer, 0, count);
                        long now = SystemClock.elapsedRealtime();
                        if (now >= nextReport) {
                            report(job, listener, received, total);
                            nextReport = now + 200;
                        }
                    }
                    if (!ApkTransferPolicy.completeSize(expected, advertised, received)) {
                        throw new TransferException(R.string.l10n_secondary_apk_incomplete);
                    }
                    file.getFD().sync();
                }
                report(job, listener, received, total);
                return received;
            } finally {
                job.connection = null;
                http.disconnect();
            }
        }
        throw new IOException("Redirect limit");
    }

    private static void report(Job job, Listener listener, long received, long total) {
        MAIN.post(() -> {
            if (!job.cancelled.get()) listener.onProgress(received, total);
        });
    }

    private static void checkCancelled(Job job) throws IOException {
        if (job.cancelled.get()) throw new IOException("Cancelled");
    }

    @SuppressWarnings("deprecation") // API 26–27 must use the legacy signature and version APIs.
    private static Ready inspect(Context context, File completed, long bytes, String expectedPackage)
            throws TransferException {
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        PackageInfo apk = pm.getPackageArchiveInfo(completed.getAbsolutePath(), flags);
        if (apk == null || apk.packageName == null || apk.packageName.isEmpty()
                || apk.applicationInfo == null || currentSigners(apk).isEmpty()) {
            throw new TransferException(R.string.l10n_secondary_apk_unrecognized);
        }
        if (apk.packageName.equals(context.getPackageName())) {
            throw new TransferException(R.string.l10n_secondary_apk_self_update);
        }
        if (!ApkTransferPolicy.linkedPackageAllowed(expectedPackage, apk.packageName)) {
            throw new TransferException(R.string.l10n_secondary_apk_package_mismatch);
        }
        if (apk.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT) {
            throw new TransferException(R.string.l10n_secondary_apk_min_sdk);
        }
        if ((apk.applicationInfo.flags & ApplicationInfo.FLAG_TEST_ONLY) != 0
                || (apk.splitNames != null && apk.splitNames.length > 0)) {
            throw new TransferException(R.string.l10n_secondary_apk_not_standalone);
        }
        boolean matched = false;
        try {
            PackageInfo installed = pm.getPackageInfo(apk.packageName, flags);
            ApkTransferPolicy.InstalledCheck result = ApkTransferPolicy.compareInstalled(
                    currentSigners(apk), versionCode(apk), currentSigners(installed), versionCode(installed));
            if (result == ApkTransferPolicy.InstalledCheck.DIFFERENT_SIGNER) {
                throw new TransferException(R.string.l10n_secondary_apk_signature_mismatch);
            }
            if (result == ApkTransferPolicy.InstalledCheck.DOWNGRADE) {
                throw new TransferException(R.string.l10n_secondary_apk_downgrade);
            }
            matched = result == ApkTransferPolicy.InstalledCheck.MATCH;
        } catch (PackageManager.NameNotFoundException ignored) {
            // Android may not expose every installed app. No match is claimed in this case.
        }
        return new Ready(completed, apk, bytes, matched);
    }

    @SuppressWarnings("deprecation")
    private static Set<Signature> currentSigners(PackageInfo info) {
        Signature[] values = Build.VERSION.SDK_INT >= 28
                ? (info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners())
                : info.signatures;
        return values == null ? new HashSet<>() : new HashSet<>(Arrays.asList(values));
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    private static long remainingCacheBudget(File folder) {
        long cutoff = System.currentTimeMillis() - MAX_AGE_MS;
        long remaining = CACHE_BUDGET;
        File[] files = folder.listFiles();
        if (files == null) return 0;
        for (File file : files) {
            if (!file.isFile()) continue;
            if (file.lastModified() < cutoff && file.delete()) continue;
            remaining = Math.max(0, remaining - file.length());
        }
        // Keep at least a little disk space available for other apps and Android itself.
        return Math.min(remaining, Math.max(0, folder.getUsableSpace() - 32L * 1024L * 1024L));
    }

    /** Must be called from a fresh user action. No install request is made on download completion. */
    @SuppressWarnings("deprecation")
    static boolean launchInstaller(Activity activity, Ready ready) {
        if (ready == null || !ready.file.isFile() || ready.file.length() != ready.size) {
            throw new IllegalStateException("Downloaded APK no longer available");
        }
        PackageManager pm = activity.getPackageManager();
        if (!pm.canRequestPackageInstalls()) {
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            return false;
        }
        Uri uri = ApkDownloadProvider.uri(activity, ready.file.getName());
        Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(uri, ApkDownloadProvider.APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        install.setClipData(ClipData.newRawUri("APK", uri));
        ResolveInfo systemInstaller = pm.resolveActivity(install,
                PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY);
        if (systemInstaller == null || systemInstaller.activityInfo == null) {
            throw new ActivityNotFoundException("No Android system installer");
        }
        install.setClassName(systemInstaller.activityInfo.packageName, systemInstaller.activityInfo.name);
        activity.startActivity(install);
        return true;
    }

    static void discard(Ready ready) {
        if (ready != null) ready.file.delete();
    }
}
