package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.SpannedString;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Note: links die Notizen, rechts ein weißes Blatt wie in einer Textverarbeitung, darüber die Leiste mit den Formatierungen.
 * Gespeichert wird von selbst (NoteStore).
 */
final class NotePanel extends Panel {
    private static final long SAVE_DELAY = 600;
    /** Schriftgröße auf dem DIN-A4-Blatt in Punkt; Rand und Höhe wie beim Drucken (Printing.pdf). */
    static final int POINTS = 12;
    private static final float PAGE_W = 595, MARGIN = 50, ROOM = 842 - 2 * MARGIN;
    private static final String BULLET = "•  ";
    private static final double[] SIZES = {0.8, 1, 1.25, 1.5, 2, 2.6};
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable save = this::save;
    private SimpleList list;
    private Sheet text;
    private ScrollView desk;
    private LinearLayout bar;
    private final Map<String, ImageView> buttons = new HashMap<>();
    private final List<File> files = new ArrayList<>();
    private File cur;
    private boolean dirty, loading;
    private Runnable pending;
    /** Stände für Rückgängig/Wiederholen (JSON); oben auf undo liegt der jetzige. */
    private final ArrayDeque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    /** Ohne Markierung gewählte Formatierung für die nächsten Zeichen (nur an der Stelle typingAt). */
    private Map<String, Object> typing;
    private int typingAt;
    /** Markierung, solange der Fokus in der Leiste ist (das Textfeld zeigt sie nur mit Fokus). */
    private BackgroundColorSpan mark;
    private int selA, selB;
    /** Zuletzt benutzter Knopf der Leiste: dorthin geht ▲ aus der ersten Zeile. */
    private String last = NoteStore.BOLD;

    NotePanel(HomeActivity a) { super(a); }

    @Override String title() { return "Note"; }

    /** Textfeld, das Bewegungen des Cursors meldet. */
    private final class Sheet extends EditText {
        private final android.graphics.Paint line = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Sheet(Context c) { super(c); }

        /** Seitenumbrüche an denselben Zeilen wie beim Drucken; Rückgabe: Oberkante der letzten Seite. */
        private int breaks(android.graphics.Canvas c) {
            android.text.Layout l = getLayout();
            if (l == null) return 0;
            float k = getWidth() / PAGE_W;
            int start = 0, no = 1;
            for (int i = 1; i < l.getLineCount(); i++) {
                if (l.getLineBottom(i) - l.getLineTop(start) <= ROOM * k) continue;
                start = i;
                no++;
                if (c == null) continue;
                float y = getTotalPaddingTop() + l.getLineTop(i);
                line.setColor(0xFF7A8794);
                line.setStrokeWidth(Math.max(1, k));
                line.setPathEffect(new android.graphics.DashPathEffect(new float[]{8 * k, 5 * k}, 0));
                line.setStyle(android.graphics.Paint.Style.STROKE);
                c.drawLine(0, y, getWidth(), y, line);
                line.setStyle(android.graphics.Paint.Style.FILL);
                line.setTextSize(8 * k);
                c.drawText("Seite " + no, getWidth() - 40 * k, y + 10 * k, line);
            }
            return l.getLineTop(start);
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            super.onDraw(c);
            breaks(c);
        }

        /** Ganze DIN-A4-Seiten zeigen. */
        void fit() {
            float k = getWidth() / PAGE_W;
            if (k > 0) setMinHeight(Math.round(breaks(null) + (ROOM + 2 * MARGIN) * k));
        }
        @Override protected void onSelectionChanged(int s, int e) {
            super.onSelectionChanged(s, e);
            if (text == null) return; // noch im Aufbau
            h.post(() -> {
                if (typing != null && (getSelectionStart() != typingAt || getSelectionEnd() != typingAt)) typing = null;
                active();
            });
        }
    }

    // ------------------------------------------------------------------ Aufbau

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        bar = Ui.row(a);
        bar.setBackground(Ui.shape(a, 0xFFF1F1F1, 0));
        bar.setPadding(Ui.dp(a, 4), Ui.dp(a, 3), Ui.dp(a, 4), Ui.dp(a, 3));
        tool("new", R.drawable.ic_plus, "Neue Notiz", this::create1);
        gap();
        tool("undo", R.drawable.ic_undo, "Rückgängig", () -> step(undo, redo));
        tool("redo", R.drawable.ic_redo, "Wiederholen", () -> step(redo, undo));
        gap();
        tool(NoteStore.BOLD, R.drawable.ic_bold, "Fett (Strg+B)", () -> toggle(NoteStore.BOLD));
        tool(NoteStore.ITALIC, R.drawable.ic_italic, "Kursiv (Strg+I)", () -> toggle(NoteStore.ITALIC));
        tool(NoteStore.UNDER, R.drawable.ic_underline, "Unterstrichen (Strg+U)", () -> toggle(NoteStore.UNDER));
        tool(NoteStore.STRIKE, R.drawable.ic_strike, "Durchgestrichen", () -> toggle(NoteStore.STRIKE));
        tool(NoteStore.SIZE, R.drawable.ic_font, "Schriftgröße", this::size);
        tool(NoteStore.COLOR, R.drawable.ic_color, "Schriftfarbe", this::color);
        gap();
        tool("left", R.drawable.ic_left, "Linksbündig", () -> align(null));
        tool("c", R.drawable.ic_center, "Zentriert", () -> align("c"));
        tool("r", R.drawable.ic_right, "Rechtsbündig", () -> align("r"));
        tool("bullets", R.drawable.ic_bullets, "Aufzählung", () -> lines(false));
        tool("numbers", R.drawable.ic_numbers, "Nummerierung", () -> lines(true));
        gap();
        tool("select", R.drawable.ic_select, "Text markieren", this::select);
        gap();
        tool("print", R.drawable.ic_print, "Drucken", this::print);
        tool("paste", R.drawable.ic_paste, "Einfügen (Zwischenablage)", this::paste);
        tool("trash", R.drawable.ic_trash, "Notiz löschen", this::delete);
        Ui.trapEnds(buttons.get("new"), buttons.get("trash"));
        p.addView(bar, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));

        LinearLayout body = Ui.row(a);
        body.setGravity(Gravity.TOP);
        body.setClipChildren(true);
        list = new SimpleList(a, (i, r) -> { open(i); toText(); }, (i, r) -> {
            if (pending != null) h.removeCallbacks(pending);
            pending = () -> open(i);
            h.postDelayed(pending, 200);
        });
        list.keep = true;
        list.list.setNextFocusUpId(buttons.get("new").getId()); // ▲ aus der Liste: neue Notiz
        list.list.setOnItemLongClickListener((l, v, i, id) -> { open(i); delete(); return true; });
        body.addView(list.list, Ui.lp(a, 0, -1, 1, 0, 0, 12, 0));

        desk = new ScrollView(a);
        desk.setFocusable(false);
        desk.setBackground(Ui.shape(a, 0xFF8E959C, 0));
        text = new Sheet(a);
        text.setId(View.generateViewId());
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        text.setGravity(Gravity.TOP | Gravity.START);
        text.setBackgroundColor(Color.WHITE);
        text.setTextColor(0xFF000000);
        text.setHintTextColor(0xFF9A9A9A);
        text.setHint("Hier schreiben … (OK öffnet die Tastatur)");
        text.setHighlightColor(0xFFA8CDF5);
        text.setLineSpacing(0, 1.15f);
        text.setElevation(Ui.dp(a, 6));
        text.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.post(() -> { // DIN A4: Rand und Schrift im Verhältnis zur Blattbreite
            float k = (r - l) / PAGE_W;
            int m = Math.round(MARGIN * k);
            if (m > 0 && text.getPaddingLeft() != m) {
                text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, POINTS * k);
                text.setPadding(m, m, m, m);
            }
            text.post(text::fit);
        }));
        text.addTextChangedListener(new Watcher());
        text.setOnFocusChangeListener((v, f) -> focusChanged(f));
        text.setOnKeyListener((v, k, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            int at = text.getSelectionStart();
            if (!e.isShiftPressed() && at == text.getSelectionEnd() && text.getLayout() != null) {
                if (k == KeyEvent.KEYCODE_DPAD_UP && text.getLayout().getLineForOffset(at) == 0) { buttons.get(last).requestFocus(); return true; }
                if (k == KeyEvent.KEYCODE_DPAD_LEFT && at == 0) { list.list.requestFocus(); return true; }
            }
            if (!e.isCtrlPressed()) return false;
            String s = k == KeyEvent.KEYCODE_B ? NoteStore.BOLD : k == KeyEvent.KEYCODE_I ? NoteStore.ITALIC : k == KeyEvent.KEYCODE_U ? NoteStore.UNDER : null;
            if (s != null) toggle(s);
            else if (k == KeyEvent.KEYCODE_Z) step(undo, redo);
            else if (k == KeyEvent.KEYCODE_Y) step(redo, undo);
            else if (k == KeyEvent.KEYCODE_P) print();
            else return false;
            return true;
        });
        LinearLayout margin = Ui.col(a);
        margin.setPadding(Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10));
        margin.addView(text, Ui.lp(a, -1, -2, 0, 0, 0, 0, 0));
        desk.addView(margin);
        body.addView(desk, Ui.lp(a, 0, -1, 4, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: schreiben      ▲ aus dem Blatt: Leiste      Zurück: Tastatur zu / Notizen / Menü      wird automatisch gespeichert", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        try { NoteStore.migrate(a); NoteStore.clean(a); } catch (Exception e) { status("Alte Notiz nicht lesbar: " + e.getMessage()); }
        reload(0);
        return p;
    }

    private void tool(String id, int icon, String name, Runnable r) {
        ImageView v = new ImageView(a);
        v.setImageResource(icon);
        v.setColorFilter(0xFF333333);
        v.setContentDescription(name);
        v.setTooltipText(name);
        int p = Ui.dp(a, 6);
        v.setPadding(p, p, p, p);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(x -> r.run());
        v.setOnFocusChangeListener((x, f) -> {
            if (f) last = id;
            paint(id);
            status(f ? name : "");
        });
        buttons.put(id, v);
        v.setBackground(Ui.shape(a, 0, 0));
        bar.addView(v, Ui.lp(a, 0, 30, 1, 1, 0, 1, 0));
    }

    private void gap() {
        View v = new View(a);
        v.setBackgroundColor(0xFFC4C4C4);
        bar.addView(v, Ui.lp(a, 1, 22, 0, 4, 0, 4, 0));
    }

    private void paint(String id) {
        ImageView v = buttons.get(id);
        boolean f = v.hasFocus(), on = v.isActivated();
        v.setBackground(Ui.shape(a, f ? Ui.ACCENT : on ? 0xFFBBD6F2 : 0, 0));
        v.setColorFilter(f ? Ui.ON_ACCENT : 0xFF333333);
    }

    /** Knöpfe der Formatierungen am Cursor hervorheben. */
    private void active() {
        for (String k : new String[]{NoteStore.BOLD, NoteStore.ITALIC, NoteStore.UNDER, NoteStore.STRIKE}) light(k, now(k) != null);
        Object al = alignment();
        light("left", al == null);
        light("c", "c".equals(al));
        light("r", "r".equals(al));
    }

    private void light(String id, boolean on) {
        if (buttons.get(id).isActivated() == on) return;
        buttons.get(id).setActivated(on);
        paint(id);
    }

    // ------------------------------------------------------------------ Notizen

    /** Liste neu lesen und Notiz i öffnen; gibt es keine, eine leere anlegen. */
    private void reload(int i) {
        files.clear();
        files.addAll(NoteStore.all(a));
        if (files.isEmpty()) files.add(NoteStore.fresh(a));
        List<SimpleList.Row> rows = new ArrayList<>();
        for (File f : files) {
            String t;
            try { t = f.exists() ? NoteStore.title(NoteStore.read(NoteStore.load(f))) : "Neue Notiz"; } catch (Exception e) { t = "(nicht lesbar)"; }
            rows.add(row(t, f));
        }
        i = Math.max(0, Math.min(i, files.size() - 1));
        list.set(rows, i);
        cur = null;
        open(i);
    }

    private static SimpleList.Row row(String t, File f) {
        return new SimpleList.Row("▤", t, new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(new Date(f.exists() ? f.lastModified() : System.currentTimeMillis())));
    }

    private void open(int i) {
        if (pending != null) h.removeCallbacks(pending);
        if (i < 0 || i >= files.size() || files.get(i).equals(cur)) return;
        save();
        if (dirty) return; // letzte Notiz ließ sich nicht speichern: nicht verlieren
        cur = files.get(i);
        SpannableStringBuilder t = new SpannableStringBuilder();
        boolean ok = true;
        try {
            if (cur.exists()) t = NoteStore.read(NoteStore.load(cur));
        } catch (Exception e) {
            ok = false; // nicht überschreiben, was nur gerade nicht lesbar ist
            status("Notiz nicht lesbar: " + e.getMessage());
        }
        text.setEnabled(ok);
        show(t, t.length());
        undo.clear();
        redo.clear();
        undo.push(NoteStore.write(t));
        desk.scrollTo(0, 0);
    }

    private void show(CharSequence t, int cursor) {
        loading = true;
        mark = null;
        typing = null;
        text.setText(t);
        loading = false;
        selA = selB = Math.max(0, Math.min(cursor, text.length()));
        text.setSelection(selA);
        active();
    }

    private void create1() {
        save();
        if (text.length() > 0) {
            File f = NoteStore.fresh(a);
            try { NoteStore.save(f, NoteStore.write(new SpannableStringBuilder())); } catch (Exception e) { status("Nicht angelegt: " + e.getMessage()); return; }
            reload(0);
        }
        toText();
    }

    private void delete() {
        File f = cur;
        Ui.confirm(a, "Notiz löschen?", "„" + NoteStore.title(text.getText()) + "“ wird endgültig gelöscht.", "Löschen", () -> {
            h.removeCallbacks(save);
            dirty = false;
            int i = files.indexOf(f);
            if (f.exists() && !f.delete()) { status("Notiz lässt sich nicht löschen"); return; }
            reload(i);
            list.list.requestFocus();
        });
    }

    private void save() {
        h.removeCallbacks(save);
        if (!dirty || cur == null) return;
        String s = NoteStore.write(text.getText());
        try {
            NoteStore.save(cur, s);
            dirty = false;
            if (!s.equals(undo.peek())) {
                undo.push(s);
                redo.clear();
                if (undo.size() > 60) undo.removeLast();
            }
            int i = files.indexOf(cur);
            if (i >= 0) {
                list.rows.set(i, row(NoteStore.title(text.getText()), cur));
                ((android.widget.BaseAdapter) list.list.getAdapter()).notifyDataSetChanged();
            }
            status("gespeichert " + new SimpleDateFormat("HH:mm:ss", Locale.GERMAN).format(new Date()));
        } catch (Exception e) {
            status("Nicht gespeichert: " + e.getMessage());
        }
    }

    private void changed() {
        dirty = true;
        h.removeCallbacks(save);
        h.postDelayed(save, SAVE_DELAY);
    }

    /** Rückgängig bzw. Wiederholen: vom einen Stapel auf den anderen. */
    private void step(ArrayDeque<String> from, ArrayDeque<String> to) {
        save();
        if (from == undo ? undo.size() < 2 : redo.isEmpty()) { status(from == undo ? "Nichts rückgängig zu machen" : "Nichts zu wiederholen"); return; }
        to.push(from.pop());
        String s = undo.peek();
        try {
            show(NoteStore.read(s), selA);
            NoteStore.save(cur, s);
        } catch (Exception e) { status("Nicht möglich: " + e.getMessage()); }
    }

    // ------------------------------------------------------------------ Formatieren

    /** Beim Wechsel in die Leiste bleibt die Markierung sichtbar und erhalten. */
    private void focusChanged(boolean f) {
        Editable t = text.getText();
        if (f) {
            if (mark != null) { t.removeSpan(mark); mark = null; }
            int s = Math.min(selA, t.length()), e = Math.min(selB, t.length());
            h.post(() -> { if (text.hasFocus() && e <= text.length()) text.setSelection(s, e); });
        } else {
            selA = Math.max(0, Math.min(text.getSelectionStart(), text.getSelectionEnd()));
            selB = Math.max(selA, Math.max(text.getSelectionStart(), text.getSelectionEnd()));
            showMark();
        }
    }

    private void showMark() {
        Editable t = text.getText();
        if (mark != null) t.removeSpan(mark);
        mark = null;
        if (selA >= selB || text.hasFocus()) return;
        mark = new BackgroundColorSpan(0xFFA8CDF5);
        t.setSpan(mark, selA, selB, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private int from() { return text.hasFocus() ? Math.min(text.getSelectionStart(), text.getSelectionEnd()) : selA; }

    private int to() { return text.hasFocus() ? Math.max(text.getSelectionStart(), text.getSelectionEnd()) : selB; }

    /** Formatierung am Cursor bzw. am Anfang der Markierung. */
    private Object now(String k) {
        if (typing != null) return typing.get(k);
        int s = Math.max(0, from()), e = to();
        return NoteStore.at(text.getText(), k, s < e ? s : s - 1);
    }

    private void toggle(String k) { put(k, now(k) == null ? true : null); }

    /** Auf die Markierung anwenden; ohne Markierung gilt es für das, was als Nächstes geschrieben wird. */
    private void put(String k, Object v) {
        if (!text.isEnabled()) return;
        int s = Math.max(0, from()), e = to();
        if (s < e) {
            NoteStore.set(text.getText(), k, v, s, e);
            changed();
        } else {
            if (typing == null) {
                Map<String, Object> m = new HashMap<>();
                for (String c : NoteStore.CHARS) m.put(c, now(c));
                typing = m;
            }
            typing.put(k, v);
            typingAt = s;
            if (!text.hasFocus()) toText();
        }
        active();
    }

    private void size() {
        String[] t = {"Klein", "Normal", "Größer", "Überschrift 3", "Überschrift 2", "Überschrift 1"};
        Object v = now(NoteStore.SIZE);
        double z = v == null ? 1 : ((Number) v).doubleValue();
        int c = 1;
        for (int i = 0; i < SIZES.length; i++) if (Math.abs(SIZES[i] - z) < 0.05) c = i;
        Ui.choose(a, "Schriftgröße", t, c, i -> put(NoteStore.SIZE, SIZES[i] == 1 ? null : (Object) SIZES[i]));
    }

    private void color() {
        String[] t = {"Schwarz", "Rot", "Blau", "Grün", "Orange", "Violett", "Grau", "Andere Farbe …"};
        int[] c = {0, 0xFFC62828, 0xFF1565C0, 0xFF2E7D32, 0xFFE8590C, 0xFF6A1B9A, 0xFF707070};
        Object v = now(NoteStore.COLOR);
        Ui.menu(a, "Schriftfarbe", t, i -> {
            if (i < c.length) put(NoteStore.COLOR, i == 0 ? null : (Object) c[i]);
            else ColorDialog.pick(a, "Schriftfarbe", v == null ? 0xFF000000 : ((Number) v).intValue(), x -> put(NoteStore.COLOR, x));
        });
    }

    /** Anfang der Zeile, in der i liegt. */
    private int lineStart(int i) {
        CharSequence t = text.getText();
        while (i > 0 && t.charAt(i - 1) != '\n') i--;
        return i;
    }

    private int lineEnd(int i) {
        CharSequence t = text.getText();
        while (i < t.length() && t.charAt(i) != '\n') i++;
        return i;
    }

    private Object alignment() {
        int s = lineStart(Math.max(0, from()));
        Editable t = text.getText();
        for (NoteStore.Mark m : t.getSpans(s, s, NoteStore.Mark.class)) {
            if (m.kind().equals(NoteStore.ALIGN) && t.getSpanStart(m) <= s && (t.getSpanEnd(m) > s || s == t.length())) return m.value();
        }
        return null;
    }

    private void align(String v) {
        if (!text.isEnabled()) return;
        int s = lineStart(Math.max(0, from())), e = lineEnd(to());
        if (e < text.length()) e++; // samt Zeilenende
        NoteStore.set(text.getText(), NoteStore.ALIGN, v, s, e);
        text.setText(text.getText()); // Zeilen neu ausrichten
        if (text.hasFocus()) text.setSelection(Math.min(selA, text.length()));
        changed();
        active();
    }

    /** Aufzählung bzw. Nummerierung der markierten Zeilen ein- oder ausschalten. */
    private void lines(boolean number) {
        if (!text.isEnabled()) return;
        Editable t = text.getText();
        int first = lineStart(Math.max(0, from())), last = lineEnd(to());
        List<Integer> starts = new ArrayList<>();
        for (int i = first; i <= last; i = lineEnd(i) + 1) starts.add(i);
        String own = number ? "\\d+\\.  " : BULLET;
        boolean off = t.subSequence(first, lineEnd(first)).toString().matches(own + ".*");
        loading = true; // eigene Änderung, kein Tippen
        int shift = 0;
        for (int n = starts.size() - 1; n >= 0; n--) { // von hinten, damit die Stellen stimmen
            int s = starts.get(n), e = lineEnd(s);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(•  |\\d+\\.  )").matcher(t.subSequence(s, e));
            int old = m.find() ? m.end() : 0;
            String neu = off ? "" : number ? (n + 1) + ".  " : BULLET;
            t.replace(s, s + old, neu);
            shift += neu.length() - old;
        }
        loading = false;
        if (selA < selB) { selA = first; selB = Math.min(t.length(), last + shift); showMark(); }
        else selA = selB = Math.max(first, Math.min(t.length(), selA + shift));
        changed();
        if (!text.hasFocus() && selA == selB) toText();
    }

    /** Markieren ohne Maus und Umschalttaste. */
    private void select() {
        Ui.menu(a, "Was markieren?", new String[]{"Wort am Cursor", "Zeile bzw. Absatz", "Ab dem Cursor bis zum Ende", "Alles", "Nichts"}, i -> {
            CharSequence t = text.getText();
            int s = selA, e = selB;
            if (i == 0) {
                while (s > 0 && !Character.isWhitespace(t.charAt(s - 1))) s--;
                while (e < t.length() && !Character.isWhitespace(t.charAt(e))) e++;
            } else if (i == 1) {
                s = lineStart(s);
                e = lineEnd(e);
            } else if (i == 2) e = t.length();
            else if (i == 3) { s = 0; e = t.length(); }
            else e = s;
            selA = s;
            selB = e;
            typing = null;
            showMark();
            active();
            status(e > s ? (e - s) + " Zeichen markiert – jetzt Formatierung wählen" : "");
        });
    }

    // ------------------------------------------------------------------ Einfügen

    /** Letzten Druck in die Zwischenablage als Text oder Bild einsetzen, sonst Text aus der Zwischenablage von Android. */
    private void paste() {
        if (!text.isEnabled()) return;
        Clip c = Clip.last(a);
        String sys = Clip.text(a);
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        if (c != null) {
            if (c.text != null) { t.add("Druck „" + c.title + "“ als Text"); r.add(() -> insert(c.text)); }
            int n = c.count(a);
            t.add("Druck „" + c.title + "“ als Bild (DIN A4, " + (n == 1 ? "1 Seite" : n > Clip.MAX_PAGES ? "die ersten " + Clip.MAX_PAGES + " von " + n + " Seiten" : n + " Seiten") + ")");
            r.add(() -> insertPages(c));
        }
        if (!sys.trim().isEmpty() && (c == null || c.text == null || !sys.trim().equals(Clip.plain(c.text)))) {
            String s = sys.trim().replaceAll("\\s+", " ");
            t.add("Kopierter Text: " + (s.length() > 60 ? s.substring(0, 60) + "…" : s));
            r.add(() -> insert(sys));
        }
        if (t.isEmpty()) {
            Ui.message(a, "Zwischenablage ist leer", "In anderen Bereichen „Drucken“ und dann „In die Zwischenablage drucken“ wählen. Danach lässt sich der Druck hier als Text oder Bild einfügen.");
            return;
        }
        t.add("Abbrechen");
        r.add(() -> { });
        Ui.menu(a, "Einfügen", t.toArray(new String[0]), i -> r.get(i).run());
    }

    private void insertPages(Clip c) {
        final File note = cur;
        status("Bild wird eingefügt …");
        new Thread(() -> {
            List<String> l = null;
            String err = null;
            try { l = c.pages(a); } catch (Exception | OutOfMemoryError e) { err = e instanceof Exception ? String.valueOf(e.getMessage()) : "zu wenig Speicher"; }
            final List<String> names = l;
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) { Ui.message(a, "Nicht eingefügt", error); return; }
                if (!note.equals(cur)) { status("Nicht eingefügt: andere Notiz geöffnet"); return; }
                SpannableStringBuilder b = new SpannableStringBuilder();
                for (String n : names) {
                    b.append(NoteStore.OBJ);
                    NoteStore.set(b, NoteStore.PIC, n, b.length() - 1, b.length());
                    b.append("\n");
                }
                if (selA > 0 && text.getText().charAt(selA - 1) != '\n') b.insert(0, "\n");
                insert(b);
            });
        }, "einfuegen").start();
    }

    /** Statt der Markierung bzw. am Cursor einsetzen. */
    private void insert(CharSequence s) {
        Editable t = text.getText();
        if (mark != null) { t.removeSpan(mark); mark = null; }
        int from = Math.min(selA, t.length()), to = Math.min(Math.max(selA, selB), t.length());
        loading = true;
        t.replace(from, to, s);
        if (s instanceof android.text.Spanned) { // eigene Formate mitbringen, nicht die der Umgebung übernehmen
            int end = Math.min(t.length(), from + s.length());
            for (String k : NoteStore.CHARS) NoteStore.set(t, k, null, from, end);
            android.text.Spanned p = (android.text.Spanned) s;
            for (NoteStore.Mark m : p.getSpans(0, p.length(), NoteStore.Mark.class)) {
                int x = p.getSpanStart(m), y = p.getSpanEnd(m);
                if (x < y && Arrays.asList(NoteStore.CHARS).contains(m.kind())) NoteStore.set(t, m.kind(), m.value(), from + x, from + y);
            }
        }
        loading = false;
        typing = null;
        selA = selB = Math.min(t.length(), from + s.length());
        text.requestFocus();
        text.setSelection(selA);
        changed();
        text.post(() -> {
            text.fit();
            android.text.Layout l = text.getLayout(); // zum Anfang des Eingefügten blättern
            if (l != null) text.post(() -> desk.scrollTo(0, from == 0 ? 0 : text.getTop() + text.getTotalPaddingTop() + l.getLineTop(l.getLineForOffset(Math.min(from, l.getText().length())))));
        });
        status("eingefügt");
    }

    private void print() {
        if (text.getText().toString().trim().isEmpty()) { Ui.message(a, "Drucken", "Die Notiz ist leer."); return; }
        SpannableStringBuilder t = new SpannableStringBuilder(text.getText());
        // Nur die eigenen Formatierungen drucken, nicht Markierung, Rechtschreibprüfung und Tastatur-Unterstreichung
        for (android.text.style.CharacterStyle c : t.getSpans(0, t.length(), android.text.style.CharacterStyle.class)) if (!(c instanceof NoteStore.Mark)) t.removeSpan(c);
        Printing.document(a, NoteStore.title(t), new SpannedString(t), null, null, null, false);
    }

    /**
     * Neue Zeichen formatieren. Tastaturen ersetzen beim Schreiben oft das ganze Wort, wobei Android dessen Formatierung verliert:
     * daher vorher je Zeichen merken und danach wiederherstellen.
     */
    private final class Watcher implements TextWatcher {
        private final List<Map<String, Object>> old = new ArrayList<>();
        private int at, count;

        private Map<String, Object> look(Spanned t, int i) {
            Map<String, Object> m = new HashMap<>();
            for (String k : NoteStore.CHARS) { Object v = NoteStore.at(t, k, i); if (v != null) m.put(k, v); }
            return m;
        }

        @Override public void beforeTextChanged(CharSequence s, int start, int c, int after) {
            old.clear();
            if (loading || c > 200 || after == 0 || !(s instanceof Spanned)) return;
            for (int i = 0; i < c; i++) old.add(look((Spanned) s, start + i));
        }

        @Override public void onTextChanged(CharSequence s, int start, int before, int c) { at = start; count = c; }

        @Override public void afterTextChanged(Editable t) {
            if (loading) return;
            if (count > 0 && count <= 400 && (!old.isEmpty() || typing != null)) {
                Map<String, Object> run = null;
                int from = at;
                for (int i = 0; i <= count; i++) {
                    Map<String, Object> m = i == count ? null : i < old.size() ? old.get(i) : typing != null ? typing : old.isEmpty() ? run : old.get(old.size() - 1);
                    if (i > 0 && (m == null || !m.equals(run))) {
                        for (String k : NoteStore.CHARS) NoteStore.set(t, k, run == null ? null : run.get(k), from, at + i);
                        from = at + i;
                    }
                    run = m;
                }
            }
            typingAt = at + count;
            if (count > 0 && count - old.size() == 1 && t.charAt(at + count - 1) == '\n') enter(t, at + count - 1);
            changed();
        }

        /** Eingabetaste in einer Aufzählung: nächster Punkt; in einem leeren Punkt endet sie. */
        private void enter(Editable t, int nl) {
            int s = lineStart(nl);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(?:•|(\\d{1,6})\\.)  ").matcher(t.subSequence(s, nl));
            if (!m.find()) return;
            loading = true;
            if (m.end() == nl - s) t.delete(s, nl + 1);
            else t.insert(nl + 1, m.group(1) == null ? BULLET : (Integer.parseInt(m.group(1)) + 1) + ".  ");
            loading = false;
            typingAt = Math.max(0, text.getSelectionStart());
        }
    }

    // ------------------------------------------------------------------ Fokus

    private void toText() { text.requestFocus(View.FOCUS_DOWN); }

    @Override void focus() { list.list.requestFocus(); }

    @Override boolean back() {
        if (list.list.hasFocus()) return false;
        list.list.requestFocus();
        return true;
    }

    /** Bei offener Tastatur wird das Blatt kleiner, statt dass sie den Text verdeckt. */
    @Override void shown() {
        a.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
    }

    @Override void hidden() {
        a.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        save();
        Ui.hideKeyboard(text);
    }

    @Override void pause() { save(); }
}
