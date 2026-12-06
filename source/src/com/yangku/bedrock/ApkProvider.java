package com.yangku.bedrock;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 只为一个用途存在：把缓存里按版本命名的更新包（upd-<版本>.apk）以 content:// 交给系统安装器。
 * 必须是独立顶层类——清单里 android:name=".ApkProvider" 只能解析顶层类。
 * 文件名必须从 URI 末段取：缓存里的包是按版本命名的，写死成某个固定名字会 FileNotFound。
 */
public class ApkProvider extends ContentProvider {

    public boolean onCreate() { return true; }

    public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }

    public String getType(Uri u) { return "application/vnd.android.package-archive"; }

    public Uri insert(Uri u, ContentValues v) { return null; }

    public int delete(Uri u, String s, String[] a) { return 0; }

    public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }

    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        String name = u.getLastPathSegment();
        if (name == null || !name.endsWith(".apk") || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("bad uri " + u);
        }
        File f = new File(getContext().getCacheDir(), name);
        if (!f.exists()) throw new FileNotFoundException(name + " not found");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
