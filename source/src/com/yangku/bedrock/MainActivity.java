package com.yangku.bedrock;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Base64;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.ByteArrayOutputStream;

import org.json.JSONObject;

/**
 * 基岩工坊 · 单文件网页的外壳
 * 页面在 assets/app.html，全部逻辑仍在前端跑，这里只负责：
 * 1) WebView 承载页面；2) JS 桥把产物写到「下载」目录；3) 文件选择器；
 * 4) 应用内更新：读线上 meta 比版本 → 原生弹窗 → 下载 → 校验 → 拉起系统安装器。
 */
public class MainActivity extends Activity {

    /** 升级检查地址：线上页面里的 app-version / app-apk / app-notes 三行 meta 就是开关 */
    private static final String UPDATE_URL = "https://4mnvj6cd3cr5x.doubao.link/app/app_17kdawt8mf7";

    /** 在线机翻代理地址：部署百度翻译代理（Worker/云函数）后回填；留空则机翻补漏不可用。百度 AppID/密钥只在代理侧，APK 不含。 */
    private static final String TRANSLATE_URL = "https://1552695934-38g32zulti.ap-shanghai.tencentscf.com";

    /** 内部版本号：2.9.54 → 20954（主×10000+次×100+修订），与清单 versionCode 是两套号码 */
    private static final int VERSION_CODE = 20954;
    private static final String VERSION_NAME = "2.9.54";

    private WebView web;
    private FrameLayout rootCtl;
    private View banner;
    private String pendingVer;
    private volatile boolean updChecked = false;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int REQ_FILE = 1001;
    private static final int REQ_PERM = 1002;
    private static final int REQ_SAVE_AS = 1003;
    private String pendingName;
    private byte[] pendingData;
    private String pendingSaveAsName;
    private byte[] pendingSaveAsData;
    private String pendingSaveAsCb;
    private volatile boolean webCanBack = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        w.setFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS, WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        if (Build.VERSION.SDK_INT >= 21) {
            w.setStatusBarColor(0xFF120E1A);
            w.setNavigationBarColor(0xFF120E1A);
        }

        web = new WebView(this);
        web.setBackgroundColor(0xFF0F0B17);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(false);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setTextZoom(100);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= 16) {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        }
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }

        web.addJavascriptInterface(new Bridge(), "BedrockApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (u != null && "appassets.local".equals(u.getHost())) {
                    try {
                        InputStream is = getAssets().open("app.html");
                        return new WebResourceResponse("text/html", "UTF-8", is);
                    } catch (Exception e) {
                        return null;
                    }
                }
                return null;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                if (req != null && req.isForMainFrame()) {
                    String u = req.getUrl() == null ? "" : req.getUrl().toString();
                    if (u.startsWith("https://appassets.local")) {
                        view.loadUrl("file:///android_asset/app.html");
                    }
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return handleUrl(req.getUrl().toString());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    if (params != null && params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    startActivityForResult(Intent.createChooser(i, "选择文件"), REQ_FILE);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
            }
        });

        // 根容器：页面 + 原生更新卡片叠在同一层，卡片不受网页重绘影响
        rootCtl = new FrameLayout(this);
        rootCtl.addView(web, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(rootCtl);

        web.loadUrl("https://appassets.local/app.html");

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            public void run() { checkUpdate(false); }
        }, 1600);
    }

    /** 检查更新：manual=true 时给出明确回执，自动检查只在有新版时弹窗 */
    private void checkUpdate(final boolean manual) {
        if (manual) toast("正在检查更新…");
        else if (updChecked) return;
        updChecked = true;

        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable watchdog = new Runnable() {
            public void run() { toast("检查更新超时，请确认网络后重试"); }
        };
        if (manual) h.postDelayed(watchdog, 12000);

        new Thread(new Runnable() {
            public void run() {
                HttpURLConnection conn = null;
                try {
                    URL u = new URL(UPDATE_URL);
                    conn = (HttpURLConnection) u.openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setUseCaches(false);
                    conn.setRequestProperty("Cache-Control", "no-cache, no-store");
                    conn.setRequestProperty("User-Agent", "BedrockStudio/" + VERSION_CODE);
                    int code = conn.getResponseCode();
                    if (code != 200) {
                        if (manual) toast("检查更新失败 HTTP " + code);
                        return;
                    }
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    InputStream in = conn.getInputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    String body = bo.toString("UTF-8");

                    String ver, apk, notes;
                    String t = body.trim();
                    if (t.startsWith("{")) {
                        JSONObject j = new JSONObject(t);
                        ver = j.optString("versionName", "");
                        apk = j.optString("apkUrl", "");
                        notes = j.optString("notes", "");
                    } else {
                        ver = meta(body, "app-version");
                        apk = meta(body, "app-apk");
                        notes = meta(body, "app-notes");
                    }
                    h.removeCallbacks(watchdog);

                    if (ver.length() == 0) {
                        if (manual) toast("线上没有版本信息");
                        return;
                    }
                    if (parseVer(ver) <= VERSION_CODE) {
                        if (manual) toast("已是最新版本 " + VERSION_NAME);
                        return;
                    }
                    final String fVer = ver, fApk = apk, fNotes = notes;
                    if (manual) toast("发现新版本 " + fVer);
                    runOnUiThread(new Runnable() {
                        public void run() { showUpdateBar(fVer, fNotes, fApk); }
                    });
                } catch (Exception e) {
                    if (manual) toast("检查更新失败：" + e.getMessage());
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        }).start();
    }

    /** 从 HTML 里取 <meta name="x" content="y">，name / content 顺序都兼容 */
    private String meta(String html, String key) {
        try {
            java.util.regex.Pattern p1 = java.util.regex.Pattern.compile(
                "<meta[^>]*name=[\"']" + key + "[\"'][^>]*content=[\"']([^\"']*)", java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher m1 = p1.matcher(html);
            if (m1.find()) return m1.group(1).trim();
            java.util.regex.Pattern p2 = java.util.regex.Pattern.compile(
                "<meta[^>]*content=[\"']([^\"']*)[\"'][^>]*name=[\"']" + key + "[\"']", java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher m2 = p2.matcher(html);
            if (m2.find()) return m2.group(1).trim();
        } catch (Exception ignored) {
        }
        return "";
    }

    /** "2.10.3" → 21003；解析失败返回 0 */
    private int parseVer(String v) {
        try {
            String[] p = v.trim().split("\\.");
            int a = p.length > 0 ? Integer.parseInt(p[0].replaceAll("\\D", "0")) : 0;
            int b = p.length > 1 ? Integer.parseInt(p[1].replaceAll("\\D", "0")) : 0;
            int c = p.length > 2 ? Integer.parseInt(p[2].replaceAll("\\D", "0")) : 0;
            return a * 10000 + b * 100 + c;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 原生更新卡片：半透明遮罩 + 居中卡片。
     * 内容顺序：发现新版本 → 版本号 → 更新内容 → 致谢 → 两个按钮。
     */
    private void showUpdateBar(final String ver, final String notes, final String apkUrl) {
        if (rootCtl == null || banner != null) return;
        pendingVer = ver;
        final float d = getResources().getDisplayMetrics().density;

        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xB3000000);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cbg = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A2040, 0xFF1A1426});
        cbg.setCornerRadius(20 * d);
        cbg.setStroke(Math.max(1, (int) d), 0x99A98BF5);
        card.setBackground(cbg);
        card.setPadding((int) (22 * d), (int) (22 * d), (int) (22 * d), (int) (18 * d));
        card.setElevation(18 * d);

        TextView tag = new TextView(this);
        tag.setText("发现新版本");
        tag.setTextColor(0xFFBDA6F7);
        tag.setTextSize(12f);
        card.addView(tag);

        TextView title = new TextView(this);
        title.setText("基岩工坊 " + ver);
        title.setTextColor(0xFFF2EDFF);
        title.setTextSize(23f);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = (int) (6 * d);
        title.setLayoutParams(tlp);
        card.addView(title);

        TextView noteLabel = new TextView(this);
        noteLabel.setText("更新内容");
        noteLabel.setTextColor(0xFF80739C);
        noteLabel.setTextSize(12f);
        LinearLayout.LayoutParams nllp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nllp.topMargin = (int) (16 * d);
        noteLabel.setLayoutParams(nllp);
        card.addView(noteLabel);

        TextView body = new TextView(this);
        body.setText(notes == null || notes.length() == 0
            ? "有新版本可用，建议现在更新，已保存的资源不会丢失。"
            : notes);
        body.setTextColor(0xFFA79DBC);
        body.setTextSize(13.5f);
        body.setLineSpacing(4 * d, 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = (int) (6 * d);
        body.setLayoutParams(blp);
        card.addView(body);

        TextView thanks = new TextView(this);
        thanks.setText("感谢使用基岩工坊 · 羊枯");
        thanks.setTextColor(0xFF9C90B8);
        thanks.setTextSize(12f);
        LinearLayout.LayoutParams thlp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        thlp.topMargin = (int) (16 * d);
        thanks.setLayoutParams(thlp);
        card.addView(thanks);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = (int) (22 * d);
        row.setLayoutParams(rlp);

        Button later = new Button(this);
        later.setText("稍后再说");
        later.setTextSize(14.5f);
        later.setTextColor(0xFFA79DBC);
        later.setAllCaps(false);
        later.setMinWidth(0);
        later.setMinimumWidth(0);
        later.setMinHeight(0);
        later.setMinimumHeight(0);
        GradientDrawable lbg = new GradientDrawable();
        lbg.setColor(0x14FFFFFF);
        lbg.setCornerRadius(11 * d);
        lbg.setStroke(Math.max(1, (int) d), 0x33FFFFFF);
        later.setBackground(lbg);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, (int) (46 * d), 1f);
        lp1.setMargins(0, 0, (int) (10 * d), 0);
        later.setLayoutParams(lp1);
        later.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { closeBanner(); }
        });
        row.addView(later);

        Button go = new Button(this);
        go.setText("立即更新");
        go.setTextSize(14.5f);
        go.setTextColor(0xFF120A1F);
        go.setAllCaps(false);
        go.setTypeface(go.getTypeface(), android.graphics.Typeface.BOLD);
        go.setMinWidth(0);
        go.setMinimumWidth(0);
        go.setMinHeight(0);
        go.setMinimumHeight(0);
        GradientDrawable gbg = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFB49DF8, 0xFF7A52D8});
        gbg.setCornerRadius(11 * d);
        go.setBackground(gbg);
        go.setLayoutParams(new LinearLayout.LayoutParams(0, (int) (46 * d), 1.25f));
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { new Bridge().installUpdate(apkUrl); }
        });
        row.addView(go);

        card.addView(row);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
            (int) (getResources().getDisplayMetrics().widthPixels * 0.86f),
            FrameLayout.LayoutParams.WRAP_CONTENT);
        clp.gravity = android.view.Gravity.CENTER;
        scrim.addView(card, clp);

        banner = scrim;
        rootCtl.addView(scrim, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void closeBanner() {
        if (banner != null && rootCtl != null) {
            rootCtl.removeView(banner);
            banner = null;
        }
    }

    /**
     * 下载并安装：缓存文件按版本命名（upd-<版本>.apk），换版本先清旧包；
     * 全程禁缓存；下载完核对字节数，再用 isGoodApk 做真校验。
     */
    private class Installer {
        void run(final String apkUrl) {
            final String tag = (pendingVer == null ? "" : pendingVer).replaceAll("[^0-9.]", "");
            final File f = new File(getCacheDir(), "upd-" + (tag.length() == 0 ? "latest" : tag) + ".apk");

            File[] olds = getCacheDir().listFiles();
            if (olds != null) {
                for (File o : olds) {
                    if (o.getName().startsWith("upd-") && !o.getName().equals(f.getName())) o.delete();
                }
            }
            if (f.exists() && isGoodApk(f)) {
                openInstaller(f);
                return;
            }
            if (f.exists()) f.delete();

            toast("正在下载更新，请稍候…");
            new Thread(new Runnable() {
                public void run() {
                    HttpURLConnection c = null;
                    try {
                        c = (HttpURLConnection) new URL(apkUrl).openConnection();
                        c.setConnectTimeout(10000);
                        c.setReadTimeout(30000);
                        c.setUseCaches(false);
                        c.setDefaultUseCaches(false);
                        c.setInstanceFollowRedirects(true);
                        c.setRequestProperty("User-Agent", "BedrockStudio/" + VERSION_CODE);
                        c.setRequestProperty("Cache-Control", "no-cache, no-store");
                        c.setRequestProperty("Pragma", "no-cache");
                        int code = c.getResponseCode();
                        if (code != 200) { toast("下载失败 HTTP " + code); return; }
                        long expect = -1;
                        try { expect = Long.parseLong(c.getHeaderField("Content-Length")); } catch (Exception ignored) {}

                        InputStream in = c.getInputStream();
                        FileOutputStream fo = new FileOutputStream(f);
                        byte[] buf = new byte[16384];
                        int n, total = 0;
                        while ((n = in.read(buf)) > 0) { fo.write(buf, 0, n); total += n; }
                        fo.flush();
                        fo.close();
                        in.close();

                        if (expect > 0 && total != expect) {
                            f.delete();
                            toast("更新包下载不完整（" + total + "/" + expect + "），请重试");
                            return;
                        }
                        if (!isGoodApk(f)) {
                            f.delete();
                            toast("更新包校验没通过，已自动删除，请重试");
                            return;
                        }
                        openInstaller(f);
                    } catch (Exception e) {
                        if (f.exists()) f.delete();
                        toast("下载失败：" + e.getMessage());
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }).start();
        }
    }

    /** 包名对、比手机里已装的高、版本名和线上声明一致，三条都过才算好包 */
    private boolean isGoodApk(File f) {
        try {
            if (f == null || !f.exists() || f.length() < 10000) return false;
            java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r");
            int b1 = raf.read(), b2 = raf.read();
            raf.close();
            if (b1 != 'P' || b2 != 'K') return false;
            android.content.pm.PackageInfo pi =
                getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(), 0);
            if (pi == null) return false;
            if (!getPackageName().equals(pi.packageName)) return false;
            if (pendingVer != null && pi.versionName != null && !pi.versionName.equals(pendingVer)) return false;
            android.content.pm.PackageInfo self =
                getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionCode > self.versionCode;
        } catch (Exception e) {
            return false;
        }
    }

    private void openInstaller(File apk) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                toast("请先允许「基岩工坊」安装应用，回来再点一次");
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) {
                }
                return;
            }
            Uri uri = Uri.parse("content://" + getPackageName() + ".fileprovider/" + apk.getName());
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("无法拉起安装器：" + e.getMessage());
        }
    }

    private boolean handleUrl(String url) {
        if (url == null) return false;
        if (url.startsWith("https://appassets.local")) return false;
        if (url.startsWith("file://") || url.startsWith("about:") || url.startsWith("javascript:")) return false;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
        return true;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (filePathCallback != null) {
                Uri[] out = null;
                if (resultCode == RESULT_OK && data != null) {
                    out = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
                }
                filePathCallback.onReceiveValue(out);
                filePathCallback = null;
            }
            return;
        }
        if (requestCode == REQ_SAVE_AS) {
            Uri uri = (resultCode == RESULT_OK && data != null) ? data.getData() : null;
            String cb = pendingSaveAsCb;
            if (uri != null && pendingSaveAsData != null) {
                OutputStream os = null;
                try {
                    os = getContentResolver().openOutputStream(uri);
                    os.write(pendingSaveAsData);
                    os.close();
                    toast("已保存：" + pendingSaveAsName);
                    jsCallback(cb, true, pendingSaveAsName);
                } catch (Exception e) {
                    toast("保存失败：" + e.getMessage());
                    jsCallback(cb, false, e.getMessage());
                }
            } else {
                jsCallback(cb, false, "已取消");
            }
            pendingSaveAsName = null; pendingSaveAsData = null; pendingSaveAsCb = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (banner != null) { closeBanner(); return true; }
            if (webCanBack && web != null) {
                web.evaluateJavascript("window.__routerBack && window.__routerBack()", null);
                return true;
            }
            if (web != null && web.canGoBack()) { web.goBack(); return true; }
        }
        return super.onKeyDown(keyCode, event);
    }

    /** 前端 <-> 原生 */
    private class Bridge {
        @JavascriptInterface
        public void saveFile(String name, String base64) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                writeDownload(name, bytes);
            } catch (Exception e) {
                toast("保存失败：" + e.getMessage());
            }
        }

        /** 网页告知原生：当前路由栈是否还能返回；供物理返回键优先走网页回退 */
        @JavascriptInterface
        public void setWebCanBack(boolean canBack) {
            webCanBack = canBack;
        }

        /** 另存为：弹系统文档选择器，由用户自选目录与文件名；结果经 __onBedrockSaveAs 回传网页 */
        @JavascriptInterface
        public void saveFileAs(String name, String base64, String cbId) {
            try {
                final byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                final String nm = (name == null || name.trim().isEmpty()) ? "bedrock-file" : name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
                pendingSaveAsName = nm;
                pendingSaveAsData = bytes;
                pendingSaveAsCb = cbId;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try {
                            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            i.setType(mimeOf(nm));
                            i.putExtra(Intent.EXTRA_TITLE, nm);
                            startActivityForResult(i, REQ_SAVE_AS);
                        } catch (Exception e) {
                            String cb = pendingSaveAsCb;
                            pendingSaveAsName = null; pendingSaveAsData = null; pendingSaveAsCb = null;
                            toast("打不开保存面板：" + e.getMessage());
                            jsCallback(cb, false, e.getMessage());
                        }
                    }
                });
            } catch (Exception e) {
                toast("保存失败：" + e.getMessage());
            }
        }

        /** 分享产物：写缓存临时文件 → ShareProvider 出可读 Uri → 系统分享面板 */
        @JavascriptInterface
        public void shareFile(String name, String base64) {
            try {
                final byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                final String nm = (name == null || name.trim().isEmpty()) ? "bedrock-file" : name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        File dir = getCacheDir();
                        // 清掉上一轮分享遗留的临时文件
                        File[] olds = dir.listFiles();
                        if (olds != null) {
                            for (File o : olds) { if (o.getName().startsWith("share-")) o.delete(); }
                        }
                        try {
                            File f = new File(dir, "share-" + System.currentTimeMillis() + "-" + nm);
                            FileOutputStream fo = new FileOutputStream(f);
                            fo.write(bytes);
                            fo.close();
                            Uri uri = Uri.parse("content://com.yangku.bedrock.shareprovider/" + f.getName());
                            Intent i = new Intent(Intent.ACTION_SEND);
                            i.setType(mimeOf(nm));
                            i.putExtra(Intent.EXTRA_STREAM, uri);
                            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(Intent.createChooser(i, "分享到"));
                        } catch (Exception e) {
                            toast("分享失败：" + e.getMessage());
                        }
                    }
                });
            } catch (Exception e) {
                toast("分享失败：" + e.getMessage());
            }
        }

        /** 兜底：尝试拉起系统文件管理器打开下载目录；找不到再回退通用选择器 */
        @JavascriptInterface
        public void openDownloads() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    try {
                        Uri dirUri = Uri.parse("content://media/external/downloads");
                        String[] fms = { "com.android.files", "com.miui.filemanager", "com.google.android.files", "com.android.documentsui" };
                        for (String pkg : fms) {
                            try {
                                Intent t = new Intent(Intent.ACTION_VIEW, dirUri);
                                t.setPackage(pkg);
                                t.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(t);
                                return;
                            } catch (Exception ignored) { }
                        }
                        Intent i = new Intent(Intent.ACTION_VIEW, dirUri);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(Intent.createChooser(i, "打开下载目录"));
                    } catch (Exception e) {
                        toast("没有可打开的文件管理器");
                    }
                }
            });
        }

        @JavascriptInterface
        public void openUrl(String url) {
            try {
                MainActivity.this.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e) {
                toast("打不开链接：" + e.getMessage());
            }
        }

        @JavascriptInterface
        public void toastMsg(String msg) {
            toast(msg);
        }

        /** 在线机翻：子线程请求代理，结果经 __onBedrockTranslate 回传网页；代理未配置/失败回 ok=false，网页保留本地译文 */
        @JavascriptInterface
        public void translate(final String text, final String cbId) {
            if (TRANSLATE_URL.trim().isEmpty()) {
                jsCallbackTranslate(cbId, false, "未配置翻译代理");
                return;
            }
            if (text == null || text.trim().isEmpty()) {
                jsCallbackTranslate(cbId, false, "空文本");
                return;
            }
            new Thread(new Runnable() {
                public void run() {
                    HttpURLConnection conn = null;
                    try {
                        URL u = new URL(TRANSLATE_URL);
                        conn = (HttpURLConnection) u.openConnection();
                        conn.setConnectTimeout(8000);
                        conn.setReadTimeout(8000);
                        conn.setRequestMethod("POST");
                        conn.setDoOutput(true);
                        conn.setUseCaches(false);
                        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                        conn.setRequestProperty("User-Agent", "BedrockStudio/" + VERSION_CODE);
                        JSONObject req = new JSONObject();
                        req.put("q", text);
                        req.put("from", "en");
                        req.put("to", "zh");
                        OutputStream os = conn.getOutputStream();
                        os.write(req.toString().getBytes("UTF-8"));
                        os.close();
                        int status = conn.getResponseCode();
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        InputStream in = (status >= 200 && status < 300) ? conn.getInputStream() : conn.getErrorStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while (in != null && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
                        if (in != null) in.close();
                        String resp = bo.toString("UTF-8");
                        JSONObject j = new JSONObject(resp);
                        if (j.optInt("code", 1) == 0) {
                            jsCallbackTranslate(cbId, true, j.optString("data", ""));
                        } else {
                            jsCallbackTranslate(cbId, false, j.optString("msg", "翻译失败"));
                        }
                    } catch (Exception e) {
                        jsCallbackTranslate(cbId, false, "翻译失败：" + e.getMessage());
                    } finally {
                        if (conn != null) conn.disconnect();
                    }
                }
            }).start();
        }

        /** 手动检查更新：底部/我的页的「检查更新」调用 */
        @JavascriptInterface
        public void checkUpdateNow() {
            updChecked = false;
            checkUpdate(true);
        }

        /** 直接走下载安装（卡片上的「立即更新」也走这里） */
        @JavascriptInterface
        public void installUpdate(String apkUrl) {
            new Installer().run(apkUrl != null && apkUrl.length() > 0 ? apkUrl : UPDATE_URL);
        }

        @JavascriptInterface
        public String getVersion() {
            return VERSION_NAME;
        }
    }

    private void writeDownload(final String rawName, byte[] bytes) {
        String name = (rawName == null || rawName.trim().isEmpty()) ? "bedrock-file" : rawName.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");

        if (Build.VERSION.SDK_INT >= 29) {
            try {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name));
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) throw new Exception("无法创建文件");
                OutputStream os = getContentResolver().openOutputStream(uri);
                os.write(bytes);
                os.close();
                toast("已保存到「下载」：" + name);
                return;
            } catch (Exception e) {
                toast("保存失败：" + e.getMessage());
                return;
            }
        }

        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingName = name;
            pendingData = bytes;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
            return;
        }
        writeLegacy(name, bytes);
    }

    private void writeLegacy(String name, byte[] bytes) {
        try {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, name);
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(bytes);
            fo.close();
            toast("已保存到「下载」：" + name);
        } catch (Exception e) {
            toast("保存失败：" + e.getMessage());
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] perms, int[] results) {
        if (requestCode == REQ_PERM && pendingData != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                writeLegacy(pendingName, pendingData);
            } else {
                toast("没有存储权限，无法保存文件");
            }
            pendingName = null;
            pendingData = null;
        }
        super.onRequestPermissionsResult(requestCode, perms, results);
    }

    /** 把另存为结果回传网页（onActivityResult / UI 线程内调用） */
    private void jsCallback(String cbId, boolean ok, String msg) {
        if (web == null) return;
        String m = msg == null ? "" : msg.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
        String c = cbId == null ? "" : cbId;
        web.evaluateJavascript("window.__onBedrockSaveAs&&window.__onBedrockSaveAs(\"" + c + "\"," + (ok ? "true" : "false") + ",\"" + m + "\")", null);
    }

    /** 把机翻结果回传网页：window.__onBedrockTranslate(cbId, ok, 译文/错误)；调用可能来自子线程，统一切回主线程再碰 WebView */
    private void jsCallbackTranslate(final String cbId, final boolean ok, final String msg) {
        if (web == null) return;
        final String m = msg == null ? "" : msg.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
        final String c = cbId == null ? "" : cbId;
        runOnUiThread(new Runnable() {
            public void run() {
                if (web == null) return;
                web.evaluateJavascript("window.__onBedrockTranslate&&window.__onBedrockTranslate(\"" + c + "\"," + (ok ? "true" : "false") + ",\"" + m + "\")", null);
            }
        });
    }

    private String mimeOf(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".zip") || n.endsWith(".mcpack") || n.endsWith(".mcaddon") || n.endsWith(".mcworld")) return "application/zip";
        if (n.endsWith(".json") || n.endsWith(".geo.json")) return "application/json";
        if (n.endsWith(".txt") || n.endsWith(".lang") || n.endsWith(".csv")) return "text/plain";
        return "application/octet-stream";
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
