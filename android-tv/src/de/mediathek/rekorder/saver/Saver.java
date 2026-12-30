package de.mediathek.rekorder.saver;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Ein Bildschirmschoner: zeichnet Bild für Bild auf eine Fläche. Ideen nach den Klassikern aus XScreenSaver, Code eigenständig. */
abstract class Saver {
    final Random rnd = new Random();
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    int w, h;
    /** Bilder pro Sekunde; aufwendige Schoner begnügen sich mit weniger. */
    int fps = 60;

    final void size(int w, int h) {
        this.w = w;
        this.h = h;
        init();
    }

    abstract void init();

    /** dt in Sekunden (höchstens 0,1). */
    abstract void draw(Canvas c, float dt);

    void release() { }

    private float credit;

    /** Wie viele Schritte jetzt fällig sind bei perSec Schritten je Sekunde. */
    final int ticks(float dt, float perSec, int max) {
        credit = Math.min(max, credit + dt * perSec);
        int n = (int) credit;
        credit -= n;
        return n;
    }

    float r(float a, float b) { return a + rnd.nextFloat() * (b - a); }

    static int hsv(float hue, float s, float v) { return Color.HSVToColor(new float[]{((hue % 360) + 360) % 360, s, v}); }

    static int alpha(int c, float a) { return c & 0xFFFFFF | (int) (Math.max(0, Math.min(1, a)) * 255) << 24; }

    /** Schoner, die ihr Bild nach und nach aufbauen, malen auf eine kleinere Fläche (üblich: halb so groß). */
    abstract static class Painted extends Saver {
        Bitmap bmp;
        Canvas on;
        int bw, bh;
        private final Paint copy = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Rect dst = new Rect();
        /** Ausblenden am Ende (1 = voll sichtbar). */
        float fade = 1;
        int div = 2;
        /** Kanten beim Vergrößern scharf lassen. */
        boolean sharp;
        /** Restzeit, in der das fertige Bild stehen bleibt; danach ausblenden und neu anfangen. */
        float rest;

        /** true = das Bild steht nur noch. */
        final boolean resting(float dt) {
            if (rest <= 0) return false;
            rest -= dt;
            if (rest < 1) fade = rest;
            if (rest <= 0) restart();
            return true;
        }

        @Override void init() {
            bw = Math.max(1, w / div);
            bh = Math.max(1, h / div);
            copy.setFilterBitmap(!sharp);
            if (bmp != null) bmp.recycle();
            bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            on = new Canvas(bmp);
            dst.set(0, 0, w, h);
            restart();
        }

        final void restart() {
            fade = 1;
            rest = 0;
            on.drawColor(Color.BLACK);
            begin();
        }

        abstract void begin();

        abstract void step(float dt);

        @Override void draw(Canvas c, float dt) {
            step(dt);
            copy.setAlpha((int) (255 * Math.max(0, Math.min(1, fade))));
            c.drawBitmap(bmp, null, dst, copy);
        }

        @Override void release() {
            if (bmp != null) bmp.recycle();
            bmp = null;
        }
    }

    // ------------------------------------------------------------------ Matrix

    static final class Matrix extends Saver {
        private static final String CHARS = "ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄﾅﾆﾇﾈﾉﾊﾋﾌﾍﾎﾏﾐﾑﾒﾓﾔﾕﾖﾗﾘﾙﾚﾛﾜ0123456789:=*+<>";
        private float cell;
        private float[] y, speed;
        private int[] len;
        private char[][] txt;
        private final char[] one = new char[1];
        private float swap;

        { fps = 30; }

        @Override void init() {
            cell = h / 34f;
            int cols = (int) (w / cell) + 1, rows = 36;
            y = new float[cols]; speed = new float[cols]; len = new int[cols];
            txt = new char[cols][rows];
            for (int i = 0; i < cols; i++) {
                for (int j = 0; j < rows; j++) txt[i][j] = any();
                drop(i);
                y[i] = r(-20, 34);
            }
            paint.setTypeface(Typeface.MONOSPACE);
            paint.setTextSize(cell * 0.95f);
            paint.setTextAlign(Paint.Align.CENTER);
        }

        private char any() { return CHARS.charAt(rnd.nextInt(CHARS.length())); }

        private void drop(int i) { y[i] = r(-14, 0); speed[i] = r(6, 20); len[i] = 7 + rnd.nextInt(13); }

        @Override void draw(Canvas c, float dt) {
            swap += dt * txt.length * 1.5f;
            for (; swap >= 1; swap--) { char[] t = txt[rnd.nextInt(txt.length)]; t[rnd.nextInt(t.length)] = any(); }
            for (int i = 0; i < y.length; i++) {
                y[i] += speed[i] * dt;
                int head = (int) Math.floor(y[i]);
                if (head - len[i] > 34) { drop(i); continue; }
                for (int k = 0; k < len[i]; k++) {
                    int row = head - k;
                    if (row < 0 || row > 34) continue;
                    float f = 1 - k / (float) len[i];
                    paint.setColor(k == 0 ? 0xFFD8FFE0 : Color.rgb((int) (30 * f), (int) (60 + 180 * f), (int) (50 * f)));
                    if (k > 0) paint.setAlpha((int) (255 * Math.min(1, f * 1.4f)));
                    one[0] = txt[i][row % txt[i].length];
                    c.drawText(one, 0, 1, (i + 0.5f) * cell, (row + 0.85f) * cell, paint);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Sternenflug

    static final class Stars extends Saver {
        private static final int N = 420;
        private final float[] x = new float[N], y = new float[N], z = new float[N];
        private final int[] col = new int[N];
        private float t;

        @Override void init() { for (int i = 0; i < N; i++) star(i, r(0.05f, 1)); }

        private void star(int i, float depth) {
            x[i] = r(-1, 1); y[i] = r(-1, 1); z[i] = depth;
            col[i] = new int[]{0xFFFFFF, 0xFFFFFF, 0xCFE0FF, 0xFFE9C4, 0xFFD0C0, 0xBFD4FF}[rnd.nextInt(6)];
        }

        @Override void draw(Canvas c, float dt) {
            t += dt;
            float v = 0.16f + 0.08f * (float) Math.sin(t * 0.15f), cx = w / 2f, cy = h / 2f, roll = (float) Math.sin(t * 0.05f) * 0.8f;
            float cs = (float) Math.cos(roll), sn = (float) Math.sin(roll), s = w * 0.42f;
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < N; i++) {
                float old = z[i];
                z[i] -= v * dt;
                if (z[i] <= 0.02f) { star(i, 1); continue; }
                float px = x[i] * cs - y[i] * sn, py = x[i] * sn + y[i] * cs;
                float ax = cx + px / z[i] * s * 0.5f, ay = cy + py / z[i] * s * 0.5f;
                if (ax < -20 || ay < -20 || ax > w + 20 || ay > h + 20) { star(i, r(0.8f, 1)); continue; }
                float b = 1 - z[i], tail = Math.min(1, old + v * 0.045f);
                paint.setColor(alpha(col[i] | 0xFF000000, Math.min(1, b * 1.5f)));
                paint.setStrokeWidth(1.2f + b * b * w / 400f);
                c.drawLine(cx + px / tail * s * 0.5f, cy + py / tail * s * 0.5f, ax + 0.1f, ay, paint);
            }
        }
    }

    // ------------------------------------------------------------------ Linien (wie „Mystify“/Qix)

    static final class Lines extends Saver {
        private static final int SHAPES = 2, POINTS = 4, TRAIL = 14;
        private final float[][] p = new float[SHAPES][POINTS * 2], v = new float[SHAPES][POINTS * 2];
        private final List<float[]>[] trail = trails();
        private float hue, next;

        @SuppressWarnings("unchecked") private static List<float[]>[] trails() { return new List[]{new ArrayList<float[]>(), new ArrayList<float[]>()}; }

        @Override void init() {
            hue = r(0, 360);
            for (int s = 0; s < SHAPES; s++) {
                trail[s].clear();
                for (int i = 0; i < POINTS * 2; i++) {
                    p[s][i] = r(0, i % 2 == 0 ? w : h);
                    v[s][i] = r(0.12f, 0.3f) * w * (rnd.nextBoolean() ? 1 : -1);
                }
            }
        }

        @Override void draw(Canvas c, float dt) {
            hue += dt * 12;
            next += dt;
            boolean keep = next > 0.045f;
            if (keep) next = 0;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(w / 700f);
            for (int s = 0; s < SHAPES; s++) {
                for (int i = 0; i < POINTS * 2; i++) {
                    float max = i % 2 == 0 ? w : h;
                    p[s][i] += v[s][i] * dt;
                    if (p[s][i] < 0) { p[s][i] = 0; v[s][i] = r(0.12f, 0.3f) * w; }
                    if (p[s][i] > max) { p[s][i] = max; v[s][i] = -r(0.12f, 0.3f) * w; }
                }
                if (keep) { trail[s].add(p[s].clone()); if (trail[s].size() > TRAIL) trail[s].remove(0); }
                int n = trail[s].size();
                for (int k = 0; k <= n; k++) {
                    float[] q = k == n ? p[s] : trail[s].get(k);
                    paint.setColor(alpha(hsv(hue + s * 150 + k * 4, 0.85f, 1), (k + 1f) / (n + 1)));
                    for (int i = 0; i < POINTS; i++) { int j = (i + 1) % POINTS; c.drawLine(q[i * 2], q[i * 2 + 1], q[j * 2], q[j * 2 + 1], paint); }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Feuerwerk

    static final class Fireworks extends Saver {
        private static final class Spark { float x, y, vx, vy, life, max; int col; }
        private static final class Rocket { float x, y, vx, vy, fuse; int col; }
        private final List<Spark> sparks = new ArrayList<>();
        private final List<Rocket> rockets = new ArrayList<>();
        private float wait;

        @Override void init() { sparks.clear(); rockets.clear(); }

        @Override void draw(Canvas c, float dt) {
            wait -= dt;
            if (wait <= 0 && sparks.size() < 700) {
                wait = r(0.4f, 1.6f);
                Rocket k = new Rocket();
                k.x = r(0.15f, 0.85f) * w; k.y = h; k.vx = r(-0.05f, 0.05f) * w; k.vy = -r(0.62f, 0.86f) * h; k.fuse = r(1.1f, 1.6f); k.col = hsv(r(0, 360), 0.8f, 1);
                rockets.add(k);
            }
            float g = h * 0.38f;
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = rockets.size() - 1; i >= 0; i--) {
                Rocket k = rockets.get(i);
                k.x += k.vx * dt; k.y += k.vy * dt; k.vy += g * dt; k.fuse -= dt;
                paint.setColor(0xFFFFE0A0);
                paint.setStrokeWidth(w / 480f);
                c.drawLine(k.x, k.y, k.x - k.vx * 0.05f, k.y - k.vy * 0.05f, paint);
                if (k.fuse > 0) continue;
                rockets.remove(i);
                burst(k);
            }
            float drag = (float) Math.pow(0.35, dt);
            for (int i = sparks.size() - 1; i >= 0; i--) {
                Spark s = sparks.get(i);
                s.life -= dt;
                if (s.life <= 0) { sparks.set(i, sparks.get(sparks.size() - 1)); sparks.remove(sparks.size() - 1); continue; }
                s.vx *= drag; s.vy = s.vy * drag + g * 0.35f * dt; s.x += s.vx * dt; s.y += s.vy * dt;
                float f = s.life / s.max;
                paint.setColor(alpha(s.col, f * 1.4f));
                paint.setStrokeWidth(w / 640f * (0.6f + f));
                c.drawLine(s.x, s.y, s.x - s.vx * 0.06f, s.y - s.vy * 0.06f, paint);
            }
        }

        private void burst(Rocket k) {
            int n = 70 + rnd.nextInt(70), second = rnd.nextInt(3) == 0 ? hsv(r(0, 360), 0.7f, 1) : k.col;
            float power = r(0.16f, 0.32f) * w;
            boolean ring = rnd.nextInt(4) == 0;
            for (int i = 0; i < n; i++) {
                Spark s = new Spark();
                double a = rnd.nextDouble() * Math.PI * 2;
                float v = power * (ring ? r(0.9f, 1) : (float) Math.sqrt(rnd.nextFloat()));
                s.x = k.x; s.y = k.y; s.vx = (float) Math.cos(a) * v + k.vx; s.vy = (float) Math.sin(a) * v;
                s.life = s.max = r(1.1f, 2.4f); s.col = i % 2 == 0 ? k.col : second;
                sparks.add(s);
            }
        }
    }

    // ------------------------------------------------------------------ Plasma

    static final class Plasma extends Saver {
        private static final int PW = 160, PH = 90;
        private final int[] px = new int[PW * PH], pal = new int[1024];
        private final float[] sin = new float[2048];
        private Bitmap b;
        private float t = rnd.nextFloat() * 1000, hue = rnd.nextFloat() * 360;
        private final Paint soft = new Paint(Paint.FILTER_BITMAP_FLAG);

        { fps = 30; }

        @Override void init() {
            if (b == null) b = Bitmap.createBitmap(PW, PH, Bitmap.Config.ARGB_8888);
            for (int i = 0; i < sin.length; i++) sin[i] = (float) Math.sin(i * 2 * Math.PI / sin.length);
        }

        private float s(float x) { return sin[(int) (x * 326f) & 2047]; } // 2048 / 2π

        @Override void draw(Canvas c, float dt) {
            t += dt * 0.5f;
            hue += dt * 5;
            for (int i = 0; i < pal.length; i++) {
                float f = i / 1024f;
                pal[i] = hsv(hue + 140 * s(f * 6.283f + 10), 0.85f, 0.45f + 0.35f * s(f * 12.566f + 20));
            }
            float cx = PW / 2f + 50 * s(t * 0.7f + 50), cy = PH / 2f + 30 * s(t * 0.9f + 50);
            for (int y = 0; y < PH; y++) for (int x = 0; x < PW; x++) {
                float d = (float) Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy));
                float v = s(x * 0.06f + t + 50) + s(y * 0.08f - t * 0.8f + 1000) + s((x + y) * 0.045f + t * 0.6f + 50) + s(d * 0.09f - t * 1.3f + 2000);
                px[y * PW + x] = pal[(int) ((v + 4) * 127.9f) & 1023];
            }
            b.setPixels(px, 0, PW, 0, 0, PW, PH);
            c.drawBitmap(b, null, new Rect(0, 0, w, h), soft);
        }

        @Override void release() { if (b != null) b.recycle(); b = null; }
    }

    // ------------------------------------------------------------------ Uhr

    static final class Clock extends Saver {
        private float x, y, vx, vy, hue = rnd.nextFloat() * 360;
        private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.GERMAN), date = new SimpleDateFormat("EEEE, d. MMMM yyyy", Locale.GERMAN);

        { fps = 30; }

        @Override void init() {
            x = r(0.3f, 0.7f) * w; y = r(0.3f, 0.7f) * h;
            vx = w * 0.018f * (rnd.nextBoolean() ? 1 : -1); vy = h * 0.02f * (rnd.nextBoolean() ? 1 : -1);
            paint.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
            paint.setTextSize(h * 0.3f);
            paint.setTextAlign(Paint.Align.CENTER);
            small.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            small.setTextSize(h * 0.045f);
            small.setTextAlign(Paint.Align.CENTER);
        }

        @Override void draw(Canvas c, float dt) {
            Date now = new Date();
            String t = time.format(now), d = date.format(now);
            hue += dt * 2;
            x += vx * dt; y += vy * dt;
            float half = Math.max(paint.measureText(t), small.measureText(d)) / 2 + w * 0.02f;
            if (x < half) { x = half; vx = Math.abs(vx); }
            if (x > w - half) { x = w - half; vx = -Math.abs(vx); }
            if (y < h * 0.26f) { y = h * 0.26f; vy = Math.abs(vy); }
            if (y > h * 0.88f) { y = h * 0.88f; vy = -Math.abs(vy); }
            paint.setColor(hsv(hue, 0.45f, 0.85f));
            small.setColor(hsv(hue, 0.3f, 0.6f));
            c.drawText(t, x, y, paint);
            c.drawText(d, x, y + h * 0.075f, small);
        }
    }

    // ------------------------------------------------------------------ Röhren

    static final class Pipes extends Painted {
        private static final int[] DX = {1, 0, -1, 0}, DY = {0, 1, 0, -1};
        private int cell, cw, ch, used, x, y, dir;
        private boolean[] full;
        private float hue, wait, hold;
        private boolean open;

        { fps = 30; }

        @Override void begin() {
            cell = Math.max(12, bh / 24);
            cw = bw / cell; ch = bh / cell;
            full = new boolean[cw * ch];
            used = 0; hold = 0; open = false;
        }

        private boolean free(int a, int b) { return a >= 0 && b >= 0 && a < cw && b < ch && !full[b * cw + a]; }

        private boolean start() {
            for (int i = 0; i < 400; i++) {
                x = rnd.nextInt(cw); y = rnd.nextInt(ch); dir = rnd.nextInt(4);
                if (!free(x, y)) continue;
                hue = r(0, 360);
                take();
                ball(0.62f);
                return open = true;
            }
            return false;
        }

        private void take() { full[y * cw + x] = true; used++; }

        private float px(int a) { return (a + 0.5f) * cell + (bw - cw * cell) / 2f; }

        private float py(int b) { return (b + 0.5f) * cell + (bh - ch * cell) / 2f; }

        private void ball(float size) {
            for (int i = 0; i < 6; i++) {
                float f = i / 5f, r = cell * size * (1 - 0.8f * f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(hsv(hue, 0.9f - 0.6f * f * f, 0.35f + 0.65f * f));
                on.drawCircle(px(x) - cell * 0.13f * f, py(y) - cell * 0.13f * f, r, paint);
            }
        }

        private void pipe(int nx, int ny) {
            paint.setStrokeCap(Paint.Cap.BUTT);
            for (int i = 0; i < 6; i++) {
                float f = i / 5f, off = -cell * 0.1f * f;
                paint.setColor(hsv(hue, 0.9f - 0.6f * f * f, 0.35f + 0.65f * f));
                paint.setStrokeWidth(cell * 0.62f * (1 - 0.82f * f));
                float ox = nx == x ? off : 0, oy = ny == y ? off : 0;
                on.drawLine(px(x) + ox, py(y) + oy, px(nx) + ox, py(ny) + oy, paint);
            }
        }

        @Override void step(float dt) {
            if (hold > 0) {
                hold -= dt;
                if (hold < 1) fade = hold;
                if (hold <= 0) restart();
                return;
            }
            for (wait += dt * 26; wait >= 1; wait--) {
                if (!open && (used > cw * ch * 0.72f || !start())) { hold = 5; return; }
                int d = dir;
                if (rnd.nextInt(5) == 0 || !free(x + DX[d], y + DY[d])) {
                    int turn = rnd.nextBoolean() ? 1 : 3;
                    d = (dir + turn) % 4;
                    if (!free(x + DX[d], y + DY[d])) d = (dir + 4 - turn) % 4;
                    if (!free(x + DX[d], y + DY[d])) d = dir;
                }
                int nx = x + DX[d], ny = y + DY[d];
                if (!free(nx, ny)) { ball(0.62f); open = false; continue; }
                boolean bend = d != dir;
                pipe(nx, ny);
                if (bend) ball(0.42f);
                dir = d; x = nx; y = ny;
                take();
            }
        }
    }

    // ------------------------------------------------------------------ Labyrinth: aufbauen, dann den Weg suchen

    static final class Maze extends Painted {
        private static final int[] DX = {1, 0, -1, 0}, DY = {0, 1, 0, -1};
        private int cell, cw, ch, top, phase;
        private int[] stack;
        /** Bit 0–3: Durchgang in Richtung DX/DY. */
        private int[] open;
        private boolean[] seen;
        private float credit, hold, ox, oy;
        private int wall, path, dead;

        @Override void begin() {
            cell = Math.max(8, bh / (14 + rnd.nextInt(16)));
            cw = (bw - 8) / cell; ch = (bh - 8) / cell;
            ox = (bw - cw * cell) / 2f; oy = (bh - ch * cell) / 2f;
            open = new int[cw * ch]; seen = new boolean[cw * ch]; stack = new int[cw * ch];
            float hue = r(0, 360);
            wall = hsv(hue, 0.6f, 0.75f); path = hsv(hue + 140, 0.8f, 1); dead = hsv(hue + 140, 0.7f, 0.33f);
            top = 0; phase = 0; hold = 4;
            stack[top++] = rnd.nextInt(cw * ch);
            seen[stack[0]] = true;
            paint.setStyle(Paint.Style.FILL);
            paint.setAntiAlias(false);
            paint.setColor(wall);
            on.drawRect(ox, oy, ox + cw * cell + 2, oy + ch * cell + 2, paint);
        }

        /** Gang zwischen zwei Nachbarfeldern in dieser Farbe füllen (Wände bleiben 2 Pixel stark). */
        private void fill(int a, int b, int color, int inset) {
            int ax = a % cw, ay = a / cw, bx = b % cw, by = b / cw;
            paint.setColor(color);
            on.drawRect(ox + Math.min(ax, bx) * cell + 2 + inset, oy + Math.min(ay, by) * cell + 2 + inset,
                    ox + (Math.max(ax, bx) + 1) * cell - inset, oy + (Math.max(ay, by) + 1) * cell - inset, paint);
        }

        private int next(int at, boolean carve) {
            int s = rnd.nextInt(4);
            for (int k = 0; k < 4; k++) {
                int d = carve ? (s + k) % 4 : k, x = at % cw + DX[d], y = at / cw + DY[d];
                if (x < 0 || y < 0 || x >= cw || y >= ch || seen[y * cw + x]) continue;
                if (!carve && (open[at] >> d & 1) == 0) continue;
                if (carve) { open[at] |= 1 << d; open[y * cw + x] |= 1 << (d + 2) % 4; }
                return y * cw + x;
            }
            return -1;
        }

        @Override void step(float dt) {
            if (phase == 2) {
                hold -= dt;
                if (hold < 1) fade = hold;
                if (hold <= 0) restart();
                return;
            }
            int in = Math.max(1, cell / 5);
            for (credit = Math.min(200, credit + dt * cw * ch / (phase == 0 ? 3.5f : 14f)); credit >= 1; credit--) {
                int at = stack[top - 1], n = next(at, phase == 0);
                if (phase == 0) {
                    if (n >= 0) { seen[n] = true; stack[top++] = n; fill(at, n, Color.BLACK, 0); }
                    else if (--top == 0) { Arrays.fill(seen, false); seen[0] = true; stack[top++] = 0; phase = 1; return; }
                } else {
                    if (n >= 0) {
                        seen[n] = true; stack[top++] = n; fill(at, n, path, in);
                        if (n == cw * ch - 1) { phase = 2; return; }
                    } else { top--; fill(stack[top - 1], at, dead, in); }
                    if (n < 0 && top > 1) fill(stack[top - 2], stack[top - 1], path, in);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Spirograph

    static final class Spiro extends Painted {
        private float big, small, arm, t, end, hue, hold, px, py;
        private int layers;

        @Override void begin() { layers = 0; hold = 0; layer(); }

        private static int gcd(int a, int b) { return b == 0 ? a : gcd(b, a % b); }

        private void layer() {
            int a = 60 + rnd.nextInt(60), b;
            do { b = 13 + rnd.nextInt(a - 25); } while (gcd(a, b) > 6 || a == b);
            boolean out = rnd.nextInt(3) == 0;
            small = out ? -b : b;
            big = a;
            arm = b * r(0.5f, 1.3f);
            float ext = Math.abs(big - small) + arm, k = bh * r(0.3f, 0.48f) / ext;
            big *= k; small *= k; arm *= k;
            end = (float) (2 * Math.PI * b / gcd(a, b));
            t = 0;
            hue = r(0, 360);
            layers++;
            at(0);
        }

        private void at(float v) {
            float d = big - small;
            px = (float) (bw / 2f + d * Math.cos(v) + arm * Math.cos(d / small * v));
            py = (float) (bh / 2f + d * Math.sin(v) - arm * Math.sin(d / small * v));
        }

        @Override void step(float dt) {
            if (hold > 0) {
                hold -= dt;
                if (hold < 1) fade = hold;
                if (hold <= 0) restart();
                return;
            }
            paint.setStrokeWidth(1.4f);
            float speed = end / 14f, left = dt * speed, inc = 0.02f;
            for (; left > 0 && t < end; left -= inc) {
                float ox = px, oy = py;
                t += inc;
                at(t);
                paint.setColor(hsv(hue + 120 * t / end, 0.75f, 1));
                paint.setAlpha(210);
                on.drawLine(ox, oy, px, py, paint);
            }
            if (t >= end) { if (layers < 3) layer(); else hold = 6; }
        }
    }
}
