package linux;

import android.app.Dialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
/** Bildschirmtastatur für die Fernbedienung. */
public final class Osk {
    private static Dialog open;
    private static final String[][] ABC = {{"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "ß"}, {"q", "w", "e", "r", "t", "z", "u", "i", "o", "p", "ü"}, {"a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"}, {"⇧", "y", "x", "c", "v", "b", "n", "m", ",", ".", "-"}, {"#+=", "@", "/", ":", "Leer", "◄", "►", "⌫", "Fertig"}};
    private static final String[][] SYM = {{"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "€"}, {"!", "\"", "§", "$", "%", "&", "/", "(", ")", "=", "?"}, {"+", "*", "#", "'", "~", "<", ">", "|", "_", ";", "\\"}, {"[", "]", "{", "}", "^", "°", "`", "´", ",", ".", "-"}, {"abc", "@", "/", ":", "Leer", "◄", "►", "⌫", "Fertig"}};
    private static final String[][] NUM = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", "Fertig"}};

    public static boolean isOpen() { return open != null; }
    public static void close() { Dialog d = open; open = null; if (d != null) d.dismiss(); }

    public static void open(EditText e) {
        close();
        Dialog d = new Dialog(e.getContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        Keys k = new Keys(e, d);
        d.setContentView(k, new ViewGroup.LayoutParams(-1, -1));
        d.setOnDismissListener(x -> { if (open == d) open = null; });
        open = d;
        d.show();
        k.requestFocus();
    }

    private static final class Keys extends View {
        private final EditText e; private final Dialog d;
        private String[][] k;
        private boolean up;
        private int r = 1, c;
        private final float u;
        private final Paint p = new Paint(1);

        Keys(EditText e, Dialog d) {
            super(e.getContext());
            this.e = e; this.d = d;
            setFocusable(true);
            k = e.number() ? NUM : ABC;
            u = getResources().getDisplayMetrics().density;
            if (e.number()) r = 0;
        }
        private float w(String s) { return s.equals("Leer") ? 3.2f : s.equals("Fertig") ? k == NUM ? 1.4f : 1.8f : k == NUM ? 1.4f : 1; }
        private float rowW(String[] x) { float s = 0; for (String t : x) s += w(t) * 54 * u; return s; }
        private float mid(int row, int col) { float x = -rowW(k[row]) / 2; for (int i = 0; i < col; i++) x += w(k[row][i]) * 54 * u; return x + w(k[row][col]) * 27 * u; }
        private float top() { return getHeight() - k.length * 46 * u - 24 * u; }

        @Override protected void onDraw(Canvas g) {
            int W = getWidth(), H = getHeight();
            float t = top();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xF2101820);
            g.drawRect(0, t - 60 * u, W, H, p);
            // Vorschau des Textes: das Feld selbst kann verdeckt sein
            p.setColor(0xFF24323F);
            g.drawRoundRect(W / 2f - 300 * u, t - 50 * u, W / 2f + 300 * u, t - 14 * u, 4 * u, 4 * u, p);
            p.setTextSize(17 * u);
            p.setTextAlign(Paint.Align.LEFT);
            String s = e.getText().toString();
            int cur = Math.min(e.getSelectionStart(), s.length());
            if (e.secret()) s = "•".repeat(s.length());
            String a = s.substring(0, cur).replace('\n', '⏎'), b = s.substring(cur).replace('\n', '⏎');
            while (p.measureText(a) > 560 * u) a = a.substring(1);
            float x = W / 2f - 288 * u;
            p.setColor(s.isEmpty() ? 0xFF8191A0 : 0xFFFFFFFF);
            java.awt.Shape clip = g.g.getClip();
            g.clipRect(x, t - 50 * u, W / 2f + 290 * u, t - 14 * u);
            if (s.isEmpty()) g.drawText(e.getHint().toString(), x + 6 * u, t - 26 * u, p);
            else { g.drawText(a, x, t - 26 * u, p); g.drawText(b, x + p.measureText(a), t - 26 * u, p); }
            p.setColor(App.accent());
            g.drawRect(x + p.measureText(a), t - 44 * u, x + p.measureText(a) + 2 * u, t - 20 * u, p);
            g.g.setClip(clip);
            p.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < k.length; i++) for (int j = 0; j < k[i].length; j++) {
                float m = W / 2f + mid(i, j), hw = w(k[i][j]) * 27 * u, y = t + i * 46 * u;
                boolean on = i == r && j == c;
                p.setColor(on ? App.accent() : k[i][j].equals("⇧") && up ? 0xFF4A6378 : 0xFF2A3846);
                g.drawRoundRect(m - hw + 3 * u, y + 3 * u, m + hw - 3 * u, y + 43 * u, 5 * u, 5 * u, p);
                p.setColor(on ? App.onAccent() : 0xFFFFFFFF);
                String l = k[i][j];
                p.setTextSize((l.length() > 2 ? 14 : 18) * u);
                g.drawText(l.length() == 1 && up ? big(l) : l, m, y + 29 * u, p);
            }
        }
        private static String big(String s) { return s.equals("ß") ? "ß" : s.toUpperCase(java.util.Locale.GERMAN); }

        private void press() {
            String s = k[r][c];
            switch (s) {
                case "⇧": up = !up; break;
                case "#+=": k = SYM; break;
                case "abc": k = ABC; break;
                case "Leer": e.type(" "); break;
                case "◄": e.move(-1); break;
                case "►": e.move(1); break;
                case "⌫": e.back(); break;
                case "Fertig": d.dismiss(); e.done(); return;
                default: e.type(up ? big(s) : s); up = false;
            }
            invalidate();
        }
        @Override public boolean onKeyUp(int k, KeyEvent v) { return k != KeyEvent.KEYCODE_BACK; }
        @Override public boolean onKeyDown(int code, KeyEvent v) {
            invalidate();
            if (v.typed >= 32 && v.typed != 127) { e.type(String.valueOf(v.typed)); return true; }
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: c = (c + k[r].length - 1) % k[r].length; return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: c = (c + 1) % k[r].length; return true;
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: {
                    int n = (r + (code == KeyEvent.KEYCODE_DPAD_UP ? k.length - 1 : 1)) % k.length, b = 0;
                    float m = mid(r, c);
                    for (int i = 0; i < k[n].length; i++) if (Math.abs(mid(n, i) - m) < Math.abs(mid(n, b) - m)) b = i;
                    r = n; c = b;
                    return true;
                }
                case KeyEvent.KEYCODE_DEL: case KeyEvent.KEYCODE_MEDIA_REWIND: e.back(); return true;
                case KeyEvent.KEYCODE_FORWARD_DEL: e.del(); return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: d.dismiss(); e.done(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: if (v.getRepeatCount() == 0 || "⌫◄►".contains(k[r][c])) press(); return true;
                default: return false;
            }
        }
        @Override public boolean mouse(int x, int y, boolean lng) {
            float t = top();
            int i = (int) Math.floor((y - t) / (46 * u));
            if (y < t - 60 * u) { d.dismiss(); return true; }
            if (i >= 0 && i < k.length) for (int j = 0; j < k[i].length; j++) if (Math.abs(x - getWidth() / 2f - mid(i, j)) < w(k[i][j]) * 27 * u) { r = i; c = j; press(); return true; }
            return true;
        }
    }
}
