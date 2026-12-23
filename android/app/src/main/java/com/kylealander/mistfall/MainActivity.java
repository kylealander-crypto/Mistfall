package com.kylealander.mistfall;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

// Mistfall for Android: a full-screen window onto the game's home on GitHub Pages. The game itself, its offline
// copy and its "Update now" banner all come from the site, so every update reaches this app without a new APK.
// Saves live in this app's own storage on the phone.
public class MainActivity extends Activity {
    static final String HOME = "https://kylealander-crypto.github.io/Mistfall/";
    WebView web;
    SaveFiles files;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        long code = 0;
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            code = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) { }
        // the game reads this to offer "Update the app" when a newer APK is on the Releases page
        s.setUserAgentString(s.getUserAgentString() + " MistfallApp/" + code);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("kylealander-crypto.github.io".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
        });
        files = new SaveFiles(this, web);
        web.setWebChromeClient(files);
        web.addJavascriptInterface(files, "MistfallFiles"); // only the game's own site ever loads in this window
        setContentView(web);
        if (state != null) web.restoreState(state); else web.loadUrl(HOME);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) { super.onActivityResult(req, res, data); files.result(req, res, data); }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }
    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
}
