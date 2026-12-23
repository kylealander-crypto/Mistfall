package com.kylealander.mistfall;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

// The world as a file on the phone. A WebView cannot download what a page makes itself, and has no file picker, so the
// app does both. The page hands the text over in parts (window.MistfallFiles.begin, add, save); it waits in this app's
// cache until the player has chosen where to keep it, then window.__mfSaved gets "saved", "cancelled" or "failed".
public class SaveFiles extends WebChromeClient {
    static final int REQ_SAVE = 41, REQ_OPEN = 42;
    final Activity act;
    final WebView web;
    ValueCallback<Uri[]> picking;

    SaveFiles(Activity a, WebView w) { act = a; web = w; }

    File waiting() { return new File(act.getCacheDir(), "world-to-save.txt"); }

    @JavascriptInterface
    public boolean begin() { return write("", false); }

    @JavascriptInterface
    public boolean add(String part) { return write(part, true); }

    boolean write(String s, boolean append) {
        try (OutputStream o = new FileOutputStream(waiting(), append)) {
            o.write(s.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (Exception e) { return false; }
    }

    @JavascriptInterface
    public void save(final String name) {
        act.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TITLE, name);
                    act.startActivityForResult(i, REQ_SAVE);
                } catch (Exception e) { tell("failed"); }
            }
        });
    }

    void tell(final String how) {
        web.post(new Runnable() {
            @Override public void run() { web.evaluateJavascript("window.__mfSaved && window.__mfSaved('" + how + "')", null); }
        });
    }

    @Override
    public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (picking != null) picking.onReceiveValue(null);
        picking = cb;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*"); // a file manager or a cloud drive may not call the save plain text
            act.startActivityForResult(i, REQ_OPEN);
            return true;
        } catch (Exception e) { picking = null; return false; }
    }

    void result(int req, int res, Intent data) {
        final Uri u = res == Activity.RESULT_OK && data != null ? data.getData() : null;
        if (req == REQ_OPEN) {
            if (picking != null) picking.onReceiveValue(u == null ? null : new Uri[] { u });
            picking = null;
        } else if (req == REQ_SAVE) {
            if (u == null) { waiting().delete(); tell("cancelled"); return; }
            new Thread(new Runnable() {
                @Override public void run() {
                    boolean ok = false;
                    try (InputStream in = new FileInputStream(waiting()); OutputStream out = act.getContentResolver().openOutputStream(u, "w")) {
                        byte[] b = new byte[65536];
                        long all = 0;
                        for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); all += n; }
                        out.flush();
                        ok = all > 0;
                    } catch (Exception e) { }
                    waiting().delete();
                    tell(ok ? "saved" : "failed");
                }
            }).start();
        }
    }
}
