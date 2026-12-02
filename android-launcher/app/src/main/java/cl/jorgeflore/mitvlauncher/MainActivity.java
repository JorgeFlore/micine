package cl.jorgeflore.mitvlauncher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Mi TV: pantalla de inicio propia. La interfaz es launcher.html (assets) y
 * esta clase le da a la página el poder de abrir apps y entradas HDMI.
 */
public class MainActivity extends Activity {

    private static final String LIVE_TV = "com.mediatek.wwtv.tvcenter";
    private WebView web;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#262b38"));
        setContentView(web);
        hideSystemUi();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);

        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setFocusable(true);
        web.requestFocus();
        web.loadUrl("file:///android_asset/launcher.html");
    }

    /** Lo que la página puede pedirle al TV. */
    private class Bridge {
        @JavascriptInterface
        public boolean isInstalled(String pkg) {
            try {
                getPackageManager().getPackageInfo(pkg, 0);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void launch(final String pkg) {
            runOnUiThread(() -> openApp(pkg));
        }

        @JavascriptInterface
        public void liveTv() {
            runOnUiThread(() -> openApp(LIVE_TV));
        }

        @JavascriptInterface
        public void hdmi(final int number) {
            runOnUiThread(() -> openHdmi(number));
        }

        @JavascriptInterface
        public void settings() {
            runOnUiThread(() -> safeStart(new Intent(Settings.ACTION_SETTINGS)));
        }

        @JavascriptInterface
        public void search() {
            runOnUiThread(() -> {
                if (!safeStart(new Intent("android.search.action.GLOBAL_SEARCH")))
                    safeStart(new Intent(Intent.ACTION_ASSIST));
            });
        }
    }

    private void openApp(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null || !safeStart(i)) toast("No encontré esa app en el TV");
    }

    private void openHdmi(int number) {
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            List<TvInputInfo> hdmis = new ArrayList<>();
            for (TvInputInfo info : tim.getTvInputList()) {
                if (info.getType() == TvInputInfo.TYPE_HDMI && info.getParentId() == null) hdmis.add(info);
            }
            Collections.sort(hdmis, (a, b) -> a.getId().compareTo(b.getId()));
            if (number >= 1 && number <= hdmis.size()) {
                Intent i = new Intent(Intent.ACTION_VIEW,
                        TvContract.buildChannelUriForPassthroughInput(hdmis.get(number - 1).getId()));
                if (safeStart(i)) return;
            }
        } catch (Exception ignored) {
        }
        // Si no se pudo ir directo, abre la app de TV para elegir la entrada
        toast("Elige HDMI " + number + " en la app de TV");
        openApp(LIVE_TV);
    }

    private boolean safeStart(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        web.evaluateJavascript("window.onTvResume && onTvResume()", null);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    /** En la pantalla de inicio, "Atrás" no hace nada. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.onTvBack && onTvBack()", null);
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
