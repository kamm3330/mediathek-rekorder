package android.widget;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import linux.*;
import java.util.*;
/** Eingabefeld: echte Tastatur schreibt direkt, OK auf der Fernbedienung öffnet die Bildschirmtastatur. */
public class EditText extends TextView {
    private int cur, type = InputType.TYPE_CLASS_TEXT, hintColor = 0xFF888888, scrollTextX, scrollTextY, ime;
    private String hint = "";
    private final List<TextWatcher> watch = new ArrayList<>();
    private OnEditorActionListener action;
    private boolean typed, allOnFocus, selAll;
    private boolean blink = true;
    private final Runnable blinker = new Runnable() { @Override public void run() { blink = !blink; invalidate(); if (isFocused()) postDelayed(this, 500); } };

    private final class Ed implements Editable {
        @Override public int length() { return text.length(); }
        @Override public char charAt(int i) { return text.charAt(i); }
        @Override public CharSequence subSequence(int a, int b) { return text.subSequence(a, b); }
        @Override public String toString() { return text.toString(); }
        @Override public Editable append(CharSequence s) { change(text.length(), text.length(), s.toString()); return this; }
        @Override public void clear() { change(0, text.length(), ""); }
        @Override public Editable replace(int a, int b, CharSequence s) { change(a, b, s.toString()); return this; }
    }
    private final Ed ed = new Ed();

    public EditText(Context c) { super(c); focusable = clickable = true; gravity = Gravity.CENTER_VERTICAL | Gravity.LEFT; }
    @Override public Editable getText() { return ed; }
    @Override public void setText(CharSequence s) { String n = s == null ? "" : s.toString(); change(0, text.length(), n); cur = 0; scrollTextX = scrollTextY = 0; }
    @Override public void append(CharSequence s) { change(text.length(), text.length(), s.toString()); }
    public void setHint(CharSequence h) { hint = h == null ? "" : h.toString(); dirtyText(); }
    public CharSequence getHint() { return hint; }
    public void setHintTextColor(int c) { hintColor = c; }
    public void setInputType(int t) { type = t; if ((t & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) single = false; dirtyText(); }
    public int getInputType() { return type; }
    public void setImeOptions(int o) { ime = o; }
    public int getImeOptions() { return ime; }
    public void setSelectAllOnFocus(boolean b) { allOnFocus = b; }
    public void setSelection(int i) { cur = Math.max(0, Math.min(text.length(), i)); selAll = false; follow(); invalidate(); }
    public void setSelection(int a, int b) { setSelection(b); selAll = a == 0 && b == text.length() && b > 0; }
    public void selectAll() { setSelection(0, text.length()); }
    public int getSelectionStart() { return cur; }
    public int getSelectionEnd() { return cur; }
    public void setOnEditorActionListener(OnEditorActionListener l) { action = l; }
    public void addTextChangedListener(TextWatcher w) { watch.add(w); }
    public void removeTextChangedListener(TextWatcher w) { watch.remove(w); }
    public void setCursorVisible(boolean b) { }
    public void setShowSoftInputOnFocus(boolean b) { }
    public void setHorizontallyScrolling(boolean b) { }
    public boolean multi() { return !single && (type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0; }
    public boolean number() { return (type & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER; }
    public boolean secret() {
        int v = type & (InputType.TYPE_MASK_VARIATION | InputType.TYPE_MASK_CLASS);
        return v == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD) || v == (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }
    @Override protected CharSequence shownText() { return secret() ? "•".repeat(text.length()) : text; }
    @Override protected int extraW() { return Math.max(0, (int) font().width(hint)) + 4; }

    private void change(int a, int b, String s) {
        String old = text.toString();
        if (old.substring(a, b).equals(s)) { cur = a + s.length(); return; }
        for (TextWatcher w : new ArrayList<>(watch)) w.beforeTextChanged(old, a, b - a, s.length());
        text = old.substring(0, a) + s + old.substring(b);
        cur = a + s.length();
        selAll = false;
        dirtyText();
        for (TextWatcher w : new ArrayList<>(watch)) w.onTextChanged(text, a, b - a, s.length());
        for (TextWatcher w : new ArrayList<>(watch)) w.afterTextChanged(ed);
        follow();
    }
    /** Zeichen an der Schreibmarke einfügen. */
    public void type(String s) {
        if (!enabled) return;
        if (selAll) { change(0, text.length(), s); return; }
        change(cur, cur, s);
    }
    public void back() {
        if (selAll) { change(0, text.length(), ""); return; }
        if (cur > 0) { int n = Character.charCount(text.toString().codePointBefore(cur)); change(cur - n, cur, ""); }
    }
    public void del() { if (selAll) back(); else if (cur < text.length()) { int c = cur; change(cur, cur + Character.charCount(text.toString().codePointAt(cur)), ""); cur = c; } }
    public void move(int d) { setSelection(cur + d); }

    /** Eingabe fertig: Aktion der App, sonst nächstes Feld. */
    public void done() {
        int a = ime & EditorInfo.IME_MASK_ACTION;
        if (action != null && action.onEditorAction(this, a == 0 ? EditorInfo.IME_ACTION_DONE : a, null)) return;
        if (a == EditorInfo.IME_ACTION_NEXT) { View n = focusSearch(FOCUS_DOWN); if (n != null) n.requestFocus(FOCUS_DOWN); }
    }

    private float width() { return getWidth() - pl - pr; }
    private void follow() {
        if (getWidth() == 0) return;
        TextBlock b = block(single ? Float.MAX_VALUE / 4 : width());
        TextBlock.Line l = b.lines.get(b.lineOf(cur));
        if (single) {
            int x = (int) font().width(shownText(), 0, Math.min(cur, shownText().length())), w = (int) width();
            int full = (int) font().width(shownText());
            scrollTextX = Math.max(0, Math.min(scrollTextX, Math.max(0, full + 4 - w)));
            if (x - scrollTextX > w - 4) scrollTextX = x - w + 4;
            if (x < scrollTextX) scrollTextX = x;
        } else {
            int h = getHeight() - pt - pb, y = (int) b.top(b.lineOf(cur)), s = (int) b.step();
            if (y + s - scrollTextY > h) scrollTextY = y + s - h;
            if (y < scrollTextY) scrollTextY = y;
            scrollTextY = Math.max(0, Math.min(scrollTextY, Math.max(0, (int) b.height() - h)));
        }
    }
    @Override protected void onMeasure(int ws, int hs) { super.onMeasure(ws, hs); }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { follow(); }
    @Override protected void onFocusChanged(boolean f, int dir, Rect prev) {
        typed = false;
        blink = true;
        removeCallbacks(blinker);
        if (f) { postDelayed(blinker, 500); if (allOnFocus) selectAll(); else if (single) cur = text.length(); follow(); } else selAll = false;
        super.onFocusChanged(f, dir, prev);
    }

    @Override protected void onDraw(Canvas c) {
        java.awt.Shape clip = c.g.getClip();
        c.clipRect(pl - 2, pt / 2f, getWidth() - pr + 4, getHeight() - pb / 2f);
        Fonts f = font();
        TextBlock b = text.length() == 0 ? new TextBlock(hint, f, single ? Float.MAX_VALUE / 4 : width(), Integer.MAX_VALUE, null, incPad, mul, add) : block(single ? Float.MAX_VALUE / 4 : width());
        float x = pl - scrollTextX, y = (b.height() < getHeight() - pt - pb ? textTop(b) : pt) - scrollTextY;
        if (selAll && isFocused()) { c.g.setPaint(new java.awt.Color(0x8033B5E5, true)); c.g.fillRect(pl, (int) y, (int) Math.min(width(), b.maxWidth()), (int) b.height()); }
        b.draw(c, x, y, Math.max(width(), 1), 0, text.length() == 0 ? hintColor : getCurrentTextColor(), null);
        if (isFocused() && blink) {
            TextBlock t = text.length() == 0 ? b : block(single ? Float.MAX_VALUE / 4 : width());
            int i = text.length() == 0 ? 0 : t.lineOf(cur);
            float cx = text.length() == 0 ? x : x + f.width(shownText(), t.lines.get(i).start, cur), cy = y + t.top(i);
            c.g.setPaint(new java.awt.Color(getCurrentTextColor(), true));
            c.g.fill(new java.awt.geom.Rectangle2D.Float(cx, cy, Math.max(2, size / 14), t.step()));
        }
        c.g.setClip(clip);
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (!enabled) return super.onKeyDown(k, e);
        if (e.typed >= 32 && e.typed != 127) { typed = true; type(String.valueOf(e.typed)); return true; }
        switch (k) {
            case KeyEvent.KEYCODE_DEL: typed = true; back(); return true;
            case KeyEvent.KEYCODE_FORWARD_DEL: typed = true; del(); return true;
            case KeyEvent.KEYCODE_MOVE_HOME: setSelection(0); return true;
            case KeyEvent.KEYCODE_MOVE_END: setSelection(text.length()); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (cur == 0) return false; move(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (cur >= text.length()) return false; move(1); return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: {
                if (single) return false;
                TextBlock b = block(width());
                int l = b.lineOf(cur), n = l + (k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
                if (n < 0 || n >= b.lines.size()) return false;
                float x = font().width(text, b.lines.get(l).start, cur);
                TextBlock.Line t = b.lines.get(n);
                int p = t.start;
                while (p < t.end && font().width(text, t.start, p + 1) <= x + 1) p++;
                setSelection(p);
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (e.getRepeatCount() > 0) return true;
                if (typed && multi()) type("\n"); else setPressed(true);
                return true;
            default: return super.onKeyDown(k, e);
        }
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_SPACE) return true;
        if (KeyEvent.confirm(k)) {
            boolean p = pressed;
            unpress();
            if (!p) return true;
            if (typed) done(); else Osk.open(this);
            return true;
        }
        return super.onKeyUp(k, e);
    }
    @Override public boolean mouse(int x, int y, boolean lng) { requestFocus(); return true; }
}
