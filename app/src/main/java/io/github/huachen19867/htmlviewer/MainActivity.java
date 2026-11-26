package io.github.huachen19867.htmlviewer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.text.TextUtils;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private static final int PICK_FOLDER = 2;
    private static final int BACKGROUND = Color.rgb(243, 246, 242);
    private static final int INK = Color.rgb(24, 44, 38);
    private static final int GREEN = Color.rgb(36, 99, 82);
    private static final int MUTED = Color.rgb(80, 101, 91);

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LocalDocuments documents;
    private FrameLayout root;
    private FrameLayout content;
    private LinearLayout toolbar;
    private TextView title;
    private WebView web;
    private LocalDocuments.Page page;
    private View fullscreenVideo;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private boolean presentation;
    private volatile boolean allowNetwork;
    private int selection;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        documents = new LocalDocuments(getContentResolver());
        CookieManager.getInstance().setAcceptCookie(false);
        ServiceWorkerController workers = ServiceWorkerController.getInstance();
        workers.getServiceWorkerWebSettings().setBlockNetworkLoads(true);
        workers.setServiceWorkerClient(new ServiceWorkerClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
                return LocalDocuments.error(403, "Forbidden", "此查看器不提供 Service Worker 访问。");
            }
        });
        buildLayout();
        showHome();
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {
                        if (!handleBack()) {
                            finish();
                        }
                    });
        }
        receive(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        receive(intent);
    }

    private void buildLayout() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BACKGROUND);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(16), dp(4), dp(8), dp(4));
        title = label("", 17, INK);
        title.setTypeface(null, Typeface.BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        toolbar.addView(button("打开", false, view -> showOpenMenu(view)));
        toolbar.addView(button("更多", false, view -> showPageMenu(view)));
        column.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

        content = new FrameLayout(this);
        column.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                int types = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
                android.graphics.Insets bars = insets.getInsets(types);
                column.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                column.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(root);
        updateFullscreen();
    }

    private void showHome() {
        toolbar.setVisibility(View.GONE);
        content.removeAllViews();

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(24), dp(24), dp(24), dp(24));
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(24));
        background.setColor(Color.WHITE);
        card.setBackground(background);

        TextView heading = label(getString(R.string.app_name), 32, INK);
        heading.setTypeface(null, Typeface.BOLD);
        card.addView(heading);
        TextView subtitle = label("打开手机里的 HTML、HTM 和 XHTML 文件。", 15, MUTED);
        subtitle.setPadding(0, dp(8), 0, dp(19));
        card.addView(subtitle);
        card.addView(button("选择 HTML 文件", true, view -> pick(false)), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams secondary = new LinearLayout.LayoutParams(-1, -2);
        secondary.topMargin = dp(8);
        card.addView(button("从文件夹打开", false, view -> pick(true)), secondary);
        TextView hint = label("网页引用了同目录的图片、样式或脚本时，请选择文件夹。", 13, MUTED);
        hint.setPadding(0, dp(10), 0, 0);
        card.addView(hint);

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        FrameLayout holder = new FrameLayout(this);
        holder.setPadding(dp(24), dp(20), dp(24), dp(20));
        holder.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        scroll.addView(holder);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
    }

    private TextView label(String value, int size, int color) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        return text;
    }

    private Button button(String value, boolean primary, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setTextColor(primary ? Color.WHITE : GREEN);
        if (primary) {
            GradientDrawable fill = new GradientDrawable();
            fill.setColor(GREEN);
            fill.setCornerRadius(dp(12));
            button.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x44FFFFFF), fill, null));
        } else {
            android.util.TypedValue valueAttr = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, valueAttr, true);
            button.setBackgroundResource(valueAttr.resourceId);
        }
        button.setOnClickListener(action);
        return button;
    }

    private int dp(int pixels) {
        return Math.round(pixels * getResources().getDisplayMetrics().density);
    }

    private void showOpenMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("选择 HTML 文件").setOnMenuItemClickListener(item -> { pick(false); return true; });
        menu.getMenu().add("从文件夹打开").setOnMenuItemClickListener(item -> { pick(true); return true; });
        menu.show();
    }

    private void showPageMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("重新加载").setOnMenuItemClickListener(item -> {
            page.clearFolderCache();
            web.reload();
            return true;
        });
        menu.getMenu().add("全屏").setOnMenuItemClickListener(item -> {
            presentation = true;
            updateFullscreen();
            toast("按返回键退出全屏");
            return true;
        });
        menu.getMenu().add("页面参数").setOnMenuItemClickListener(item -> {
            editPageParameters();
            return true;
        });
        menu.getMenu().add(allowNetwork ? "关闭网页联网" : "允许网页联网")
                .setOnMenuItemClickListener(item -> {
                    if (allowNetwork) {
                        setNetwork(false);
                    } else {
                        new AlertDialog.Builder(this).setTitle("允许网页联网")
                                .setMessage("这个网页及其脚本将可以通过 HTTPS 访问外部服务。")
                                .setNegativeButton("取消", null)
                                .setPositiveButton("允许", (dialog, which) -> setNetwork(true)).show();
                    }
                    return true;
                });
        menu.show();
    }

    private void editPageParameters() {
        String currentUrl = web.getUrl();
        Uri current = Uri.parse(currentUrl == null ? page.url() : currentUrl);
        if (!page.owns(current)) {
            return;
        }
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("名称=值");
        input.setText(current.getEncodedQuery());
        input.setSelection(input.length());
        FrameLayout field = new FrameLayout(this);
        field.setPadding(dp(24), 0, dp(24), 0);
        field.addView(input, new FrameLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("页面参数")
                .setMessage("按网页支持的格式输入多个参数，用 & 分隔。")
                .setView(field)
                .setNegativeButton("取消", null)
                .setPositiveButton("应用", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String query = input.getText().toString().trim();
                    Uri updated = current.buildUpon().encodedQuery(query.isEmpty() ? null : query).build();
                    try {
                        if (query.indexOf('#') >= 0) {
                            throw new URISyntaxException(query, "Fragment delimiter");
                        }
                        new URI(updated.toString());
                    } catch (URISyntaxException invalid) {
                        input.setError("请检查格式，空格和 # 等字符需要使用 URL 编码。");
                        return;
                    }
                    if (updated.equals(current)) {
                        web.reload();
                    } else {
                        web.loadUrl(updated.toString());
                    }
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void setNetwork(boolean enabled) {
        allowNetwork = enabled;
        web.getSettings().setBlockNetworkLoads(!enabled);
        web.reload();
    }

    private void pick(boolean folder) {
        Intent intent = new Intent(folder ? Intent.ACTION_OPEN_DOCUMENT_TREE : Intent.ACTION_OPEN_DOCUMENT);
        if (!folder) {
            // Some file providers label .html files as text/plain or application/octet-stream.
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, folder ? PICK_FOLDER : PICK_FILE);
        } catch (ActivityNotFoundException ignored) {
            toast("系统文件选择器不可用");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (request == PICK_FILE) {
            openSingle(uri, null);
        } else if (request == PICK_FOLDER) {
            Uri folder = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri));
            browse(uri, folder, folder, Collections.emptyList(), null);
        }
    }

    private void browse(Uri tree, Uri base, Uri folder, List<String> path, Runnable parent) {
        int request = ++selection;
        io.execute(() -> {
            try {
                List<LocalDocuments.Entry> entries = documents.children(tree, folder);
                entries.removeIf(entry -> !entry.isFolder() && !LocalDocuments.isHtml(entry.name(), entry.type()));
                runOnUiThread(() -> {
                    if (!isCurrent(request)) {
                        return;
                    }
                    String[] names = entries.stream()
                            .map(entry -> (entry.isFolder() ? "文件夹  " : "") + entry.name())
                            .toArray(String[]::new);
                    AlertDialog.Builder picker = new AlertDialog.Builder(this)
                            .setTitle(path.isEmpty() ? "选择 HTML 文件" : path.get(path.size() - 1));
                    if (entries.isEmpty()) {
                        picker.setMessage("这个目录没有 HTML 文件或子文件夹。");
                    } else {
                        picker.setItems(names, (dialog, index) -> {
                            LocalDocuments.Entry entry = entries.get(index);
                            if (entry.isFolder()) {
                                List<String> nested = new ArrayList<>(path);
                                nested.add(entry.name());
                                browse(tree, base, entry.uri(), nested, () -> browse(tree, base, folder, path, parent));
                            } else {
                                display(documents.new Page(entry, tree, base, path), entry.name());
                            }
                        });
                    }
                    picker.setNegativeButton("取消", null);
                    if (parent != null) {
                        picker.setNeutralButton("上一级", (dialog, which) -> parent.run());
                    }
                    picker.show();
                });
            } catch (RuntimeException ignored) {
                showFailure(request, "无法读取这个文件夹。");
            }
        });
    }

    private void receive(Intent intent) {
        if (intent == null) {
            return;
        }
        Uri uri = null;
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Object attachment = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (attachment instanceof Uri) {
                uri = (Uri) attachment;
            } else if (intent.getClipData() != null && intent.getClipData().getItemCount() > 0) {
                uri = intent.getClipData().getItemAt(0).getUri();
            }
        } else {
            return;
        }
        if (uri == null) {
            toast("未收到 HTML 文件，请从应用里选择文件。");
        } else {
            openSingle(uri, intent.getType());
        }
    }

    private void openSingle(Uri uri, String incomingType) {
        int request = ++selection;
        io.execute(() -> {
            try {
                Uri readable;
                if ("content".equals(uri.getScheme())) {
                    readable = uri;
                } else if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
                    File file = new File(uri.getPath()).getCanonicalFile();
                    if (!file.getPath().startsWith("/storage/") || !file.canRead()) {
                        showFailure(request, "无法直接读取该文件，请从应用里选择文件。");
                        return;
                    }
                    readable = Uri.fromFile(file);
                } else {
                    showFailure(request, "请选择手机里的 HTML 文件。");
                    return;
                }
                LocalDocuments.Entry entry = documents.describe(readable);
                if (!LocalDocuments.isHtml(entry.name(), entry.type())
                        && !LocalDocuments.isHtml(entry.name(), incomingType)) {
                    showFailure(request, "请选择 .html、.htm 或 .xhtml 文件。");
                    return;
                }
                if (!LocalDocuments.isHtml(entry.name(), entry.type())) {
                    entry = new LocalDocuments.Entry(readable, entry.name(), incomingType);
                }
                LocalDocuments.Entry selected = entry;
                runOnUiThread(() -> {
                    if (isCurrent(request)) {
                        display(documents.new Page(selected, null, null, Collections.emptyList()), selected.name());
                    }
                });
            } catch (IOException | RuntimeException ignored) {
                showFailure(request, "无法读取文件，请尝试用系统文件选择器打开。");
            }
        });
    }

    private boolean isCurrent(int request) {
        return request == selection && !isFinishing() && !isDestroyed();
    }

    private void showFailure(int request, String message) {
        runOnUiThread(() -> {
            if (isCurrent(request)) {
                toast(message);
            }
        });
    }

    private void display(LocalDocuments.Page selected, String name) {
        exitVideo();
        presentation = false;
        discardWeb();
        content.removeAllViews();
        page = selected;
        allowNetwork = false;
        title.setText(name);
        toolbar.setVisibility(View.VISIBLE);
        updateFullscreen();

        web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (selected.owns(uri)) {
                    if ("GET".equals(request.getMethod())) {
                        return selected.open(uri, allowNetwork);
                    }
                    return LocalDocuments.error(405, "Method Not Allowed", "本地文件仅供读取。");
                }
                if (allowNetwork && "https".equals(uri.getScheme())) {
                    return null;
                }
                return LocalDocuments.error(403, "Forbidden", "网页的外部资源访问已关闭。");
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (selected.owns(uri)) {
                    return false;
                }
                if (!request.isForMainFrame()) {
                    return !allowNetwork || !"https".equals(uri.getScheme());
                }
                if (request.hasGesture() && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))) {
                    openBrowser(uri);
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                exitVideo();
                fullscreenVideo = view;
                fullscreenCallback = callback;
                root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                updateFullscreen();
            }

            @Override
            public void onHideCustomView() {
                exitVideo();
            }
        });
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.loadUrl(selected.url());
    }

    private void openBrowser(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException ignored) {
            toast("手机上没有可以打开这个链接的浏览器");
        }
    }

    private void updateFullscreen() {
        boolean full = presentation || fullscreenVideo != null;
        toolbar.setVisibility(page == null || full ? View.GONE : View.VISIBLE);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (full) {
                    controller.hide(WindowInsets.Type.systemBars());
                } else {
                    controller.show(WindowInsets.Type.systemBars());
                }
            }
        } else {
            getWindow().setStatusBarColor(BACKGROUND);
            getWindow().setNavigationBarColor(BACKGROUND);
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int immersive = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            root.setSystemUiVisibility(full ? light | immersive : light);
        }
        if (full) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void exitVideo() {
        if (fullscreenVideo != null) {
            root.removeView(fullscreenVideo);
            fullscreenVideo = null;
            WebChromeClient.CustomViewCallback callback = fullscreenCallback;
            fullscreenCallback = null;
            callback.onCustomViewHidden();
            updateFullscreen();
        }
    }

    private void discardWeb() {
        if (web != null) {
            content.removeView(web);
            web.stopLoading();
            web.destroy();
            web = null;
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        if (!handleBack()) {
            super.onBackPressed();
        }
    }

    private boolean handleBack() {
        if (fullscreenVideo != null) {
            exitVideo();
        } else if (presentation) {
            presentation = false;
            updateFullscreen();
        } else if (web != null && web.canGoBack()) {
            web.goBack();
        } else if (web != null) {
            selection++;
            discardWeb();
            page = null;
            showHome();
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected void onDestroy() {
        exitVideo();
        discardWeb();
        io.shutdownNow();
        super.onDestroy();
    }
}
