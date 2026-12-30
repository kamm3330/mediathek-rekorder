package de.mediathek.rekorder.saver;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.text.Html;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Räumliche Schoner über OpenGL ES 2. Nach den gleichnamigen Schonern aus XScreenSaver (Urheber und Lizenzen in
 * assets/xscreensaver-lizenzen.txt), für diese App neu in Java geschrieben.
 */
final class XsGl extends GLSurfaceView implements GLSurfaceView.Renderer {
    /** Eine Szene; alle Aufrufe kommen aus dem GL-Thread. */
    abstract static class Scene {
        final Random rnd = new Random();
        final float[] m = new float[16], a = new float[16], b = new float[16];
        /** Je Ecke: x y z, r g b a, u v. */
        float[] v = new float[9 * 6 * 64];
        int n;
        int w, h;

        abstract void init(XsGl g);

        abstract void frame(XsGl g, float dt);

        float r(float lo, float hi) { return lo + rnd.nextFloat() * (hi - lo); }

        void put(float x, float y, float z, float cr, float cg, float cb, float ca, float tu, float tv) {
            if (n + 9 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            v[n] = x; v[n + 1] = y; v[n + 2] = z; v[n + 3] = cr; v[n + 4] = cg; v[n + 5] = cb; v[n + 6] = ca; v[n + 7] = tu; v[n + 8] = tv;
            n += 9;
        }
    }

    private final Scene scene;
    private int prog, uM, uP, uT, white;
    private long last;
    private FloatBuffer buf;

    private XsGl(Context c, Scene s) {
        super(c);
        scene = s;
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 0, 16, 0);
        setRenderer(this);
    }

    /** null = diesen Namen gibt es nicht. */
    static XsGl create(Context c, String id) {
        switch (id) {
            case "cubicgrid": return new XsGl(c, new CubicGrid());
            case "etruscanvenus": return new XsGl(c, new Venus());
            case "flurry": return new XsGl(c, new Flurry());
            case "glmatrix": return new XsGl(c, new GlMatrix());
            case "starwars": return new XsGl(c, new StarWars());
            default: return null;
        }
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }

    @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
        prog = GLES20.glCreateProgram();
        GLES20.glAttachShader(prog, shader(GLES20.GL_VERTEX_SHADER, "attribute vec3 p; attribute vec4 c; attribute vec2 t; uniform mat4 m; uniform float s; varying vec4 vc; varying vec2 vt;"
                + "void main(){ vc=c; vt=t; gl_Position=m*vec4(p,1.0); gl_PointSize=s; }"));
        GLES20.glAttachShader(prog, shader(GLES20.GL_FRAGMENT_SHADER, "precision mediump float; varying vec4 vc; varying vec2 vt; uniform sampler2D x; void main(){ gl_FragColor=vc*texture2D(x,vt); }"));
        GLES20.glBindAttribLocation(prog, 0, "p");
        GLES20.glBindAttribLocation(prog, 1, "c");
        GLES20.glBindAttribLocation(prog, 2, "t");
        GLES20.glLinkProgram(prog);
        uM = GLES20.glGetUniformLocation(prog, "m");
        uP = GLES20.glGetUniformLocation(prog, "s");
        uT = GLES20.glGetUniformLocation(prog, "x");
        Bitmap one = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        one.eraseColor(-1);
        white = texture(one);
        GLES20.glClearColor(0, 0, 0, 1);
        last = 0;
    }

    @Override public void onSurfaceChanged(GL10 g, int w, int h) {
        GLES20.glViewport(0, 0, w, h);
        scene.w = w; scene.h = h;
        scene.init(this);
    }

    @Override public void onDrawFrame(GL10 g) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        scene.frame(this, dt);
    }

    static int texture(Bitmap b) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
        filter();
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        b.recycle();
        return t[0];
    }

    private static void filter() {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    private void use(float[] m, int tex, float point) {
        GLES20.glUseProgram(prog);
        GLES20.glUniformMatrix4fv(uM, 1, false, m, 0);
        GLES20.glUniform1f(uP, point);
        GLES20.glUniform1i(uT, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex == 0 ? white : tex);
    }

    private void attribs(FloatBuffer f) {
        int[] size = {3, 4, 2}, at = {0, 3, 7};
        for (int i = 0; i < 3; i++) {
            if (f == null) GLES20.glVertexAttribPointer(i, size[i], GLES20.GL_FLOAT, false, 36, at[i] * 4);
            else { f.position(at[i]); GLES20.glVertexAttribPointer(i, size[i], GLES20.GL_FLOAT, false, 36, f); }
            GLES20.glEnableVertexAttribArray(i);
        }
    }

    /** Die gesammelten Ecken der Szene zeichnen; idx = Reihenfolge oder null. */
    void draw(Scene s, int mode, float[] m, int tex, float point, ShortBuffer idx) {
        if (s.n == 0) return;
        if (buf == null || buf.capacity() < s.n) buf = ByteBuffer.allocateDirect(s.v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buf.clear();
        buf.put(s.v, 0, s.n);
        use(m, tex, point);
        attribs(buf);
        if (idx == null) GLES20.glDrawArrays(mode, 0, s.n / 9);
        else GLES20.glDrawElements(mode, idx.capacity(), GLES20.GL_UNSIGNED_SHORT, idx);
        s.n = 0;
    }

    static void clear() { GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT); }

    static void additive() { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE); }

    /** Sanft wechselnde Drehung um alle drei Achsen. */
    private static final class Spin {
        final float[] at = new float[3], v = new float[3];
        final float max;

        Spin(Scene s, float max) { this.max = max; for (int i = 0; i < 3; i++) { at[i] = s.r(0, 360); v[i] = s.r(-max, max); } }

        void turn(Scene s, float[] m, float dt) {
            for (int i = 0; i < 3; i++) {
                v[i] = Math.max(-max, Math.min(max, v[i] + s.r(-max, max) * dt * 0.8f));
                at[i] = (at[i] + v[i] * dt) % 360;
                Matrix.rotateM(m, 0, at[i], i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0);
            }
        }
    }

    // ------------------------------------------------------------------ CubicGrid (Vasek Potocek)

    private static final class CubicGrid extends Scene {
        private static final int T = 30;
        private int vbo;
        private Spin spin;

        @Override void init(XsGl g) {
            boolean hex = rnd.nextBoolean();
            n = 0;
            for (int x = 0; x < T; x++) for (int y = 0; y < T; y++) for (int z = 0; z < T; z++) {
                float i = hex ? 2 * x + (y + z) % 2 : x, j = hex ? 1.7320508f * (y + (z % 2) / 3f) : y, k = hex ? 1.6329932f * z : z;
                put(i, j, k, (float) x / T, (float) y / T, (float) z / T, 1, 0, 0);
            }
            FloatBuffer f = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            f.put(v, 0, n).position(0);
            int[] id = new int[1];
            GLES20.glGenBuffers(1, id, 0);
            vbo = id[0];
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 4, f, GLES20.GL_STATIC_DRAW);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
            n = 0;
            spin = new Spin(this, 14);
        }

        @Override void frame(XsGl g, float dt) {
            clear();
            Matrix.perspectiveM(a, 0, 30, (float) w / h, 1, 100);
            Matrix.translateM(a, 0, 0, 0, -18);
            Matrix.scaleM(a, 0, 20f / T, 20f / T, 20f / T);
            spin.turn(this, a, dt);
            Matrix.translateM(a, 0, -T / 2f, -T / 2f, -T / 2f);
            g.use(a, 0, Math.max(2, h / 300f));
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
            g.attribs(null);
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, T * T * T);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        }
    }

    // ------------------------------------------------------------------ Etruscan Venus (Carsten Steger, nach George K. Francis)

    private static final class Venus extends Scene {
        private static final int U = 90, V = 56;
        private final float[][] p = new float[(U + 3) * (V + 3)][3];
        private final float[] rot = new float[16], out = new float[4], in = new float[4];
        private ShortBuffer idx;
        private Spin spin;
        private float dd, hue, cz, size;
        private boolean byU;
        private int band;

        @Override void init(XsGl g) {
            byU = rnd.nextBoolean();
            // an der Naht (u = 180°) trifft v auf -v: Farben und Bänder deshalb spiegelbildlich
            band = rnd.nextInt(3) == 0 ? 1 : 0; // 0 = geschlossene Fläche, 1 = Bänder
            ByteBuffer bb = ByteBuffer.allocateDirect(U * V * 12).order(ByteOrder.nativeOrder());
            ShortBuffer s = bb.asShortBuffer();
            for (int i = 0; i < U; i++) for (int j = 0; j < V; j++) {
                if (band > 0 && (byU ? i / 3 : (Math.min(j, V - 1 - j) + 2) / 4) % 2 == 1) continue;
                int k = i * (V + 1) + j;
                s.put((short) k).put((short) (k + V + 1)).put((short) (k + 1)).put((short) (k + 1)).put((short) (k + V + 1)).put((short) (k + V + 2));
            }
            s.flip();
            idx = s.slice();
            spin = new Spin(this, 40);
            dd = r(0, 4);
            size = 0;
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        }

        private static float ease(float x) { return ((6 * x - 15) * x + 10) * x * x * x; }

        @Override void frame(XsGl g, float dt) {
            dd = (dd + dt * 0.25f) % 4;
            hue = (hue + dt * 25) % 360;
            float bb = dd < 1 ? 0 : dd < 2 ? dd - 1 : dd < 3 ? 1 : 4 - dd, ll = dd < 1 ? dd : dd < 2 ? 1 : dd < 3 ? 3 - dd : 0, db = ease(bb), dl = ease(ll), q = db / 1.4142135f;
            float lo = 99, hi = -99, far = 0;
            float[] cv = new float[V + 3], sv = new float[V + 3], s2v = new float[V + 3];
            for (int j = 0; j < V + 3; j++) { double t = (j - 1) * 2 * Math.PI / V; cv[j] = (float) Math.cos(t); sv[j] = (float) Math.sin(t); s2v[j] = (float) Math.sin(2 * t); }
            for (int i = 0; i < U + 3; i++) {
                double u = (i - 1) * Math.PI / U;
                float cu = (float) Math.cos(u), su = (float) Math.sin(u), c2 = (float) Math.cos(2 * u), s2 = (float) Math.sin(2 * u), s3 = (float) Math.sin(3 * u);
                for (int j = 0; j < V + 3; j++) {
                    float f = (1 - dl + dl * cv[j]) / (1 - q * s3 * s2v[j]);
                    float[] o = p[i * (V + 3) + j];
                    o[0] = f * (c2 * cv[j] + cu * sv[j]); o[1] = f * (s2 * cv[j] - su * sv[j]); o[2] = f * 1.4142135f * cv[j];
                    lo = Math.min(lo, o[2]); hi = Math.max(hi, o[2]);
                }
            }
            cz = (lo + hi) / 2;
            for (float[] o : p) far = Math.max(far, o[0] * o[0] + o[1] * o[1] + (o[2] - cz) * (o[2] - cz));
            size = size == 0 ? (float) Math.sqrt(far) : size + ((float) Math.sqrt(far) - size) * Math.min(1, dt * 5);

            clear();
            Matrix.setIdentityM(rot, 0);
            spin.turn(this, rot, dt);
            for (int i = 0; i <= U; i++) for (int j = 0; j <= V; j++) {
                int k = (i + 1) * (V + 3) + j + 1;
                float[] o = p[k], u0 = p[k - V - 3], u1 = p[k + V + 3], v0 = p[k - 1], v1 = p[k + 1];
                float ax = u1[0] - u0[0], ay = u1[1] - u0[1], az = u1[2] - u0[2], bx = v1[0] - v0[0], by = v1[1] - v0[1], bz = v1[2] - v0[2];
                in[0] = ay * bz - az * by; in[1] = az * bx - ax * bz; in[2] = ax * by - ay * bx; in[3] = 0;
                Matrix.multiplyMV(out, 0, rot, 0, in, 0);
                float len = (float) Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]) + 1e-9f;
                float light = Math.abs(out[0] * 0.35f + out[1] * 0.45f + out[2] * 0.82f) / len, sp = light * light; // beide Seiten beleuchtet
                sp *= sp; sp *= sp; sp *= sp;
                light = 0.18f + 0.82f * light; sp *= 0.55f;
                float h6 = ((byU ? 360f * i / U : 720f * Math.min(j, V - j) / V) + hue) % 360 / 60, f = h6 - (int) h6, cr, cg, cb;
                switch ((int) h6) {
                    case 0: cr = 1; cg = f; cb = 0; break;
                    case 1: cr = 1 - f; cg = 1; cb = 0; break;
                    case 2: cr = 0; cg = 1; cb = f; break;
                    case 3: cr = 0; cg = 1 - f; cb = 1; break;
                    case 4: cr = f; cg = 0; cb = 1; break;
                    default: cr = 1; cg = 0; cb = 1 - f;
                }
                put(o[0], o[1], o[2] - cz, Math.min(1, cr * light + sp), Math.min(1, cg * light + sp), Math.min(1, cb * light + sp), 1, 0, 0);
            }
            Matrix.perspectiveM(a, 0, 40, (float) w / h, 0.5f, 20);
            Matrix.translateM(a, 0, 0, 0, -2.75f);
            Matrix.scaleM(a, 0, 1 / size, 1 / size, 1 / size);
            Matrix.multiplyMM(m, 0, a, 0, rot, 0);
            g.draw(this, GLES20.GL_TRIANGLES, m, 0, 1, idx);
        }
    }

    // ------------------------------------------------------------------ Flurry (Calum Robinson)

    private static final class Flurry extends Scene {
        private static final float SEC = (float) (2 * Math.PI * 12 / 16384);
        private static final class Spark { double mystery; final float[] p = new float[3], c = new float[3]; }

        private final class Swarm {
            final Spark[] sp;
            final int kind;
            final float expand, speed, bright;
            final double seed = rnd.nextDouble() * 300, mystery = rnd.nextDouble() * 10;
            final float[] star = new float[3], old = new float[3];
            static final int MAX = 3600;
            final float[] x = new float[MAX * 3], o = new float[MAX * 3], d = new float[MAX * 3], c = new float[MAX * 4];
            final double[] born = new double[MAX];
            final boolean[] live = new boolean[MAX];
            int next;
            double t, puff;
            boolean first = true;

            Swarm(int streams, int kind, float expand, float speed, float bright) {
                sp = new Spark[streams];
                for (int i = 0; i < streams; i++) { sp[i] = new Spark(); sp[i].mystery = 1800.0 * (i + 1) / 13; }
                this.kind = kind; this.expand = expand; this.speed = speed; this.bright = bright;
                t = seed;
            }

            private void orbit(float[] p, double my, double ang, double turn, float range, float add) {
                double at = 2 * Math.PI * my / 1800;
                float cf = (float) ((Math.cos(7 * turn) + Math.cos(3 * turn) + Math.cos(13 * turn)) / 6) + add;
                double px = range * cf * Math.cos(11 * (at + 3 * ang)), py = range * cf * Math.sin(12 * (at + 4 * ang)), pz = range * Math.cos(23 * (at + 12 * ang));
                double r = ang * 0.501 + 5.01 * my / 1800, c = Math.cos(r), s = Math.sin(r);
                double x1 = px * c - py * s, y1 = py * c + px * s, x2 = x1 * c - pz * s, z2 = pz * c + x1 * s, y3 = y1 * c - z2 * s, z3 = z2 * c + y1 * s + 2000;
                r = ang * 2.501 + 85.01 * my / 1800; c = Math.cos(r); s = Math.sin(r);
                p[0] = (float) (x2 * c - y3 * s); p[1] = (float) (y3 * c + x2 * s); p[2] = (float) z3;
            }

            private float bell(float s) { return s * (1 - (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat()) / 1.5f); }

            void frame(float dt, float brite) {
                t += dt;
                orbit(star, mystery, t * SEC * speed, t * SEC * speed, 250, 0.75f);
                float cyc = kind == 9 ? 1.5f : kind == 8 ? 4.5f : kind == 6 ? 120 : 20;
                double ct = kind < 6 ? kind / 6.0 * cyc : t + seed, rot = 2 * Math.PI / cyc;
                for (Spark s : sp) {
                    orbit(s.p, s.mystery, t * SEC, t * SEC, 1000, 2);
                    double at = 2 * Math.PI * s.mystery / 1800, an = t * SEC;
                    s.c[0] = (float) (0.109375 * (Math.cos(ct * rot) + 1) + 0.0625 * (0.5 + Math.cos(15 * (at + 3 * an)) + Math.sin(7 * (at + an))));
                    s.c[1] = (float) (0.109375 * (Math.cos((ct + cyc / 3) * rot) + 1) + 0.0625 * (0.5 + Math.sin(at + an)));
                    s.c[2] = (float) (0.109375 * (Math.cos((ct + cyc * 2 / 3) * rot) + 1) + 0.0625 * (0.5 + Math.cos(37 * (at + an))));
                }
                if (!first && t - puff >= 1 / 121f) {
                    for (Spark s : sp) {
                        int k = next * 3, q = next * 4;
                        float dx = star[0] - s.p[0], dy = star[1] - s.p[1], dz = star[2] - s.p[2], f = 450 * Math.max(0, 1 + bell(0.0175f)) / (float) Math.sqrt(dx * dx + dy * dy + dz * dz + 1);
                        d[k] = (old[0] - star[0]) * 5 - dx * f; d[k + 1] = (old[1] - star[1]) * 5 - dy * f; d[k + 2] = (old[2] - star[2]) * 5 - dz * f;
                        for (int i = 0; i < 3; i++) { x[k + i] = o[k + i] = star[i]; c[q + i] = s.c[i] * (1 + bell(0.15f)); }
                        c[q + 3] = 0.85f * (1 + bell(0.075f));
                        born[next] = t; live[next] = true;
                        next = (next + 1) % MAX;
                    }
                    puff = t;
                } else if (first) { first = false; puff = t; }
                System.arraycopy(star, 0, old, 0, 3);
                float drag = (float) Math.pow(0.9965, dt * 85), g = 1500000f * 42.5f * dt, ratio = w / 1024f, full = (25000 + 2.5f * expand) * ratio;
                for (int i = 0; i < MAX; i++) {
                    if (!live[i]) continue;
                    int k = i * 3;
                    float ax = d[k], ay = d[k + 1], az = d[k + 2];
                    for (int j = 0; j < sp.length; j++) {
                        float[] s = sp[j].p;
                        float dx = x[k] - s[0], dy = x[k + 1] - s[1], dz = x[k + 2] - s[2], r2 = dx * dx + dy * dy + dz * dz + 1, f = g / (r2 * (float) Math.sqrt(r2));
                        if (i % sp.length == j) f *= 8;
                        ax -= dx * f; ay -= dy * f; az -= dz * f;
                    }
                    ax *= drag; ay *= drag; az *= drag;
                    float wide = (25000 + (float) (t - born[i]) * expand) * ratio;
                    if (ax * ax + ay * ay + az * az >= 25000000f || wide >= full) { live[i] = false; continue; }
                    d[k] = ax; d[k + 1] = ay; d[k + 2] = az;
                    for (int j = 0; j < 3; j++) { o[k + j] = x[k + j]; x[k + j] += d[k + j] * dt; }
                    float z = x[k + 2], oz = o[k + 2];
                    if (z < 25 || oz < 25) continue;
                    float sx = x[k] * w / z + w / 2f, sy = x[k + 1] * w / z + h / 2f, ox = o[k] * w / oz + w / 2f, oy = o[k + 1] * w / oz + h / 2f;
                    if (sx < -50 || sx > w + 50 || sy < -50 || sy > h + 50) continue;
                    float ex = sx - ox, ey = sy - oy, len = (float) Math.sqrt(ex * ex + ey * ey);
                    if (len < 0.01f) { ex = 0.01f; ey = 0; len = 0.01f; }
                    float sm = Math.max(1, wide / z) / len, os = Math.max(1, wide / oz) / len, e = 1 + sm, cm = (1.375f - wide / full) * brite * bright;
                    int q = i * 4;
                    float cr = Math.min(1, c[q] * cm), cg = Math.min(1, c[q + 1] * cm), cb = Math.min(1, c[q + 2] * cm), ca = Math.min(1, c[q + 3] * cm);
                    if (cr < 0) cr = 0; if (cg < 0) cg = 0; if (cb < 0) cb = 0;
                    float fx = sx + ex * e, fy = sy + ey * e, bx = ox - ex * e, by = oy - ey * e;
                    put(fx - ey * sm, fy + ex * sm, 0, cr, cg, cb, ca, 0, 0);
                    put(fx + ey * sm, fy - ex * sm, 0, cr, cg, cb, ca, 1, 0);
                    put(bx + ey * os, by - ex * os, 0, cr, cg, cb, ca, 1, 1);
                    put(fx - ey * sm, fy + ex * sm, 0, cr, cg, cb, ca, 0, 0);
                    put(bx + ey * os, by - ex * os, 0, cr, cg, cb, ca, 1, 1);
                    put(bx - ey * os, by + ex * os, 0, cr, cg, cb, ca, 0, 1);
                }
            }
        }

        private final List<Swarm> all = new ArrayList<>();
        private int blob, fbo, tex, tw, th;
        private float left;

        private void pick() {
            all.clear();
            left = 90;
            switch (rnd.nextInt(6)) {
                case 0: for (int i = 0; i < 9; i++) all.add(new Swarm(1, 2, 100, 2, 2)); break;
                case 1: all.add(new Swarm(12, 6, 10000, 0.2f, 1)); break;
                case 2: all.add(new Swarm(10, 9, 200, 2, 1)); break;
                case 3: all.add(new Swarm(3, 0, 100, 0.8f, 1)); all.add(new Swarm(3, 4, 100, 0.8f, 1)); all.add(new Swarm(3, 2, 100, 0.8f, 1)); break;
                case 4: all.add(new Swarm(8, 8, 1000, 0.5f, 1.4f)); all.add(new Swarm(8, 8, 1000, 1.5f, 1.4f)); break;
                default: all.add(new Swarm(5, 8, 10000, 1, 1));
            }
        }

        @Override void init(XsGl g) {
            int s = 64;
            int[] px = new int[s * s];
            for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
                float dx = (x + 0.5f) / s * 2 - 1, dy = (y + 0.5f) / s * 2 - 1, d = Math.max(0, 1 - (float) Math.sqrt(dx * dx + dy * dy));
                int l = (int) (255 * d * d * (0.85f + 0.15f * rnd.nextFloat()));
                px[y * s + x] = 0xFF000000 | l << 16 | l << 8 | l;
            }
            blob = texture(Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888));
            tw = Math.max(1, w / 2); th = Math.max(1, h / 2);
            int[] id = new int[1];
            GLES20.glGenTextures(1, id, 0);
            tex = id[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
            filter();
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, tw, th, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glGenFramebuffers(1, id, 0);
            fbo = id[0];
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            Matrix.orthoM(a, 0, 0, w, 0, h, -1, 1);
            pick();
        }

        private void quad(float c, float alpha) {
            float[][] q = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
            for (float[] e : q) put(e[0] * w, e[1] * h, 0, c, c, c, alpha, e[0], e[1]);
        }

        @Override void frame(XsGl g, float dt) {
            if ((left -= dt) < 0) pick();
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
            GLES20.glViewport(0, 0, tw, th);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            quad(0, Math.min(0.2f, 5 * dt));
            g.draw(this, GLES20.GL_TRIANGLE_STRIP, a, 0, 1, null);
            additive();
            float brite = (float) Math.pow(dt, 0.75) * 10;
            for (Swarm s : all) s.frame(dt, brite);
            g.draw(this, GLES20.GL_TRIANGLES, a, blob, 1, null);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            GLES20.glViewport(0, 0, w, h);
            GLES20.glDisable(GLES20.GL_BLEND);
            quad(1, 1);
            g.draw(this, GLES20.GL_TRIANGLE_STRIP, a, tex, 1, null);
        }
    }

    // ------------------------------------------------------------------ GLMatrix (Jamie Zawinski)

    private static final class GlMatrix extends Scene {
        private static final String CHARS = "ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄﾅﾆﾇﾈﾉﾊﾋﾌﾍﾎﾏﾐﾑﾒﾓﾔﾕﾖﾗﾘﾙﾚﾛﾜﾝ0123456789:.=*+-<>";
        private static final int ROWS = 70, DEPTH = 35, WAVE = 22, STRIPS = 90;
        private static final int[][] VIEWS = {{0, 0}, {0, -20}, {0, 20}, {25, 0}, {-25, 0}, {25, 20}, {-25, 20}, {25, -20}, {-25, -20}, {10, 0}, {-10, 0}, {0, 0}, {0, 0}, {0, 0}};

        private final class Strip {
            float x, y, z, dz, at, speed, spinEvery, spin, wavePos, waveSpeed;
            boolean erase;
            int head;
            final int[] g = new int[ROWS]; // 0 = leer, negativ = wechselt ständig

            void reset(boolean start) {
                x = r(-ROWS * 0.8f, ROWS * 0.8f); y = ROWS / 2f + r(-4, 8); z = DEPTH * 0.2f - r(0, DEPTH * 0.7f);
                dz = (r(0, 0.02f) + r(0, 0.02f)) * 30; speed = (r(0.05f, 0.2f) + r(0.05f, 0.2f)) * 30;
                spinEvery = r(0.06f, 0.35f); waveSpeed = r(5, 14); wavePos = r(0, WAVE);
                erase = false; at = start ? r(0, ROWS) : 0;
                for (int i = 0; i < ROWS; i++) { int c = rnd.nextInt(7) == 0 ? 0 : any(); g[i] = c != 0 && rnd.nextInt(20) == 0 ? -c : c; }
                head = any();
            }
        }

        private final List<Strip> all = new ArrayList<>();
        private int tex, from, to;
        private float turn = 1, wait = 6;

        private int any() { return 1 + rnd.nextInt(CHARS.length()); }

        @Override void init(XsGl g) {
            Bitmap b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(46);
            for (int i = 0; i < CHARS.length(); i++) {
                float cx = i % 8 * 64 + 32, cy = i / 8 * 64 + 48;
                c.save();
                c.clipRect(cx - 32, cy - 48, cx + 32, cy + 16);
                c.scale(-1, 1, cx, cy); // wie im Film spiegelverkehrt
                p.setColor(0xFF40FF70);
                p.setShadowLayer(9, 0, 0, 0xFF00C040);
                c.drawText(CHARS, i, i + 1, cx, cy, p);
                c.restore();
            }
            tex = texture(b);
            all.clear();
            for (int i = 0; i < STRIPS; i++) { Strip s = new Strip(); s.reset(true); all.add(s); }
        }

        private void glyph(int g, float x, float y, float z, float bright, boolean head) {
            float depth = 0.2f + 0.8f * (z / DEPTH + 0.5f);
            bright *= Math.min(1, depth) * 1.5f;
            if (z > DEPTH / 2f) bright *= Math.max(0, 1 - (z - DEPTH / 2f) / (DEPTH * 0.2f));
            if (bright <= 0.01f) return;
            int i = Math.abs(g) - 1;
            float u = i % 8 / 8f, v0 = i / 8 / 8f, k = head ? 2.2f : 1, al = Math.min(1, bright), e = 0.125f;
            put(x, y, z, k, k, k, al, u, v0 + e); put(x + 1, y, z, k, k, k, al, u + e, v0 + e); put(x + 1, y + 1, z, k, k, k, al, u + e, v0);
            put(x, y, z, k, k, k, al, u, v0 + e); put(x + 1, y + 1, z, k, k, k, al, u + e, v0); put(x, y + 1, z, k, k, k, al, u, v0);
        }

        @Override void frame(XsGl g, float dt) {
            clear();
            additive();
            if (turn < 1) turn = Math.min(1, turn + dt / 10);
            else if ((wait -= dt) < 0) { wait = r(4, 15); from = to; to = rnd.nextInt(VIEWS.length); turn = 0; }
            float f = (float) Math.sin(Math.PI / 2 * turn);
            Matrix.perspectiveM(a, 0, 80, (float) w / h, 1, 100);
            Matrix.setLookAtM(b, 0, 0, 0, 25, 0, 0, 0, 0, 1, 0);
            Matrix.multiplyMM(m, 0, a, 0, b, 0);
            Matrix.rotateM(m, 0, VIEWS[from][0] + (VIEWS[to][0] - VIEWS[from][0]) * f, 1, 0, 0);
            Matrix.rotateM(m, 0, VIEWS[from][1] + (VIEWS[to][1] - VIEWS[from][1]) * f, 0, 1, 0);
            for (Strip s : all) {
                s.z += s.dz * dt;
                s.at += s.speed * dt;
                if (s.z > DEPTH * 0.7f) { s.reset(false); continue; }
                if (s.at >= ROWS) { if (s.erase) { s.reset(false); continue; } s.erase = true; s.at = 0; s.speed /= 2; }
                if ((s.spin += dt) > s.spinEvery) {
                    s.spin = 0; s.head = any();
                    for (int i = 0; i < ROWS; i++) if (s.g[i] < 0) s.g[i] = rnd.nextInt(800) == 0 ? any() : -any();
                }
                s.wavePos = (s.wavePos + s.waveSpeed * dt) % WAVE;
                for (int i = 0; i < ROWS; i++) {
                    if (s.g[i] == 0 || s.at >= i == s.erase) continue;
                    float j = (i + ROWS * WAVE - s.wavePos) % WAVE / WAVE;
                    glyph(s.g[i], s.x, s.y - i, s.z, (0.25f + 0.75f * j) * (s.g[i] < 0 ? 1.5f : 1), false);
                }
                if (!s.erase) glyph(s.head, s.x, s.y - s.at, s.z, 1.5f, true);
            }
            g.draw(this, GLES20.GL_TRIANGLES, m, tex, 1, null);
        }
    }

    // ------------------------------------------------------------------ StarWars (Jamie Zawinski, Claudio Matsuoka); Text: Schlagzeilen der Tagesschau

    private static final class StarWars extends Scene {
        private static final String FEED = "https://www.tagesschau.de/index~rss2.xml";
        private static final int ROWS = 32, TW = 1024, TH = 64;
        private static final float STEP = 0.21f;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean[] filled = new boolean[ROWS];
        private final List<String> lines = new ArrayList<>();
        private final float[] star = new float[900 * 3];
        private volatile List<String> news;
        private int tex, row;
        private float scroll, theta;

        @Override void init(XsGl g) {
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            p.setTextSize(50);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(-1);
            tex = texture(Bitmap.createBitmap(TW, TH * ROWS, Bitmap.Config.ARGB_8888));
            for (int i = 0; i < star.length; i += 3) { star[i] = r(-1.2f, 1.2f); star[i + 1] = r(-1.2f, 1.2f); star[i + 2] = r(0.2f, 1); }
            java.util.Arrays.fill(filled, false);
            row = 0; scroll = 0;
            load();
        }

        private void load() {
            Thread t = new Thread(() -> {
                List<String> out = new ArrayList<>();
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(FEED).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    try (InputStream in = c.getInputStream()) {
                        byte[] q = new byte[8192];
                        for (int k; (k = in.read(q)) > 0 && b.size() < 2_000_000; ) b.write(q, 0, k);
                    } finally { c.disconnect(); }
                    Matcher items = Pattern.compile("<item[ >].*?</item>", Pattern.DOTALL).matcher(b.toString("UTF-8"));
                    while (items.find() && out.size() < 60) {
                        String t1 = tag(items.group(), "title"), d = tag(items.group(), "description");
                        if (!t1.isEmpty()) out.add(t1.toUpperCase(Locale.GERMAN));
                        if (!d.isEmpty()) out.add(d);
                    }
                } catch (Exception ignored) { /* ohne Netz läuft der Ersatztext */ }
                if (out.isEmpty()) Collections.addAll(out, "ES WAR EINMAL IN EINEM WOHNZIMMER, GAR NICHT WEIT ENTFERNT …",
                        "Der Fernseher ruht. Kein Film läuft, keine Sendung wird aufgenommen.", "Nur die Sterne ziehen noch ihre Bahn und warten darauf, dass jemand eine Taste drückt.");
                news = out;
            }, "starwars-text");
            t.setDaemon(true);
            t.start();
        }

        private static String tag(String s, String name) {
            Matcher m = Pattern.compile("<" + name + "[^>]*>(.*?)</" + name + ">", Pattern.DOTALL).matcher(s);
            if (!m.find()) return "";
            String t = m.group(1).replace("<![CDATA[", "").replace("]]>", "");
            return Html.fromHtml(Html.fromHtml(t, 0).toString(), 0).toString().replace('\uFFFC', ' ').replaceAll("\\s+", " ").trim();
        }

        private String next() {
            if (lines.isEmpty()) {
                List<String> n = news;
                if (n == null) return "";
                news = null;
                lines.add(new SimpleDateFormat("EEEE, d. MMMM yyyy", Locale.GERMAN).format(new Date()));
                lines.add("");
                for (int i = 0; i < n.size(); i++) {
                    String s = n.get(i);
                    while (!s.isEmpty()) {
                        int k = p.breakText(s, true, TW - 24, null);
                        if (k < s.length()) { int sp = s.lastIndexOf(' ', k); if (sp > 0) k = sp; }
                        k = Math.max(1, k);
                        lines.add(s.substring(0, k).trim());
                        s = s.substring(k).trim();
                    }
                    lines.add("");
                }
                load(); // für den nächsten Durchlauf
            }
            return lines.remove(0);
        }

        @Override void frame(XsGl g, float dt) {
            clear();
            additive();
            theta += dt * 0.6f;
            Matrix.orthoM(a, 0, -(float) w / h, (float) w / h, -1, 1, -1, 1);
            Matrix.scaleM(a, 0, 1.75f, 1.75f, 1);
            Matrix.rotateM(a, 0, theta, 0, 0, 1);
            for (int i = 0; i < star.length; i += 3) put(star[i], star[i + 1], 0, 1, 1, 1, star[i + 2], 0, 0);
            g.draw(this, GLES20.GL_POINTS, a, 0, Math.max(1.5f, h / 540f), null);

            scroll += dt * 0.17f;
            while (scroll > row * STEP) {
                String s = next();
                int slot = row % ROWS;
                Bitmap b = Bitmap.createBitmap(TW, TH, Bitmap.Config.ARGB_8888);
                new Canvas(b).drawText(s, TW / 2f, 48, p);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
                GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, slot * TH, b);
                b.recycle();
                filled[slot] = !s.isEmpty();
                row++;
            }
            for (int k = Math.max(0, row - ROWS + 1); k < row; k++) {
                int slot = k % ROWS;
                if (!filled[slot]) continue;
                float s1 = scroll - k * STEP, s0 = s1 - STEP, f0 = Math.max(0, 1 - s0 / (STEP * (ROWS - 2))), f1 = Math.max(0, 1 - s1 / (STEP * (ROWS - 2)));
                float t0 = (slot * TH + 0.5f) / (TH * ROWS), t1 = (slot * TH + TH - 0.5f) / (TH * ROWS), x = 1.4f;
                float y0 = -1.1f + s0 * 0.42f, z0 = -1.2f - s0 * 0.9f, y1 = -1.1f + s1 * 0.42f, z1 = -1.2f - s1 * 0.9f;
                put(-x, y0, z0, 1, 0.85f, 0.2f, f0, 0, t1); put(x, y0, z0, 1, 0.85f, 0.2f, f0, 1, t1); put(x, y1, z1, 1, 0.85f, 0.2f, f1, 1, t0);
                put(-x, y0, z0, 1, 0.85f, 0.2f, f0, 0, t1); put(x, y1, z1, 1, 0.85f, 0.2f, f1, 1, t0); put(-x, y1, z1, 1, 0.85f, 0.2f, f1, 0, t0);
            }
            Matrix.perspectiveM(a, 0, 60, (float) w / h, 0.3f, 50);
            g.draw(this, GLES20.GL_TRIANGLES, a, tex, 1, null);
        }
    }
}
