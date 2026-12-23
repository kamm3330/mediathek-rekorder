package android.view;

import android.graphics.Rect;
import java.util.ArrayList;

/** Nächste Ansicht in einer Richtung – gleiche Regeln wie auf Android (Strahl, dann gewichtete Entfernung). */
public class FocusFinder {
    private static final FocusFinder I = new FocusFinder();
    public static FocusFinder getInstance() { return I; }

    public View findNextFocus(ViewGroup root, View focused, int dir) {
        if (focused != null && dir != View.FOCUS_FORWARD && dir != View.FOCUS_BACKWARD) {
            int id = focused.nextId(dir);
            if (id != View.NO_ID) {
                View v = root.getRootView().findViewById(id);
                if (v != null && v.isShown() && v.canFocus()) return v;
            }
        }
        ArrayList<View> l = new ArrayList<>();
        root.addFocusables(l, dir);
        if (l.isEmpty()) return null;
        if (dir == View.FOCUS_FORWARD || dir == View.FOCUS_BACKWARD) {
            int i = l.indexOf(focused), n = l.size();
            return l.get(((i < 0 ? dir == View.FOCUS_FORWARD ? 0 : n - 1 : i + (dir == View.FOCUS_FORWARD ? 1 : -1)) + n) % n);
        }
        Rect f = new Rect();
        if (focused != null) {
            focused.getFocusedRect(f);
            root.offsetDescendantRectToMyCoords(focused, f);
        } else if (dir == View.FOCUS_RIGHT || dir == View.FOCUS_DOWN) f.set(root.getScrollX(), root.getScrollY(), root.getScrollX(), root.getScrollY());
        else f.set(root.getScrollX() + root.getWidth(), root.getScrollY() + root.getHeight(), root.getScrollX() + root.getWidth(), root.getScrollY() + root.getHeight());
        return best(root, l, f, focused, dir);
    }

    public View findNextFocusFromRect(ViewGroup root, Rect f, int dir) {
        ArrayList<View> l = new ArrayList<>();
        root.addFocusables(l, dir);
        return best(root, l, f, null, dir);
    }

    private static View best(ViewGroup root, ArrayList<View> l, Rect f, View focused, int dir) {
        Rect best = new Rect(f), o = new Rect();
        switch (dir) {
            case View.FOCUS_LEFT: best.offset(f.width() + 1, 0); break;
            case View.FOCUS_RIGHT: best.offset(-(f.width() + 1), 0); break;
            case View.FOCUS_UP: best.offset(0, f.height() + 1); break;
            default: best.offset(0, -(f.height() + 1));
        }
        View r = null;
        for (View v : l) {
            if (v == focused || v == root) continue;
            v.getFocusedRect(o);
            root.offsetDescendantRectToMyCoords(v, o);
            if (better(dir, f, o, best)) { best.set(o); r = v; }
        }
        return r;
    }

    private static boolean better(int d, Rect s, Rect a, Rect b) {
        if (!candidate(s, a, d)) return false;
        if (!candidate(s, b, d)) return true;
        if (beamBeats(d, s, a, b)) return true;
        if (beamBeats(d, s, b, a)) return false;
        return weighted(major(d, s, a), minor(d, s, a)) < weighted(major(d, s, b), minor(d, s, b));
    }
    private static boolean beamBeats(int d, Rect s, Rect a, Rect b) {
        boolean x = beams(d, s, a), y = beams(d, s, b);
        if (y || !x) return false;
        if (!toDir(d, s, b)) return true;
        if (d == View.FOCUS_LEFT || d == View.FOCUS_RIGHT) return true;
        return major(d, s, a) < majorFar(d, s, b);
    }
    private static long weighted(long ma, long mi) { return 13 * ma * ma + mi * mi; }
    private static boolean candidate(Rect s, Rect t, int d) {
        switch (d) {
            case View.FOCUS_LEFT: return (s.right > t.right || s.left >= t.right) && s.left > t.left;
            case View.FOCUS_RIGHT: return (s.left < t.left || s.right <= t.left) && s.right < t.right;
            case View.FOCUS_UP: return (s.bottom > t.bottom || s.top >= t.bottom) && s.top > t.top;
            default: return (s.top < t.top || s.bottom <= t.top) && s.bottom < t.bottom;
        }
    }
    private static boolean beams(int d, Rect a, Rect b) {
        return d == View.FOCUS_LEFT || d == View.FOCUS_RIGHT ? b.bottom > a.top && b.top < a.bottom : b.right > a.left && b.left < a.right;
    }
    private static boolean toDir(int d, Rect s, Rect t) {
        return d == View.FOCUS_LEFT ? s.left >= t.right : d == View.FOCUS_RIGHT ? s.right <= t.left : d == View.FOCUS_UP ? s.top >= t.bottom : s.bottom <= t.top;
    }
    private static int major(int d, Rect s, Rect t) {
        return Math.max(0, d == View.FOCUS_LEFT ? s.left - t.right : d == View.FOCUS_RIGHT ? t.left - s.right : d == View.FOCUS_UP ? s.top - t.bottom : t.top - s.bottom);
    }
    private static int majorFar(int d, Rect s, Rect t) {
        return Math.max(1, d == View.FOCUS_LEFT ? s.left - t.left : d == View.FOCUS_RIGHT ? t.right - s.right : d == View.FOCUS_UP ? s.top - t.top : t.bottom - s.bottom);
    }
    private static int minor(int d, Rect s, Rect t) {
        return d == View.FOCUS_LEFT || d == View.FOCUS_RIGHT ? Math.abs(s.top + s.height() / 2 - (t.top + t.height() / 2)) : Math.abs(s.left + s.width() / 2 - (t.left + t.width() / 2));
    }
}
