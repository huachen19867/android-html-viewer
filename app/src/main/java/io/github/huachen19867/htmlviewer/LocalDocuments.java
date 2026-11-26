package io.github.huachen19867.htmlviewer;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class LocalDocuments {
    private static final String DIRECTORY = DocumentsContract.Document.MIME_TYPE_DIR;
    private static final String[] COLUMNS = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
    };

    record Entry(Uri uri, String name, String type) {
        boolean isFolder() {
            return DIRECTORY.equals(type);
        }
    }

    private final ContentResolver resolver;

    LocalDocuments(ContentResolver resolver) {
        this.resolver = resolver;
    }

    Entry describe(Uri uri) {
        String name = null;
        if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                    null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    name = cursor.getString(0);
                }
            } catch (RuntimeException ignored) {
                // Some receiving apps grant stream access without metadata access.
            }
        }
        if (name == null || name.trim().isEmpty()) {
            name = uri.getLastPathSegment();
        }
        return new Entry(uri, name == null ? "本地网页" : name, resolver.getType(uri));
    }

    List<Entry> children(Uri tree, Uri folder) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getDocumentId(folder));
        List<Entry> entries = new ArrayList<>();
        try (Cursor cursor = resolver.query(children, COLUMNS, null, null, null)) {
            if (cursor == null) {
                throw new IllegalStateException("Could not list documents");
            }
            while (cursor.moveToNext()) {
                String name = cursor.getString(1);
                if (name != null) {
                    entries.add(new Entry(DocumentsContract.buildDocumentUriUsingTree(tree,
                            cursor.getString(0)), name, cursor.getString(2)));
                }
            }
        }
        entries.sort(Comparator.comparing(Entry::isFolder).reversed()
                .thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    static boolean isHtml(String name, String type) {
        String extension = extension(name);
        return extension.equals("html") || extension.equals("htm") || extension.equals("xhtml")
                || "text/html".equals(type) || "application/xhtml+xml".equals(type);
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String mime(Entry entry) {
        return switch (extension(entry.name())) {
            case "html", "htm" -> "text/html";
            case "xhtml" -> "application/xhtml+xml";
            case "css" -> "text/css";
            case "js", "mjs" -> "text/javascript";
            case "svg" -> "image/svg+xml";
            case "json", "map" -> "application/json";
            case "wasm" -> "application/wasm";
            case "woff" -> "font/woff";
            case "woff2" -> "font/woff2";
            default -> {
                if ("text/html".equals(entry.type()) || "application/xhtml+xml".equals(entry.type())) {
                    yield entry.type();
                }
                String known = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension(entry.name()));
                yield known != null ? known : entry.type() != null ? entry.type() : "application/octet-stream";
            }
        };
    }

    final class Page {
        private final Entry document;
        private final Uri tree;
        private final Uri root;
        private final List<String> path;
        private final String host = UUID.randomUUID() + ".html-viewer.invalid";
        private final ConcurrentHashMap<Uri, List<Entry>> folders = new ConcurrentHashMap<>();

        Page(Entry document, Uri tree, Uri root, List<String> path) {
            this.document = document;
            this.tree = tree;
            this.root = root;
            this.path = new ArrayList<>(path);
        }

        boolean owns(Uri uri) {
            return "https".equals(uri.getScheme()) && host.equals(uri.getHost()) && uri.getPort() == -1;
        }

        String url() {
            Uri.Builder address = new Uri.Builder().scheme("https").authority(host);
            path.forEach(address::appendPath);
            return address.appendPath(document.name()).build().toString();
        }

        void clearFolderCache() {
            folders.clear();
        }

        WebResourceResponse open(Uri uri, boolean allowNetwork) {
            try {
                List<String> segments = uri.getPathSegments();
                if (uri.getEncodedPath() != null && uri.getEncodedPath().endsWith("/")) {
                    segments = new ArrayList<>(segments);
                    segments.add("index.html");
                }
                Entry entry = find(segments);
                if (entry != null && !entry.isFolder()) {
                    InputStream input = resolver.openInputStream(entry.uri());
                    if (input != null) {
                        String type = mime(entry);
                        Map<String, String> headers = new HashMap<>();
                        headers.put("Cache-Control", "no-store");
                        if (!allowNetwork && isHtml(entry.name(), type)) {
                            headers.put("Content-Security-Policy", "connect-src 'self' data: blob:");
                        }
                        return new WebResourceResponse(type, null, 200, "OK", headers, input);
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                return error(403, "Forbidden", "无法读取文件，原应用可能没有共享读取权限。");
            }
            return error(404, "Not Found", "找不到本地资源。若网页引用同目录文件，请从文件夹打开。");
        }

        private Entry find(List<String> segments) {
            if (segments.isEmpty()) {
                return null;
            }
            if (segments.size() == path.size() + 1
                    && segments.subList(0, path.size()).equals(path)
                    && segments.get(path.size()).equals(document.name())) {
                return document;
            }
            if (tree == null) {
                return null;
            }
            Uri directory = root;
            for (int index = 0; index < segments.size(); index++) {
                String name = segments.get(index);
                if (name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\")) {
                    return null;
                }
                boolean last = index == segments.size() - 1;
                Entry child = folders.computeIfAbsent(directory, uri -> children(tree, uri)).stream()
                        .filter(entry -> name.equals(entry.name()) && entry.isFolder() != last)
                        .findFirst().orElse(null);
                if (child == null || last) {
                    return child;
                }
                directory = child.uri();
            }
            return null;
        }
    }

    static WebResourceResponse error(int code, String reason, String message) {
        return new WebResourceResponse("text/plain", "UTF-8", code, reason,
                Collections.singletonMap("Cache-Control", "no-store"),
                new ByteArrayInputStream(message.getBytes(StandardCharsets.UTF_8)));
    }
}
