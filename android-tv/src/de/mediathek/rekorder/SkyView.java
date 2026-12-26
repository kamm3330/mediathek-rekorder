package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.KeyEvent;
import android.view.View;

import de.mediathek.rekorder.core.Astro;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Sternenhimmel über dem eingestellten Ort (winkeltreue Projektion um die Blickrichtung): Sterne bis 6 mag, Sternbilder,
 * Milchstraße, Sonne, Mond und Planeten. ◄ ► drehen, ▲▼ höher/tiefer blicken, Kanal ▲▼ Zoom.
 */
final class SkyView extends View {
    /** Sterndaten aus assets/sky.bin (tools/mksky.py). Vektoren im Äquatorsystem J2000. */
    static final class Data {
        int stars;
        float[] xyz, mag;
        int[] color;
        String[] name, bayer;
        final List<Con> cons = new ArrayList<>();
        float[] mw;
        int[] mwLevel;
    }

    static final class Con { String id, name; double[] v; float[][] lines; }

    /** Ein wählbares Objekt. body = Nummer in Astro.NAMES oder -1; v = J2000 für Sterne und Sternbilder. */
    static final class Target {
        final String name, kind;
        final int body;
        final double[] v;
        final float mag;
        Target(String name, String kind, int body, double[] v, float mag) { this.name = name; this.kind = kind; this.body = body; this.v = v; this.mag = mag; }
    }

    private static Data data;

    /** Im Hintergrund aufrufen (einmal je Prozess). */
    static synchronized Data data(Context c) throws Exception {
        if (data != null) return data;
        Data d = new Data();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(c.getAssets().open("sky.bin"), 65536))) {
            int n = d.stars = in.readInt();
            d.xyz = new float[n * 3];
            d.mag = new float[n];
            d.color = new int[n];
            d.name = new String[n];
            d.bayer = new String[n];
            for (int i = 0; i < n; i++) {
                put(d.xyz, i, in.readFloat(), in.readFloat());
                d.mag[i] = in.readShort() / 100f;
                d.color[i] = color(in.readShort() / 100f);
                d.name[i] = in.readUTF();
                d.bayer[i] = in.readUTF();
            }
            for (int k = in.readInt(); k > 0; k--) {
                Con x = new Con();
                x.id = in.readUTF();
                x.name = in.readUTF();
                float ra = in.readFloat(), dec = in.readFloat();
                x.v = Astro.vec(ra, dec);
                x.lines = new float[in.readInt()][];
                for (int l = 0; l < x.lines.length; l++) {
                    int m = in.readInt();
                    x.lines[l] = new float[m * 3];
                    for (int i = 0; i < m; i++) put(x.lines[l], i, in.readFloat(), in.readFloat());
                }
                d.cons.add(x);
            }
            int m = in.readInt();
            d.mw = new float[m * 3];
            d.mwLevel = new int[m];
            for (int i = 0; i < m; i++) {
                put(d.mw, i, in.readFloat(), in.readFloat());
                d.mwLevel[i] = in.readUnsignedByte();
            }
        }
        return data = d;
    }

    private static void put(float[] a, int i, float ra, float dec) {
        double[] v = Astro.vec(ra, dec);
        for (int k = 0; k < 3; k++) a[i * 3 + k] = (float) v[k];
    }

    /** Sternfarbe nach dem Farbindex B−V: blau, weiß, gelb, orange. */
    private static int color(float bv) {
        return bv < -0.05f ? 0xFFB4CCFF : bv < 0.3f ? 0xFFDCE6FF : bv < 0.6f ? 0xFFFFFDF4 : bv < 1f ? 0xFFFFF0CC : bv < 1.4f ? 0xFFFFDCA8 : 0xFFFFC38C;
    }

    private static final int[] BODY_COLOR = {0xFFFFE27A, 0xFFF4F1E4, 0xFFCFC6B8, 0xFFFFF6D8, 0xFFFF8A5C, 0xFFFFE3B8, 0xFFF2DC9A, 0xFFA8E8EE, 0xFF8FB0FF};

    private static final double D = Math.PI / 180;
    private Data sky;
    private String message = "Lädt …";
    /** Blickrichtung (Mitte) und Bildwinkel in Grad. */
    double az = 180, alt = 35, fov = 100;
    boolean showLines = true;
    double lat, lon;
    long time;
    Target target;
    /** Blickrichtung oder Zoom geändert. */
    Runnable onMove;
    private List<Astro.Body> bodies = new ArrayList<>();
    /** J2000 → Horizont, Datum → Horizont, Horizont → Kamera. */
    private double[] m2000 = new double[9], mDate = new double[9], prec = new double[9];
    private double cx, cy, scale;
    private final double[] cam = new double[9];
    private final float[] p = new float[2];
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG),
            glow = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private Bitmap blob;

    SkyView(Context c) {
        super(c);
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        line.setStyle(Paint.Style.STROKE);
        blob = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Paint q = new Paint();
        q.setShader(new RadialGradient(32, 32, 32, new int[]{0xFFB9C8E8, 0x66B9C8E8, 0x00B9C8E8}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        new Canvas(blob).drawRect(0, 0, 64, 64, q);
    }

    void set(Data d) { sky = d; message = ""; invalidate(); }

    void message(String m) { message = m; invalidate(); }

    boolean ready() { return sky != null; }

    Data sky() { return sky; }

    List<Astro.Body> bodies() { return bodies; }

    void setTime(long ms, double latDeg, double lonDeg) {
        time = ms;
        lat = latDeg * D;
        lon = lonDeg * D;
        double jd = Astro.jd(ms);
        prec = Astro.precession(jd);
        mDate = Astro.horizon(Astro.lst(jd, lon), lat);
        m2000 = Astro.mulM(mDate, prec);
        bodies = Astro.bodies(jd, lat, lon);
        invalidate();
    }

    /** Standort im Horizontsystem: {Azimut, Höhe} in Grad. */
    double[] where(Target t) {
        if (t.body >= 0) { Astro.Body b = bodies.get(t.body); return new double[]{b.az / D, b.alt / D}; }
        double[] h = Astro.mul(m2000, t.v);
        return new double[]{Astro.az(h) / D, Astro.alt(h) / D};
    }

    void lookAt(Target t) {
        target = t;
        double[] w = where(t);
        az = w[0];
        alt = Math.max(5, Math.min(90, w[1]));
        if (fov > 110) fov = 80;
        moved();
    }

    void whole() { az = 180; alt = 90; fov = 184; moved(); }

    void horizonView(double a) { az = a; alt = 35; fov = 100; moved(); }

    boolean isWhole() { return fov > 150; }

    void moved() {
        invalidate();
        if (onMove != null) onMove.run();
    }

    // ------------------------------------------------------------------ Tasten

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        double s = fov / 14 * (e.getRepeatCount() > 6 ? 1.8 : 1);
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: az = (az - s + 360) % 360; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: az = (az + s) % 360; break;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (alt >= 90) return e.getRepeatCount() > 0; // ganz oben: noch einmal ▲ = zu den Knöpfen
                alt = Math.min(90, alt + s);
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN: alt = Math.max(5, alt - s); break;
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_ZOOM_IN: fov = Math.max(15, fov / 1.25); break;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_ZOOM_OUT: fov = Math.min(184, fov * 1.25); break;
            default: return super.onKeyDown(k, e);
        }
        moved();
        return true;
    }

    /** Objekt, das der Bildmitte am nächsten ist (Planeten bevorzugt), oder null. */
    Target nearest() {
        if (sky == null) return null;
        double[] c = {Math.cos(alt * D) * Math.cos(az * D), Math.cos(alt * D) * Math.sin(az * D), Math.sin(alt * D)};
        double best = Math.cos(Math.min(25, fov / 6) * D);
        Target t = null;
        for (int i = 0; i < bodies.size(); i++) {
            double x = dot(c, Astro.mul(mDate, bodies.get(i).v));
            if (x > best) { best = x; t = body(i); }
        }
        if (t != null) return t;
        double score = -9;
        for (int i = 0; i < sky.stars && sky.mag[i] < 4.5f; i++) {
            if (sky.name[i].isEmpty() && sky.bayer[i].isEmpty()) continue;
            double x = dot(c, Astro.mul(m2000, vec(sky.xyz, i)));
            if (x < best) continue;
            double s = -Math.acos(Math.min(1, x)) / D / (fov / 6) - sky.mag[i] * .15; // hell und nah
            if (s > score) { score = s; t = star(i); }
        }
        return t;
    }

    Target body(int i) { return new Target(Astro.NAMES[i], i == 0 ? "Stern" : i == 1 ? "Erdmond" : "Planet", i, null, 0); }

    Target star(int i) {
        String b = sky.bayer[i], con = "";
        for (Con c : sky.cons) if (b.endsWith(" " + c.id)) con = c.name;
        return new Target(sky.name[i].isEmpty() ? b : sky.name[i], "Stern" + (con.isEmpty() ? "" : " im Sternbild " + con) + (sky.name[i].isEmpty() || b.isEmpty() ? "" : " (" + b + ")"),
                -1, vec(sky.xyz, i), sky.mag[i]);
    }

    private static double[] vec(float[] a, int i) { return new double[]{a[i * 3], a[i * 3 + 1], a[i * 3 + 2]}; }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    // ------------------------------------------------------------------ Zeichnen

    /** Kamera: rechts, oben, vorn als Zeilen im Horizontsystem. */
    private void camera() {
        double ca = Math.cos(az * D), sa = Math.sin(az * D), ch = Math.cos(alt * D), sh = Math.sin(alt * D);
        double[] m = {-sa, ca, 0, -sh * ca, -sh * sa, ch, ch * ca, ch * sa, sh};
        System.arraycopy(m, 0, cam, 0, 9);
        cx = getWidth() / 2.0;
        cy = getHeight() / 2.0;
        // Ganzer Himmel: der Kreis passt in die Höhe; sonst gilt der Bildwinkel für die Breite
        double half = isWhole() ? Math.min(getWidth(), getHeight()) / 2.0 : getWidth() / 2.0;
        scale = half / (2 * Math.tan(fov / 4 * D));
    }

    /** Punkt (x, y, z) mit Matrix k (System → Kamera) abbilden; false = zu weit hinter dem Betrachter. */
    private boolean project(double[] k, double x, double y, double z) {
        double f = k[6] * x + k[7] * y + k[8] * z;
        if (f < -0.9) return false;
        double q = 2 * scale / (1 + f);
        p[0] = (float) (cx + q * (k[0] * x + k[1] * y + k[2] * z));
        p[1] = (float) (cy - q * (k[3] * x + k[4] * y + k[5] * z));
        return true;
    }

    private boolean onScreen(float margin) { return p[0] > -margin && p[1] > -margin && p[0] < getWidth() + margin && p[1] < getHeight() + margin; }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float dp = getResources().getDisplayMetrics().density, zoom = (float) Math.max(1, Math.min(2.2, Math.sqrt(100 / fov)));
        label.setTextSize(12 * dp);
        if (sky == null || bodies.isEmpty()) {
            c.drawColor(0xFF05080F);
            label.setColor(0xFFB8C4CE);
            label.setTextAlign(Paint.Align.CENTER);
            c.drawText(message, w / 2f, h / 2f, label);
            return;
        }
        camera();
        double[] star = Astro.mulM(cam, m2000), date = Astro.mulM(cam, mDate);
        double sun = bodies.get(0).alt / D;
        // Himmelsfarbe nach Sonnenhöhe: Nacht, Dämmerung, Tag (dunkel gehalten, damit die Sterne immer zu sehen sind)
        int top = sun < 0 ? mix(0xFF1B3560, 0xFF03060E, -sun / 16) : mix(0xFF1B3560, 0xFF2A5C96, sun / 15);
        int low = sun < 0 ? mix(0xFF5A4A55, 0xFF0A1020, -sun / 16) : mix(0xFF5A4A55, 0xFF4F86B8, sun / 12);

        c.drawColor(isWhole() ? 0xFF000000 : 0xFF0B1410); // Boden
        path.reset();
        boolean first = true;
        for (int i = -178; i <= 178; i += 2) { // Horizontlinie, hinten herum geschlossen
            double a = (az + i) * D;
            if (!project(cam, Math.cos(a), Math.sin(a), 0)) {
                double q = 2 * scale / 0.1, s = Math.signum(i); // weit außerhalb des Bildes
                p[0] = (float) (cx + q * s);
                p[1] = (float) (cy - q);
            }
            if (first) path.moveTo(p[0], p[1]); else path.lineTo(p[0], p[1]);
            first = false;
        }
        path.close();
        float[] zen = new float[2];
        project(cam, 0, 0, 1);
        zen[0] = p[0];
        zen[1] = p[1];
        project(cam, Math.cos(az * D), Math.sin(az * D), 0);
        float rad = (float) Math.max(10, Math.hypot(p[0] - zen[0], p[1] - zen[1]));
        fill.setShader(new RadialGradient(zen[0], zen[1], rad, new int[]{top, top, low}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        fill.setAlpha(255);
        c.drawPath(path, fill);
        fill.setShader(null);
        c.save();
        c.clipPath(path);

        // Milchstraße
        double bright = Math.max(0, Math.min(1, (-sun - 2) / 12));
        if (bright > 0) {
            float r = (float) (scale * 5.2 * D);
            for (int i = 0; i < sky.mwLevel.length; i++) {
                if (!project(star, sky.mw[i * 3], sky.mw[i * 3 + 1], sky.mw[i * 3 + 2]) || !onScreen(r)) continue;
                glow.setAlpha((int) (bright * Math.min(70, 9 + sky.mwLevel[i] / 5)));
                c.drawBitmap(blob, null, new RectF(p[0] - r, p[1] - r, p[0] + r, p[1] + r), glow);
            }
        }

        // Sternbilder
        if (showLines) {
            line.setColor(0x665E8FC8);
            line.setStrokeWidth(1.2f * dp);
            for (Con k : sky.cons) for (float[] l : k.lines) {
                float px = 0, py = 0;
                boolean ok = false;
                for (int i = 0; i < l.length / 3; i++) {
                    boolean now = project(star, l[i * 3], l[i * 3 + 1], l[i * 3 + 2]);
                    if (now && ok && Math.hypot(p[0] - px, p[1] - py) < 3 * w) c.drawLine(px, py, p[0], p[1], line);
                    px = p[0];
                    py = p[1];
                    ok = now;
                }
            }
        }

        // Sterne: Größe nach Helligkeit
        float limit = (float) (fov > 150 ? 4.8 : fov > 70 ? 5.5 : 6.1), nameLimit = (float) (fov > 150 ? 1.3 : fov > 70 ? 2.1 : fov > 40 ? 3 : 6);
        label.setTextAlign(Paint.Align.LEFT);
        label.setTextSize(11 * dp);
        for (int i = 0; i < sky.stars && sky.mag[i] <= limit; i++) {
            if (!project(star, sky.xyz[i * 3], sky.xyz[i * 3 + 1], sky.xyz[i * 3 + 2]) || !onScreen(10)) continue;
            float m = sky.mag[i], r = Math.max(.55f, 3.1f - m * .5f) * dp * .8f * zoom;
            fill.setColor(sky.color[i]);
            fill.setAlpha((int) Math.max(80, Math.min(255, 300 - m * 34)));
            c.drawCircle(p[0], p[1], r, fill);
            if (m < 1.6f) {
                fill.setAlpha(40);
                c.drawCircle(p[0], p[1], r * 2.4f, fill);
            }
            if (m <= nameLimit) {
                String n = sky.name[i].isEmpty() ? fov < 40 ? sky.bayer[i].split(" ")[0] : "" : sky.name[i];
                label.setColor(0xB3C9D6E6);
                if (!n.isEmpty()) c.drawText(n, p[0] + r + 3 * dp, p[1] + 4 * dp, label);
            }
        }
        if (showLines) {
            label.setTextAlign(Paint.Align.CENTER);
            label.setTextSize((isWhole() ? 10 : 13) * dp);
            label.setColor(0x997FB2EA);
            for (Con k : sky.cons) if (project(star, k.v[0], k.v[1], k.v[2]) && onScreen(0)) c.drawText(k.name, p[0], p[1], label);
        }

        // Neptun … Sonne, damit die hellen Körper oben liegen
        label.setTextSize(13 * dp);
        label.setTextAlign(Paint.Align.LEFT);
        for (int i = bodies.size() - 1; i >= 0; i--) {
            Astro.Body b = bodies.get(i);
            if (!project(date, b.v[0], b.v[1], b.v[2]) || !onScreen(40 * dp)) continue;
            float r = (i == 0 ? 11 : i == 1 ? 10 : Math.max(2.2f, (float) (4.2 - b.mag * .45))) * dp * (i < 2 ? 1 : zoom);
            fill.setColor(BODY_COLOR[i]);
            if (i == 0) {
                fill.setAlpha(50);
                c.drawCircle(p[0], p[1], r * 2, fill);
            }
            fill.setAlpha(255);
            float x = p[0], y = p[1];
            if (i == 1) moon(c, b, x, y, r, date); else c.drawCircle(x, y, r, fill);
            if (i == 6) { // Saturn mit Ring
                line.setColor(BODY_COLOR[6]);
                line.setStrokeWidth(1.3f * dp);
                c.drawOval(x - r * 2, y - r * .7f, x + r * 2, y + r * .7f, line);
            }
            label.setColor(0xFFFFE9B0);
            if (i < 7 || fov < 60) c.drawText(b.name, x + r + 5 * dp, y + 5 * dp, label);
        }
        c.restore();

        // Horizont mit Himmelsrichtungen
        line.setColor(0xFF6E8B74);
        line.setStrokeWidth(1.5f * dp);
        c.drawPath(path, line);
        String[] dir = {"N", "NO", "O", "SO", "S", "SW", "W", "NW"};
        label.setTextAlign(Paint.Align.CENTER);
        label.setFakeBoldText(true);
        for (int i = 0; i < 8; i++) {
            double below = isWhole() ? 0.1 : -0.035; // ganzer Himmel: innerhalb des Kreises
            if (!project(cam, Math.cos(i * 45 * D), Math.sin(i * 45 * D), below)) continue;
            label.setTextSize((i % 2 == 0 ? 17 : 13) * dp);
            label.setColor(i % 2 == 0 ? 0xFFFFC94A : 0xFFD0B070);
            c.drawText(dir[i], p[0], p[1] + (isWhole() ? 5 : 14) * dp, label);
        }
        label.setFakeBoldText(false);

        if (target != null) { // Marke um das gewählte Objekt
            boolean ok;
            if (target.body >= 0) { double[] v = bodies.get(target.body).v; ok = project(date, v[0], v[1], v[2]); }
            else ok = project(star, target.v[0], target.v[1], target.v[2]);
            if (ok) {
                line.setColor(Ui.ACCENT);
                line.setStrokeWidth(2 * dp);
                c.drawCircle(p[0], p[1], 18 * dp, line);
                label.setTextSize(14 * dp);
                label.setTextAlign(Paint.Align.CENTER);
                label.setColor(Ui.ACCENT);
                c.drawText(target.name + "  " + Math.round(where(target)[1]) + "°", p[0], p[1] - 24 * dp, label);
            }
        }
        if (isFocused()) {
            line.setColor(0x55FFFFFF);
            line.setStrokeWidth(dp);
            c.drawLine(w / 2f - 7 * dp, h / 2f, w / 2f + 7 * dp, h / 2f, line);
            c.drawLine(w / 2f, h / 2f - 7 * dp, w / 2f, h / 2f + 7 * dp, line);
            line.setColor(Ui.ACCENT);
            line.setStrokeWidth(2 * dp);
            c.drawRect(dp, dp, w - dp, h - dp, line);
        }
    }

    /** Mond mit richtiger Phase; die helle Seite zeigt zur Sonne. */
    private void moon(Canvas c, Astro.Body b, float x, float y, float r, double[] date) {
        fill.setColor(0xFF3A3D45);
        c.drawCircle(x, y, r, fill);
        // Richtung zur Sonne im Bild: ein kleines Stück auf dem Großkreis zur Sonne
        double[] s = bodies.get(0).v, v = {b.v[0] + s[0] * .01, b.v[1] + s[1] * .01, b.v[2] + s[2] * .01};
        double l = Math.sqrt(dot(v, v));
        float ang = 0;
        if (project(date, v[0] / l, v[1] / l, v[2] / l)) ang = (float) Math.toDegrees(Math.atan2(p[1] - y, p[0] - x));
        c.save();
        c.rotate(ang, x, y);
        Path q = new Path();
        float k = (float) (1 - 2 * b.lit) * r; // Lage der Schattengrenze: +r Neumond, −r Vollmond
        q.arcTo(new RectF(x - r, y - r, x + r, y + r), -90, 180, true);
        for (int i = 0; i <= 20; i++) {
            double t = Math.PI / 2 - Math.PI * i / 20;
            q.lineTo((float) (x + k * Math.cos(t)), (float) (y + r * Math.sin(t)));
        }
        q.close();
        fill.setColor(BODY_COLOR[1]);
        c.drawPath(q, fill);
        c.restore();
    }
}
