package ir.robino.releasewatch;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/** Only completed app-private APKs, exposed to the system installer via an explicit read grant. */
public final class ApkDownloadProvider extends ContentProvider {
    static final String APK_MIME = "application/vnd.android.package-archive";

    static File directory(Context context) {
        return new File(context.getCacheDir(), "verified-downloads");
    }

    static Uri uri(Context context, String name) {
        return new Uri.Builder().scheme("content")
                .authority(context.getPackageName() + ".downloads")
                .appendPath(name).build();
    }

    @Override public boolean onCreate() { return true; }

    private File resolve(Uri uri) {
        Context context = getContext();
        if (context == null || uri == null
                || !"content".equals(uri.getScheme())
                || !(context.getPackageName() + ".downloads").equals(uri.getAuthority())
                || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Invalid APK URI");
        }
        List<String> paths = uri.getPathSegments();
        if (paths.size() != 1 || !ApkTransferPolicy.validCacheEntry(paths.get(0), uri.getEncodedPath())) {
            throw new IllegalArgumentException("Invalid APK path");
        }
        return new File(directory(context), paths.get(0));
    }

    @Override public String getType(Uri uri) {
        resolve(uri);
        return APK_MIME;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                                  String sortOrder) {
        File file = resolve(uri);
        String[] columns = projection != null ? projection : new String[] {
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE
        };
        MatrixCursor result = new MatrixCursor(columns, 1);
        if (file.isFile()) {
            MatrixCursor.RowBuilder row = result.newRow();
            for (String column : columns) {
                if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add("ReleaseWatch-download.apk");
                else if (OpenableColumns.SIZE.equals(column)) row.add(file.length());
                else row.add(null);
            }
        }
        return result;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Read-only APK access");
        File file = resolve(uri);
        if (!file.isFile()) throw new FileNotFoundException("APK is no longer available");
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only APK access");
    }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only APK access");
    }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only APK access");
    }
}
