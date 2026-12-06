package com.yangku.bedrock;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 分享用临时文件 Provider：把缓存目录里的产物以 content:// 交给系统分享面板。
 * 与 {@link ApkProvider}（只服务 APK 安装）错开 authorities，互不影响。
 * 文件名必须从 URI 末段取，并拦截路径穿越；只允许读缓存目录下的文件。
 */
public class ShareProvider extends ContentProvider {

    public boolean onCreate() { return true; }

    public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }

    public String getType(Uri u) {
        return mimeOf(u.getLastPathSegment());
    }

    public Uri insert(Uri u, ContentValues v) { return null; }
    public int delete(Uri u, String s, String[] a) { return 0; }
    public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }

    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        String name = u.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("bad uri " + u);
        }
        File f = new File(getContext().getCacheDir(), name);
        if (!f.exists()) throw new FileNotFoundException(name + " not found");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private String mimeOf(String name) {
        if (name == null) return "application/octet-stream";
        String n = name.toLowerCase();
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".zip") || n.endsWith(".mcpack") || n.endsWith(".mcaddon") || n.endsWith(".mcworld")) return "application/zip";
        if (n.endsWith(".json") || n.endsWith(".geo.json")) return "application/json";
        if (n.endsWith(".txt") || n.endsWith(".lang") || n.endsWith(".csv")) return "text/plain";
        return "application/octet-stream";
    }
}
