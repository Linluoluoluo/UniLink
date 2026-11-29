package com.unilink.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.webkit.ConsoleMessage;
import android.webkit.GeolocationPermissions;
import android.webkit.MimeTypeMap;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * UniLink 安卓壳：用 WebView 加载随包发布的 H5 构建产物（assets/www）。
 *
 * <p>资源通过虚拟 HTTPS 域名 {@link #APP_HOST} 提供，使 H5 拥有稳定的安全源（localStorage、
 * 地理定位、ES module 都依赖安全上下文），同时支持 PMTiles 所需的 Range 请求。
 */
public class MainActivity extends Activity {
    private static final String TAG = "UniLinkShell";
    private static final String WEB_TAG = "UniLinkWeb";
    private static final String APP_HOST = "appassets.unilink.local";
    private static final String START_URL = "https://" + APP_HOST + "/index.html";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_LOCATION = 1002;
    private static final int SHELL_BACKGROUND = Color.parseColor("#F0F0EE");

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private GeolocationPermissions.Callback pendingGeoCallback;
    private String pendingGeoOrigin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(SHELL_BACKGROUND);
        root.setFitsSystemWindows(true);

        webView = new WebView(this);
        webView.setBackgroundColor(SHELL_BACKGROUND);
        configureWebView(webView);
        root.addView(
                webView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // 必须在 setContentView 之后调用：此时 DecorView 已创建。若在之前调用
        // Window#getInsetsController，Android 16（如荣耀 MagicOS）会因 DecorView 为空直接 NPE，
        // 表现为安装后一打开就闪退。
        configureStatusBar();

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
        }
    }

    @SuppressWarnings("deprecation")
    private void configureStatusBar() {
        Window window = getWindow();
        // getDecorView() 会在 DecorView 尚未安装时先安装，保证后续 insets 控制器可用。
        View decorView = window.getDecorView();
        // Android 15+ 强制 edge-to-edge 后这两项不再生效，由根布局背景色透出；低版本仍需设置。
        window.setStatusBarColor(SHELL_BACKGROUND);
        window.setNavigationBarColor(SHELL_BACKGROUND);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        } else {
            decorView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    @SuppressWarnings("deprecation")
    private void configureWebView(WebView view) {
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setGeolocationEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setTextZoom(100);

        view.setWebViewClient(new ShellWebViewClient());
        view.setWebChromeClient(new ShellChromeClient());
    }

    private final class ShellWebViewClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (uri != null && APP_HOST.equalsIgnoreCase(uri.getHost())) {
                if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
                    return new WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            204,
                            "No Content",
                            corsHeaders(0, false),
                            new ByteArrayInputStream(new byte[0]));
                }
                return serveAsset(uri.getPath(), request.getRequestHeaders());
            }
            return super.shouldInterceptRequest(view, request);
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (uri == null) {
                return false;
            }
            String scheme = uri.getScheme();
            if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                if (APP_HOST.equalsIgnoreCase(uri.getHost())) {
                    return false;
                }
                openExternal(uri);
                return true;
            }
            if ("mailto".equalsIgnoreCase(scheme) || "tel".equalsIgnoreCase(scheme)) {
                openExternal(uri);
                return true;
            }
            return false;
        }
    }

    private final class ShellChromeClient extends WebChromeClient {
        @Override
        public boolean onConsoleMessage(ConsoleMessage message) {
            String text = message.message() + " (" + message.sourceId() + ":" + message.lineNumber() + ")";
            if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                Log.e(WEB_TAG, text);
            } else if (message.messageLevel() == ConsoleMessage.MessageLevel.WARNING) {
                Log.w(WEB_TAG, text);
            } else {
                Log.d(WEB_TAG, text);
            }
            return true;
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(
                String origin, GeolocationPermissions.Callback callback) {
            if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                            == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                            == PackageManager.PERMISSION_GRANTED) {
                callback.invoke(origin, true, false);
                return;
            }
            pendingGeoOrigin = origin;
            pendingGeoCallback = callback;
            requestPermissions(
                    new String[] {
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    REQ_LOCATION);
        }

        @Override
        public boolean onShowFileChooser(
                WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(null);
            }
            filePathCallback = callback;
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            try {
                startActivityForResult(Intent.createChooser(intent, "选择图片"), REQ_FILE_CHOOSER);
                return true;
            } catch (ActivityNotFoundException e) {
                Log.w(TAG, "No activity can pick images", e);
                filePathCallback = null;
                return false;
            }
        }
    }

    private void openExternal(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "No activity can open " + uri, e);
        }
    }

    private WebResourceResponse serveAsset(String path, Map<String, String> requestHeaders) {
        String relative =
                (path == null || path.isEmpty() || "/".equals(path))
                        ? "index.html"
                        : path.replaceFirst("^/+", "");
        String assetPath = "www/" + relative;
        String mime = guessMime(relative);

        String range = null;
        if (requestHeaders != null) {
            for (Map.Entry<String, String> entry : requestHeaders.entrySet()) {
                if ("range".equalsIgnoreCase(entry.getKey())) {
                    range = entry.getValue();
                    break;
                }
            }
        }
        if (range != null && range.startsWith("bytes=")) {
            WebResourceResponse partial = servePartialAsset(assetPath, mime, range);
            if (partial != null) {
                return partial;
            }
        }

        try {
            InputStream in = getAssets().open(assetPath);
            return new WebResourceResponse(
                    mime, isTextMime(mime) ? "UTF-8" : null, 200, "OK", corsHeaders(-1, true), in);
        } catch (IOException e) {
            Log.d(TAG, "Asset not found: " + assetPath);
        }

        // 无扩展名的路径视为前端路由，回退到 index.html。
        if (!relative.contains(".")) {
            try {
                InputStream in = getAssets().open("www/index.html");
                return new WebResourceResponse(
                        "text/html", "UTF-8", 200, "OK", corsHeaders(-1, false), in);
            } catch (IOException e) {
                Log.e(TAG, "www/index.html is missing from the APK", e);
            }
        }

        byte[] body = "Not Found".getBytes(StandardCharsets.UTF_8);
        return new WebResourceResponse(
                "text/plain",
                "UTF-8",
                404,
                "Not Found",
                corsHeaders(body.length, false),
                new ByteArrayInputStream(body));
    }

    /** 处理 Range 请求；资源被压缩无法 openFd 或 Range 非法时返回 null，由调用方回退为完整响应。 */
    private WebResourceResponse servePartialAsset(String assetPath, String mime, String range) {
        AssetFileDescriptor afd;
        try {
            afd = getAssets().openFd(assetPath);
        } catch (IOException e) {
            Log.d(TAG, "Range request falls back to full response for " + assetPath, e);
            return null;
        }
        try {
            long total = afd.getLength();
            String spec = range.substring("bytes=".length()).trim();
            int dash = spec.indexOf('-');
            long start = 0;
            long end = total - 1;
            if (dash >= 0) {
                String startText = spec.substring(0, dash).trim();
                String endText = spec.substring(dash + 1).trim();
                start = startText.isEmpty() ? 0 : Long.parseLong(startText);
                if (!endText.isEmpty()) {
                    end = Math.min(end, Long.parseLong(endText));
                }
            }

            if (start < 0 || start >= total || end < start) {
                afd.close();
                Map<String, String> headers = corsHeaders(0, true);
                headers.put("Content-Range", "bytes */" + total);
                return new WebResourceResponse(
                        mime,
                        null,
                        416,
                        "Requested Range Not Satisfiable",
                        headers,
                        new ByteArrayInputStream(new byte[0]));
            }

            long length = end - start + 1;
            InputStream in = afd.createInputStream();
            long toSkip = start;
            while (toSkip > 0) {
                long skipped = in.skip(toSkip);
                if (skipped <= 0) {
                    break;
                }
                toSkip -= skipped;
            }
            Map<String, String> headers = corsHeaders(length, true);
            headers.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
            return new WebResourceResponse(
                    mime, null, 206, "Partial Content", headers, new BoundedInputStream(in, afd, length));
        } catch (IOException | NumberFormatException e) {
            Log.w(TAG, "Invalid range '" + range + "' for " + assetPath, e);
            closeQuietly(afd);
            return null;
        }
    }

    private static void closeQuietly(AssetFileDescriptor afd) {
        try {
            afd.close();
        } catch (IOException e) {
            Log.w(TAG, "Failed to close asset descriptor", e);
        }
    }

    private static Map<String, String> corsHeaders(long contentLength, boolean acceptRanges) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS");
        headers.put("Access-Control-Allow-Headers", "Range, Content-Type, Authorization");
        headers.put(
                "Access-Control-Expose-Headers", "Content-Length, Content-Range, Accept-Ranges");
        if (acceptRanges) {
            headers.put("Accept-Ranges", "bytes");
        }
        if (contentLength >= 0) {
            headers.put("Content-Length", String.valueOf(contentLength));
        }
        return headers;
    }

    private static boolean isTextMime(String mime) {
        return mime.startsWith("text/")
                || mime.contains("javascript")
                || mime.contains("json")
                || mime.contains("svg");
    }

    private static String guessMime(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "application/javascript";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".json") || lower.endsWith(".map")) return "application/json";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".woff2")) return "font/woff2";
        if (lower.endsWith(".woff")) return "font/woff";
        if (lower.endsWith(".ttf")) return "font/ttf";
        if (lower.endsWith(".pmtiles") || lower.endsWith(".pbf")) return "application/octet-stream";
        String extension = MimeTypeMap.getFileExtensionFromUrl(lower);
        if (extension != null && !extension.isEmpty()) {
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
            if (mime != null) {
                return mime;
            }
        }
        return "application/octet-stream";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE_CHOOSER && filePathCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[] {data.getData()};
            }
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_LOCATION && pendingGeoCallback != null) {
            boolean granted = false;
            if (grantResults != null) {
                for (int result : grantResults) {
                    if (result == PackageManager.PERMISSION_GRANTED) {
                        granted = true;
                        break;
                    }
                }
            }
            pendingGeoCallback.invoke(pendingGeoOrigin, granted, false);
            pendingGeoCallback = null;
            pendingGeoOrigin = null;
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    /** 只读取资源中指定长度的字节，关闭时一并释放 AssetFileDescriptor。 */
    private static final class BoundedInputStream extends FilterInputStream {
        private final AssetFileDescriptor afd;
        private long remaining;

        BoundedInputStream(InputStream in, AssetFileDescriptor afd, long length) {
            super(in);
            this.afd = afd;
            this.remaining = length;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int value = super.read();
            if (value >= 0) {
                remaining--;
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int count = super.read(buffer, offset, (int) Math.min(length, remaining));
            if (count > 0) {
                remaining -= count;
            }
            return count;
        }

        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                afd.close();
            }
        }
    }
}
