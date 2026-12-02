package cl.jorgeflore.mitvlauncher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.Base64;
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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        // La página mide 1280 px de ancho y el TV la ajusta a su pantalla
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setTextZoom(100);
        web.setInitialScale(0);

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

        /** Todas las apps instaladas que se pueden abrir: [{name, pkg, img}] en JSON. */
        @JavascriptInterface
        public String listApps() {
            PackageManager pm = getPackageManager();
            Map<String, ResolveInfo> found = new LinkedHashMap<>();
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
                for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                    String pkg = ri.activityInfo.packageName;
                    if (!pkg.equals(getPackageName()) && !found.containsKey(pkg)) found.put(pkg, ri);
                }
            }
            List<JSONObject> list = new ArrayList<>();
            for (ResolveInfo ri : found.values()) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("name", ri.loadLabel(pm).toString());
                    o.put("pkg", ri.activityInfo.packageName);
                    Drawable d = ri.activityInfo.loadBanner(pm);
                    boolean banner = d != null;
                    if (d == null) d = ri.activityInfo.applicationInfo.loadBanner(pm);
                    if (d != null) banner = true;
                    else d = ri.loadIcon(pm);
                    o.put("banner", banner);
                    o.put("img", toDataUrl(d, banner ? 320 : 128, banner ? 180 : 128));
                    list.add(o);
                } catch (Exception ignored) {
                }
            }
            Collections.sort(list, (a, b) -> a.optString("name").compareToIgnoreCase(b.optString("name")));
            return new JSONArray(list).toString();
        }

        /** Banner (o ícono) de una app: {"img": dataUrl, "banner": bool}, o "" si no está. */
        @JavascriptInterface
        public String appImage(String pkg) {
            PackageManager pm = getPackageManager();
            try {
                Drawable d = pm.getApplicationBanner(pkg);
                if (d == null) {
                    Intent li = pm.getLeanbackLaunchIntentForPackage(pkg);
                    if (li != null) d = pm.getActivityBanner(li);
                }
                boolean banner = d != null;
                if (d == null) d = pm.getApplicationIcon(pkg);
                JSONObject o = new JSONObject();
                o.put("banner", banner);
                o.put("img", toDataUrl(d, banner ? 320 : 128, banner ? 180 : 128));
                return o.toString();
            } catch (Exception e) {
                return "";
            }
        }

        /** Fecha de modificación del fondo propio (0 si no hay). */
        @JavascriptInterface
        public long wallpaperStamp() {
            File f = wallpaperFile();
            return f == null ? 0 : f.lastModified();
        }

        /** Fondo propio como data URL, o "" si no hay. Se carga con:
         *  adb push fondo.jpg /sdcard/Android/data/cl.jorgeflore.mitvlauncher/files/fondo.jpg */
        @JavascriptInterface
        public String wallpaper() {
            File f = wallpaperFile();
            if (f == null) return "";
            try (FileInputStream in = new FileInputStream(f)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                String type = f.getName().endsWith(".png") ? "image/png" : "image/jpeg";
                return "data:" + type + ";base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) {
                return "";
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

    private File wallpaperFile() {
        File dir = getExternalFilesDir(null);
        if (dir == null) return null;
        for (String name : new String[]{"fondo.jpg", "fondo.jpeg", "fondo.png"}) {
            File f = new File(dir, name);
            if (f.isFile() && f.length() > 0) return f;
        }
        return null;
    }

    private static String toDataUrl(Drawable d, int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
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

    /** Apretar Home estando ya en el inicio: cierra "Todas las apps" y vuelve arriba. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        web.evaluateJavascript("window.onTvBack && onTvBack(true)", null);
    }

    /** En la pantalla de inicio, "Atrás" solo cierra "Todas las apps". */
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
