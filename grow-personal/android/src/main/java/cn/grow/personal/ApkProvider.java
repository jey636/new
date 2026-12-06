package cn.grow.personal;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Pure-SDK read-only ContentProvider serving only the downloaded self-update APK
 * (content://cn.grow.personal.apk/grow-android.apk) for Android system PackageInstaller.
 */
public class ApkProvider extends ContentProvider {
    static final String AUTHORITY = "cn.grow.personal.apk";
    static final String APK_NAME = "grow-android.apk";
    static final String MIME_APK = "application/vnd.android.package-archive";

    static File apkFile(Context c) {
        File dir = new File(c.getCacheDir(), "updates");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, APK_NAME);
    }

    static Uri apkUri() {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(APK_NAME).build();
    }

    private File resolveApk(Uri uri) throws FileNotFoundException {
        if (uri == null || !("/" + APK_NAME).equals(uri.getPath())) {
            throw new FileNotFoundException("Unsupported update URI");
        }
        Context ctx = getContext();
        if (ctx == null) throw new FileNotFoundException("Context unavailable");
        File f = apkFile(ctx);
        if (!f.exists() || !f.isFile()) throw new FileNotFoundException("APK not downloaded");
        return f;
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) {
        return (uri != null && ("/" + APK_NAME).equals(uri.getPath())) ? MIME_APK : null;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("Read-only provider");
        return ParcelFileDescriptor.open(resolveApk(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String sel, String[] selArgs, String sort) {
        try {
            File f = resolveApk(uri);
            String[] cols = (projection != null && projection.length > 0)
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            MatrixCursor mc = new MatrixCursor(cols, 1);
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = APK_NAME;
                else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
                else row[i] = null;
            }
            mc.addRow(row);
            return mc;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String sel, String[] selArgs) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String sel, String[] selArgs) { throw new UnsupportedOperationException(); }
}
