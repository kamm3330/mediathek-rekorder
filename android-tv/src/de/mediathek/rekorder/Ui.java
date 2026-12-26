package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bausteine für die Fernbedienungs-Oberfläche: groß, kontrastreich, Fokus deutlich sichtbar. */
final class Ui {
    /** Farben des aktiven Farbschemas (KODI oder Klassisch), gesetzt von {@link #theme}. */
    static int BG, PANEL, TEXT, MUTED, ACCENT, ON_ACCENT, BTN, SIDEBAR, TILE, TILE_LINE, STAR, OK = 0xFF5FD38D, BAD = 0xFFFF7B72;
    /** Verlauf des Seitenhintergrunds. */
    private static int[] GRAD = {0xFF1F4A72, 0xFF143352, 0xFF0A1726};
    /** KODI-Farbschema aktiv? */
    static boolean kodi;

    static { theme(true); }

    private Ui() {}

    /** Farbschema setzen: true = KODI (Estuary, blau), false = Klassisch (dunkel, orange). */
    static void theme(boolean k) {
        kodi = k;
        if (k) {
            BG = 0xFF12283E; PANEL = 0x99101E2C; TEXT = 0xFFFFFFFF; MUTED = 0xFFA9BCCD; ACCENT = 0xFF12B2E7;
            ON_ACCENT = 0xFFFFFFFF; BTN = 0x80345069; SIDEBAR = 0xB3142231; TILE = 0x9915222F; TILE_LINE = 0x6688B4DC;
            STAR = 0xFFFFC94A;
            GRAD = new int[]{0xFF1F4A72, 0xFF143352, 0xFF0A1726};
        } else {
            BG = 0xFF0E141B; PANEL = 0xFF1B2530; TEXT = 0xFFF2F5F8; MUTED = 0xFFA9B8C6; ACCENT = 0xFFFFB300;
            ON_ACCENT = 0xFF111111; BTN = 0xFF2A3846; SIDEBAR = 0xFF141D26; TILE = 0xFF1B2530; TILE_LINE = 0xFF33424F;
            STAR = 0xFFFFB300;
        }
    }

    /** Eigenes Farbschema; die Farben stehen in {@link Prefs#ownColors}. */
    static final String OWN = "own";
    static final String[] OWN_NAMES = {"Hintergrund", "Flächen und Kacheln", "Knöpfe", "Auswahl (Fokus)", "Schrift", "Nebentext"};

    /** Farben des laufenden Schemas als Vorlage, in der Reihenfolge von OWN_NAMES und deckend. */
    static int[] currentColors() {
        return new int[]{BG | 0xFF000000, over(PANEL), over(BTN), ACCENT | 0xFF000000, TEXT | 0xFF000000, MUTED | 0xFF000000};
    }

    private static int over(int c) { return mix(BG, c, (c >>> 24) / 255f); }

    private static void own(int[] c) {
        theme(true);
        BG = c[0];
        GRAD = new int[]{mix(BG, 0xFFFFFFFF, 0.06f), BG, mix(BG, 0xFF000000, 0.22f)};
        PANEL = c[1];
        TILE = c[1];
        SIDEBAR = alpha(mix(c[1], BG, 0.35f), 0xE0);
        TILE_LINE = alpha(mix(c[1], c[4], 0.4f), 0x88);
        BTN = c[2];
        ACCENT = c[3];
        TEXT = c[4];
        MUTED = c[5];
        ON_ACCENT = on(ACCENT);
    }

    /** Lesbare Schriftfarbe auf dieser Fläche. */
    static int on(int c) { return luminance(c) > 0.62f ? 0xFF111111 : 0xFFFFFFFF; }

    /** Dunkle Schrift gewählt? Dann brauchen auch die Dialoge einen hellen Grund. */
    static boolean light() { return luminance(TEXT) < 0.5f; }

    /** Die weißen Menü-Symbole an eine eigene Schriftfarbe anpassen. */
    static void tint(android.widget.ImageView v) { if (TEXT != 0xFFFFFFFF && light()) v.setColorFilter(TEXT); }

    /** Farbschemata: „classic“ oder Name einer Estuary-Farbdatei (assets/colors/&lt;name&gt;.xml aus KODI). */
    static final String[] SCHEMES = {"defaults", "midnight", "charcoal", "concrete", "teal", "green", "chartreuse", "gold",
            "orange", "brown", "maroon", "pink", "rose", "violet", "classic", OWN};
    static final String[] SCHEME_NAMES = {"KODI Estuary (Standard)", "Estuary Midnight", "Estuary Charcoal", "Estuary Concrete",
            "Estuary Teal", "Estuary Green", "Estuary Chartreuse", "Estuary Gold", "Estuary Orange", "Estuary Brown",
            "Estuary Maroon", "Estuary Pink", "Estuary Rose", "Estuary Violet", "Klassisch (dunkel, orange)", "Eigenes (Farben selbst wählen) …"};
    private static String loaded;

    static String schemeName(String s) {
        int i = java.util.Arrays.asList(SCHEMES).indexOf(s);
        return i < 0 ? s : SCHEME_NAMES[i];
    }

    /** Farbschema laden: Werte aus defaults.xml, überlagert von der gewählten Estuary-Datei. */
    static void theme(Context c, String scheme) {
        if (scheme.equals(loaded)) return;
        loaded = scheme;
        if (scheme.equals("classic")) { theme(false); return; }
        if (scheme.startsWith(OWN + ":")) { own(Prefs.ownColors(c)); return; }
        theme(true);
        java.util.Map<String, Integer> m = new java.util.HashMap<>();
        readColors(c, "defaults", m);
        if (!scheme.equals("defaults")) readColors(c, scheme, m);
        Integer prim = m.get("primary_background"), focus = m.get("button_focus"), dlg = m.get("dialog_tint"),
                head = m.get("dialog_header_tint"), sel = m.get("selected");
        if (prim == null || focus == null) return;
        ACCENT = focus;
        int d = dlg != null ? dlg : 0xFF1A2123;
        GRAD = new int[]{mix(prim, 0xFF000000, 0.10f), mix(prim, 0xFF000000, 0.45f), mix(prim, 0xFF000000, 0.78f)};
        BG = mix(prim, 0xFF000000, 0.5f);
        PANEL = alpha(d, 0x99);
        SIDEBAR = alpha(d, 0xB3);
        TILE = alpha(d, 0x99);
        TILE_LINE = alpha(mix(prim, 0xFFFFFFFF, 0.45f), 0x77);
        BTN = alpha(head != null ? head : prim, 0x90);
        if (sel != null) STAR = sel;
        // Helle Fokusfarben (z. B. Rose, Gold) brauchen dunkle Schrift
        ON_ACCENT = luminance(focus) > 0.62f ? 0xFF111111 : 0xFFFFFFFF;
    }

    private static void readColors(Context c, String name, java.util.Map<String, Integer> m) {
        try (java.io.InputStream in = c.getAssets().open("colors/" + name + ".xml")) {
            String x = new String(de.mediathek.rekorder.core.Http.readAll(in, 1 << 20), java.nio.charset.StandardCharsets.UTF_8);
            java.util.regex.Matcher r = java.util.regex.Pattern.compile("name=\"(\\w+)\">\\s*([0-9A-Fa-f]{8})").matcher(x);
            while (r.find()) m.put(r.group(1), (int) Long.parseLong(r.group(2), 16));
        } catch (Exception ignored) { }
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int alpha(int c, int a) { return (c & 0xFFFFFF) | (a << 24); }

    private static float luminance(int c) {
        return (0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255)) / 255f;
    }

    /** Seitenhintergrund: KODI-Verlauf bzw. dunkle Fläche. */
    static Drawable background() {
        if (!kodi) return new android.graphics.drawable.ColorDrawable(BG);
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, GRAD);
    }

    /** Auswahlbalken für Listen (Fokus = Akzentfarbe). */
    static Drawable sel(Context c) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = new GradientDrawable();
        on.setColor(ACCENT);
        on.setCornerRadius(dp(c, kodi ? 2 : 8));
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
        return s;
    }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable shape(Context c, int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, kodi ? 3 : 8));
        if (stroke != 0) g.setStroke(dp(c, 2), stroke);
        return g;
    }

    static Drawable focusBg(Context c, int normal, int focused, int focusStroke) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(c, focused, focusStroke));
        s.addState(new int[]{android.R.attr.state_pressed}, shape(c, focused, focusStroke));
        s.addState(new int[]{}, shape(c, normal, 0));
        return s;
    }

    static TextView text(Context c, String t, float sp, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    static TextView line(Context c, float sp, int color, boolean bold) {
        TextView v = text(c, "", sp, color, bold);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }

    static Button button(Context c, String t, Runnable r) {
        Button b = new Button(c);
        b.setText(t);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 44));
        b.setMinimumHeight(dp(c, 44));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 16), dp(c, 6), dp(c, 16), dp(c, 6));
        b.setBackground(focusBg(c, BTN, ACCENT, 0));
        b.setTextColor(new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled}, {android.R.attr.state_focused}, {}},
                new int[]{0xFF6B7885, ON_ACCENT, TEXT}));
        b.setOnFocusChangeListener((v, f) -> v.animate().scaleX(f ? 1.04f : 1f).scaleY(f ? 1.04f : 1f).setDuration(100));
        b.setOnClickListener(v -> r.run());
        return b;
    }

    /** Quadratischer Bild-Knopf (Sender-Logo); bei Fokus gelber Rahmen. */
    static View logoButton(Context c, int image, String name, Runnable r) {
        android.widget.ImageView v = new android.widget.ImageView(c);
        v.setImageResource(image);
        v.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        v.setContentDescription(name);
        int p = dp(c, 3);
        v.setPadding(p, p, p, p);
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = shape(c, ACCENT, 0);
        on.setCornerRadius(dp(c, 10));
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
        v.setBackground(s);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnFocusChangeListener((x, f) -> x.animate().scaleX(f ? 1.12f : 1f).scaleY(f ? 1.12f : 1f).setDuration(100));
        v.setOnClickListener(x -> r.run());
        return v;
    }

    static EditText edit(Context c, String hint, int inputType) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(0xFF8191A0);
        e.setTextColor(TEXT);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        e.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        e.setBackground(focusBg(c, PANEL, kodi ? light() ? mix(PANEL, ACCENT, 0.15f) : alpha(mix(GRAD[0], 0xFF000000, 0.3f), 0xCC) : 0xFF24435A, ACCENT));
        e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_NEXT);
        e.setSelectAllOnFocus(false);
        // Hoch/Runter soll immer das Feld wechseln (sonst springt erst nur der Cursor)
        e.setOnKeyListener((v, k, ev) -> {
            if (k != KeyEvent.KEYCODE_DPAD_UP && k != KeyEvent.KEYCODE_DPAD_DOWN) return false;
            if (ev.getAction() == KeyEvent.ACTION_DOWN) {
                int dir = k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : View.FOCUS_DOWN;
                View n = v.focusSearch(dir);
                if (n != null && n != v) n.requestFocus(dir);
            }
            return true;
        });
        return e;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setClipChildren(false);
        l.setClipToPadding(false);
        return l;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setClipChildren(false);
        l.setClipToPadding(false);
        return l;
    }

    /** w/h: -1 = match, -2 = wrap, sonst dp. */
    static LinearLayout.LayoutParams lp(Context c, int w, int h, float weight, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w > 0 ? dp(c, w) : w, h > 0 ? dp(c, h) : h, weight);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    /** Fokus soll an den Enden einer Zeile nicht in eine andere Zeile springen. */
    static void trapEnds(View first, View last) {
        for (View v : new View[]{first, last}) if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
        first.setNextFocusLeftId(first.getId());
        last.setNextFocusRightId(last.getId());
    }

    /** Grundgerüst einer Seite mit Überschrift. */
    static LinearLayout page(Activity a, String title) {
        LinearLayout p = col(a);
        p.setBackground(background());
        p.setPadding(dp(a, 36), dp(a, 20), dp(a, 36), dp(a, 16));
        if (title != null) p.addView(text(a, title, 23, TEXT, true), lp(a, -1, -2, 0, 0, 0, 0, 10));
        a.setContentView(p, new ViewGroup.LayoutParams(-1, -1));
        return p;
    }

    static void hideKeyboard(View v) {
        InputMethodManager m = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (m != null) m.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    static boolean alive(Activity a) { return !a.isFinishing() && !a.isDestroyed(); }

    /** Dialog zeigen und den ersten Knopf sichtbar fokussieren. */
    static void show(AlertDialog.Builder b) {
        AlertDialog d = b.create();
        d.show();
        Button p = d.getButton(AlertDialog.BUTTON_POSITIVE);
        if (p != null) p.post(p::requestFocus);
    }

    static void message(Activity a, String title, String text) {
        if (alive(a)) show(new AlertDialog.Builder(a).setTitle(title).setMessage(text).setPositiveButton("OK", null));
    }

    /** Nachfrage mit „Abbrechen“ vorausgewählt, damit OK nicht versehentlich etwas auslöst. */
    static void confirm(Activity a, String title, String text, String yes, Runnable r) {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setMessage(text)
                .setPositiveButton(yes, (x, w) -> r.run()).setNegativeButton("Abbrechen", null).create();
        d.show();
        Button no = d.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (no != null) no.post(no::requestFocus);
    }

    interface Pick { void picked(int i); }

    static void choose(Activity a, String title, String[] items, int current, Pick p) {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title)
                .setSingleChoiceItems(items, current, (dlg, i) -> { dlg.dismiss(); p.picked(i); }).create();
        d.show();
        d.getListView().setSelector(sel(a));
        d.getListView().requestFocus();
        if (current >= 0) d.getListView().setSelection(current);
    }

    static void menu(Activity a, String title, String[] items, Pick p) { menu(a, title, items, 0, p); }

    static void menu(Activity a, String title, String[] items, int selected, Pick p) {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setItems(items, (dlg, i) -> p.picked(i)).create();
        d.show();
        d.getListView().setSelector(sel(a));
        d.getListView().requestFocus();
        d.getListView().setSelection(selected);
    }
}
