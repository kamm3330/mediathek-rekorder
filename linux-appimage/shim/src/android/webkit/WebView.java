package android.webkit;

import android.content.Context;
/** Unter Linux gibt es keine eingebaute Webansicht: Seiten und YouTube öffnen im Browser des Systems. */
public class WebView extends android.widget.TextView {
    private Object js;
    public WebView(Context c) { super(c); setGravity(android.view.Gravity.CENTER); setTextSize(16); }
    public WebSettings getSettings() { return new WebSettings(); }
    public void setWebViewClient(WebViewClient c) { }
    public void setWebChromeClient(WebChromeClient c) { }
    public void addJavascriptInterface(Object o, String n) { js = o; }
    public void loadDataWithBaseURL(String base, String html, String t, String e, String h) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("videoId:'([\\w-]+)'").matcher(html);
        if (!m.find()) return;
        setText("Das Video läuft im Browser.\n\nZurück: schließen");
        linux.App.browse("https://www.youtube.com/watch?v=" + m.group(1));
        // Der App „Pause“ melden, damit „Lädt …“ verschwindet
        try { java.lang.reflect.Method s = js.getClass().getDeclaredMethod("state", int.class); s.setAccessible(true); s.invoke(js, 2); } catch (ReflectiveOperationException ignored) { }
    }
    public void loadUrl(String u) { if (u.startsWith("http")) linux.App.browse(u); }
    public void evaluateJavascript(String s, ValueCallback<String> c) { }
    public String getTitle() { return null; }
    public boolean canGoBack() { return false; }
    public void goBack() { } public void stopLoading() { } public void destroy() { } public void onPause() { } public void onResume() { }
    public boolean pageDown(boolean b) { return false; }
    public boolean pageUp(boolean b) { return false; }
}
