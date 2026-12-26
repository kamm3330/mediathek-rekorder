package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;

import de.mediathek.rekorder.core.Astro;
import de.mediathek.rekorder.core.Solar;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Das Sonnensystem in 3D (OpenGL ES 2). Welt = Ekliptik, z nach Norden; alles wird relativ zum betrachteten Körper gezeichnet.
 * ◄► ▲▼ Kamera drehen, Kanal ▲▼ Zoom, OK = Klick.
 */
final class SolarView extends FrameLayout implements GLSurfaceView.Renderer {
    static final double MIN_JD = 2378497, MAX_JD = 2488070; // 1800 bis 2100

    /** Betrachteter Körper; null = ganzes System. */
    volatile Solar.Body target;
    volatile double az = 60, el = 32, dist = 135;
    volatile double jd = Astro.jd(System.currentTimeMillis());
    /** Tage je Sekunde; live = Gerätezeit. */
    volatile double speed;
    volatile boolean live = true, real, names = true;
    private final GLSurfaceView gl;
    private final Labels labels;
    private final float dp;

    SolarView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setId(generateViewId());
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        gl = new GLSurfaceView(c);
        gl.setFocusable(false);
        gl.setEGLContextClientVersion(2);
        gl.setEGLConfigChooser(8, 8, 8, 0, 24, 0);
        gl.setPreserveEGLContextOnPause(true);
        gl.setRenderer(this);
        addView(gl, new LayoutParams(-1, -1));
        labels = new Labels(c);
        addView(labels, new LayoutParams(-1, -1));
    }

    void start() { last = 0; gl.onResume(); }

    void stop() { gl.onPause(); }

    /** Körper wählen; die Kamera fliegt hin. */
    void look(Solar.Body b) {
        target = b;
        dist = b == null ? real ? 150 : 135 : size(b, real ? 1 : 0) * (b.name.equals("Saturn") ? 9 : b.moons.isEmpty() ? 5 : 7.5);
        if (b == null) el = Math.max(el, 25);
        else if (b != Solar.MAIN.get(0)) { // von der beleuchteten Seite, etwas schräg
            double[] v = Solar.sun(b.parent != null ? b.parent : b, jd);
            az = (Math.toDegrees(Math.atan2(-v[1], -v[0])) + 48 + 360) % 360;
            el = 18;
        }
    }

    void copy(SolarView o) {
        target = o.target; az = o.az; el = o.el; dist = o.dist; jd = o.jd; speed = o.speed; live = o.live; real = o.real; names = o.names;
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        double s = e.getRepeatCount() > 4 ? 4 : 6;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: az = (az - s + 360) % 360; return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: az = (az + s) % 360; return true;
            case KeyEvent.KEYCODE_DPAD_UP: el = Math.min(89, el + s); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: el = Math.max(-89, el - s); return true;
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_ZOOM_IN: zoom(1 / 1.25); return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_ZOOM_OUT: zoom(1.25); return true;
            default: return super.onKeyDown(k, e);
        }
    }

    void zoom(double f) {
        double min = target == null ? size(Solar.MAIN.get(0), real ? 1 : 0) * 1.6 : size(target, real ? 1 : 0) * 1.6;
        dist = Math.max(min, Math.min(260, dist * f));
    }

    @Override protected void onFocusChanged(boolean f, int d, Rect r) {
        super.onFocusChanged(f, d, r);
        labels.invalidate();
    }

    // ------------------------------------------------------------------ Maßstab

    /** Abstand AE → Bild; m: 0 = gestaucht (Wurzel), 1 = echte Verhältnisse. */
    private static double far(double r, double m) { return 10 * Math.sqrt(r) * (1 - m) + 2 * r * m; }

    /** Größen immer stark vergrößert, sonst wäre nichts zu sehen. */
    private static double size(Solar.Body b, double m) {
        double s = .35 * Math.pow(b.radius / 6371, .45);
        if (b.parent != null) s = Math.min(s, .35 * Math.pow(b.parent.radius / 6371, .45) * .4);
        return s * (1 - m * .88);
    }

    private static double moonDist(Solar.Body b, double m) {
        return size(b.parent, m) * (1.5 + .3 * Math.sqrt(b.orbit / b.parent.radius) + (b.parent.name.equals("Saturn") ? .7 : 0));
    }

    private double[] pos(Solar.Body b) {
        if (b.parent != null) {
            double[] p = pos(b.parent), d = Solar.moonDir(b, now);
            double r = moonDist(b, mode);
            for (int i = 0; i < 3; i++) p[i] += d[i] * r;
            return p;
        }
        double[] v = Solar.sun(b, now);
        double r = Solar.len(v);
        if (r == 0) return v;
        for (int i = 0; i < 3; i++) v[i] *= far(r, mode) / r;
        return v;
    }

    // ------------------------------------------------------------------ OpenGL

    private static final String F = "float far(float r){return mix(10.0*sqrt(r),2.0*r,uMode);}\n";
    private static final String BALL_V = "attribute vec3 aP;uniform mat4 uVP;uniform mat3 uRot;uniform vec3 uPos;uniform float uR;varying vec3 vN;varying vec3 vW;varying vec2 vT;attribute vec2 aT;"
            + "void main(){vN=uRot*aP;vW=uPos+vN*uR;vT=aT;gl_Position=uVP*vec4(vW,1.0);}";
    private static final String BALL_F = "precision highp float;varying vec3 vN;varying vec3 vW;varying vec2 vT;uniform sampler2D uTex,uNight,uCloud;uniform vec3 uSun,uEye,uColor,uAir;uniform float uHas,uGlow,uEarth;"
            + "void main(){vec3 n=normalize(vN);vec3 c=mix(uColor,texture2D(uTex,vT).rgb,uHas);vec3 v=normalize(uEye-vW);float rim=1.0-max(dot(n,v),0.0);"
            + "if(uGlow>0.5){gl_FragColor=vec4(c*(1.12-0.35*rim)+vec3(0.12,0.07,0.0),1.0);return;}"
            + "float d=dot(n,uSun);float l=smoothstep(-0.08,0.35,d)*(0.55+0.45*max(d,0.0));"
            + "vec3 r=c*(l*1.15+0.045);"
            + "if(uEarth>0.5){float k=texture2D(uCloud,vT).r;r=mix(r,vec3(l*1.1+0.02),k*0.85);r+=texture2D(uNight,vT).rgb*(1.0-smoothstep(-0.12,0.1,d))*(1.0-k*0.6)*1.3;}"
            + "r+=uAir*pow(rim,3.0)*(l+0.03);gl_FragColor=vec4(r,1.0);}";
    private static final String RING_V = "attribute vec3 aP;uniform mat4 uVP;uniform mat3 uRot;uniform vec3 uPos;uniform float uR,uIn,uOut;varying vec3 vP;varying float vT;"
            + "void main(){float k=mix(uIn,uOut,aP.z);vP=uRot*vec3(aP.xy*k,0.0);vT=aP.z;gl_Position=uVP*vec4(uPos+vP*uR,1.0);}";
    private static final String RING_F = "precision highp float;varying vec3 vP;varying float vT;uniform sampler2D uTex;uniform vec3 uSun;uniform vec4 uColor;uniform float uHas;"
            + "void main(){vec4 c=mix(uColor,texture2D(uTex,vec2(vT,0.5)),uHas);float b=dot(vP,uSun);float q=length(vP-b*uSun);float s=b<0.0?smoothstep(0.96,1.03,q):1.0;gl_FragColor=vec4(c.rgb*(0.1+0.95*s),c.a);}";
    private static final String GLOW_V = "attribute vec3 aP;uniform mat4 uVP;uniform vec3 uPos,uX,uY;uniform float uR;varying vec2 vQ;void main(){vQ=aP.xy;gl_Position=uVP*vec4(uPos+(uX*aP.x+uY*aP.y)*uR,1.0);}";
    private static final String GLOW_F = "precision mediump float;varying vec2 vQ;void main(){float r=length(vQ);float g=pow(max(0.0,1.0-r),2.6);gl_FragColor=vec4(vec3(1.0,0.78,0.42)*g,1.0);}";
    private static final String ORBIT_V = "uniform float uMode;" + F + "attribute vec3 aP;uniform mat4 uVP;uniform vec3 uT;void main(){float r=length(aP);gl_Position=uVP*vec4(aP*(far(r)/r)-uT,1.0);}";
    private static final String CIRCLE_V = "attribute vec3 aP;uniform mat4 uVP;uniform vec3 uPos,uX,uY;uniform float uR;void main(){gl_Position=uVP*vec4(uPos+(uX*aP.x+uY*aP.y)*uR,1.0);}";
    private static final String FLAT_F = "precision mediump float;uniform vec4 uColor;void main(){gl_FragColor=uColor;}";
    /** Sterne im Unendlichen; aS = Größe. */
    private static final String STAR_V = "attribute vec3 aP;attribute vec4 aC;uniform mat4 uVP;uniform float uDp;varying vec3 vC;void main(){vC=aC.rgb;gl_Position=uVP*vec4(aP*400.0,1.0);gl_PointSize=aC.a*uDp;}";
    /** Asteroiden: aP = Halbachse, Anfangswinkel, Höhe. */
    private static final String BELT_V = "uniform float uMode;" + F + "attribute vec3 aP;uniform mat4 uVP;uniform vec3 uT;uniform float uDay,uDp;varying vec3 vC;"
            + "void main(){float w=aP.y+uDay*0.01720210/(aP.x*sqrt(aP.x));vec3 q=vec3(cos(w),sin(w),aP.z*sin(w+aP.y*7.0));vC=vec3(0.62,0.56,0.5)*(0.5+0.5*fract(aP.y*31.0));gl_Position=uVP*vec4(q*far(aP.x)-uT,1.0);gl_PointSize=1.3*uDp;}";
    private static final String POINT_F = "precision mediump float;varying vec3 vC;void main(){vec2 q=gl_PointCoord-0.5;float a=1.0-smoothstep(0.25,0.5,length(q));gl_FragColor=vec4(vC*a,a);}";

    /** Übersetztes Programm; Namen der Uniforms werden gemerkt. */
    private static final class Prog {
        final int id;
        private final Map<String, Integer> u = new HashMap<>();

        Prog(String v, String f) {
            id = GLES20.glCreateProgram();
            GLES20.glAttachShader(id, shader(GLES20.GL_VERTEX_SHADER, v));
            GLES20.glAttachShader(id, shader(GLES20.GL_FRAGMENT_SHADER, f));
            GLES20.glBindAttribLocation(id, 0, "aP");
            GLES20.glBindAttribLocation(id, 1, v.contains("aT;") ? "aT" : "aC");
            GLES20.glLinkProgram(id);
            int[] ok = new int[1];
            GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0);
            if (ok[0] == 0) throw new IllegalStateException("GL: " + GLES20.glGetProgramInfoLog(id));
        }

        private static int shader(int type, String src) {
            int s = GLES20.glCreateShader(type);
            GLES20.glShaderSource(s, src);
            GLES20.glCompileShader(s);
            int[] ok = new int[1];
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) throw new IllegalStateException("GL: " + GLES20.glGetShaderInfoLog(s));
            return s;
        }

        int u(String n) { return u.computeIfAbsent(n, k -> GLES20.glGetUniformLocation(id, k)); }

        void use(float[] vp) {
            GLES20.glUseProgram(id);
            GLES20.glUniformMatrix4fv(u("uVP"), 1, false, vp, 0);
        }

        void f(String n, double v) { GLES20.glUniform1f(u(n), (float) v); }

        void v(String n, double[] v) { GLES20.glUniform3f(u(n), (float) v[0], (float) v[1], (float) v[2]); }

        void color(String n, int c) { GLES20.glUniform3f(u(n), (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f); }

        void color(String n, int c, float a) { GLES20.glUniform4f(u(n), (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, a); }
    }

    private Prog ball, ring, glow, orbit, circle, star, belt;
    private int bBall, bBallT, bBallI, bRing, bQuad, bCircle, bStars, bStarC, bBelt, nIndex, nStars, nBelt;
    private final Map<Solar.Body, Integer> orbits = new HashMap<>();
    private volatile Map<String, Integer> tex = new HashMap<>();
    private int width, height;
    private long last;
    /** Zustand des laufenden Bildes. */
    private double now, mode = -1, shown = -1;
    private double[] center;
    private Solar.Body shownTarget;
    private double[] fly = new double[3];
    private final float[] proj = new float[16], view = new float[16], vp = new float[16];

    private static FloatBuffer fb(float[] a) {
        FloatBuffer b = ByteBuffer.allocateDirect(a.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(a).position(0);
        return b;
    }

    private static int buffer(float[] a) {
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, a.length * 4, fb(a), GLES20.GL_STATIC_DRAW);
        return id[0];
    }

    private static void attr(int loc, int buf, int n) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf);
        GLES20.glEnableVertexAttribArray(loc);
        GLES20.glVertexAttribPointer(loc, n, GLES20.GL_FLOAT, false, 0, 0);
    }

    @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
        tex = new HashMap<>();
        orbits.clear();
        ball = new Prog(BALL_V, BALL_F);
        ring = new Prog(RING_V, RING_F);
        glow = new Prog(GLOW_V, GLOW_F);
        orbit = new Prog(ORBIT_V, FLAT_F);
        circle = new Prog(CIRCLE_V, FLAT_F);
        star = new Prog(STAR_V, POINT_F);
        belt = new Prog(BELT_V, POINT_F);
        int nx = 64, ny = 32;
        float[] p = new float[(nx + 1) * (ny + 1) * 3], t = new float[(nx + 1) * (ny + 1) * 2];
        for (int y = 0, i = 0; y <= ny; y++) for (int x = 0; x <= nx; x++, i++) {
            double lat = Math.PI / 2 - Math.PI * y / ny, lon = -Math.PI + 2 * Math.PI * x / nx;
            p[i * 3] = (float) (Math.cos(lat) * Math.cos(lon));
            p[i * 3 + 1] = (float) (Math.cos(lat) * Math.sin(lon));
            p[i * 3 + 2] = (float) Math.sin(lat);
            t[i * 2] = (float) x / nx;
            t[i * 2 + 1] = (float) y / ny;
        }
        short[] ix = new short[nx * ny * 6];
        int n = 0;
        for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            int a = y * (nx + 1) + x, b = a + nx + 1;
            for (int v : new int[]{a, b, a + 1, a + 1, b, b + 1}) ix[n++] = (short) v;
        }
        nIndex = n;
        bBall = buffer(p);
        bBallT = buffer(t);
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        bBallI = id[0];
        ShortBuffer sb = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        sb.put(ix).position(0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, bBallI);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, n * 2, sb, GLES20.GL_STATIC_DRAW);
        float[] r = new float[129 * 6], ci = new float[129 * 3];
        for (int i = 0; i <= 128; i++) {
            float x = (float) Math.cos(i * Math.PI / 64), y = (float) Math.sin(i * Math.PI / 64);
            r[i * 6] = r[i * 6 + 3] = ci[i * 3] = x;
            r[i * 6 + 1] = r[i * 6 + 4] = ci[i * 3 + 1] = y;
            r[i * 6 + 5] = 1;
        }
        bRing = buffer(r);
        bCircle = buffer(ci);
        bQuad = buffer(new float[]{-1, -1, 0, 1, -1, 0, -1, 1, 0, 1, 1, 0});
        Random rnd = new Random(7);
        nBelt = 2600;
        float[] b = new float[nBelt * 3];
        for (int i = 0; i < nBelt; i++) {
            boolean kuiper = i >= 1500;
            b[i * 3] = (float) (kuiper ? 39 + 9 * rnd.nextDouble() : 2.2 + 1.1 * (rnd.nextDouble() + rnd.nextDouble()) / 2 * 1.0);
            b[i * 3 + 1] = (float) (rnd.nextDouble() * 2 * Math.PI);
            b[i * 3 + 2] = (float) (rnd.nextGaussian() * .08);
        }
        bBelt = buffer(b);
        nStars = 0;
        new Thread(() -> loadAll(), "earth-bilder").start();
        GLES20.glClearColor(0, 0, 0, 1);
    }

    /** Sterne und Oberflächen im Hintergrund lesen, dann im GL-Thread übertragen. */
    private void loadAll() {
        try {
            SkyView.Data d = SkyView.data(getContext());
            float[] p = new float[d.stars * 3], c = new float[d.stars * 4];
            for (int i = 0; i < d.stars; i++) {
                double ra = Math.atan2(d.xyz[i * 3 + 1], d.xyz[i * 3]), de = Math.asin(Math.max(-1, Math.min(1, d.xyz[i * 3 + 2])));
                double[] v = Solar.ecliptic(ra, de);
                for (int k = 0; k < 3; k++) p[i * 3 + k] = (float) v[k];
                float f = Math.max(.25f, Math.min(1, 1.1f - d.mag[i] * .14f));
                c[i * 4] = (d.color[i] >> 16 & 255) / 255f * f;
                c[i * 4 + 1] = (d.color[i] >> 8 & 255) / 255f * f;
                c[i * 4 + 2] = (d.color[i] & 255) / 255f * f;
                c[i * 4 + 3] = Math.max(1.2f, 3.6f - d.mag[i] * .45f);
            }
            gl.queueEvent(() -> { bStars = buffer(p); bStarC = buffer(c); nStars = d.stars; });
        } catch (Exception ignored) { /* dann eben ohne Sterne */ }
        for (String n : new String[]{"sun", "earth", "earth_clouds", "earth_night", "moon", "jupiter", "ring", "saturn", "mars", "venus", "mercury", "uranus", "neptune"}) {
            try (InputStream in = getContext().getAssets().open("solar/" + n + (n.equals("ring") ? ".png" : ".jpg"))) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inPremultiplied = !n.equals("ring");
                if (!n.equals("ring")) o.inPreferredConfig = Bitmap.Config.RGB_565;
                Bitmap b = BitmapFactory.decodeStream(in, null, o);
                if (b != null) gl.queueEvent(() -> upload(n, b));
            } catch (Exception | OutOfMemoryError ignored) { /* Körper bleibt einfarbig */ }
        }
    }

    private void upload(String n, Bitmap b) {
        int[] id = new int[1];
        GLES20.glGenTextures(1, id, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0]);
        boolean r = n.equals("ring");
        if (r) { // nicht vormultipliziert: Punkte selbst übergeben
            ByteBuffer q = ByteBuffer.allocateDirect(b.getByteCount());
            b.copyPixelsToBuffer(q);
            q.position(0);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, b.getWidth(), 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, q);
        } else {
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        }
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, r ? GLES20.GL_LINEAR : GLES20.GL_LINEAR_MIPMAP_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, r ? GLES20.GL_CLAMP_TO_EDGE : GLES20.GL_REPEAT);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        b.recycle();
        tex.put(n, id[0]);
    }

    @Override public void onSurfaceChanged(GL10 g, int w, int h) {
        width = w;
        height = h;
        GLES20.glViewport(0, 0, w, h);
    }

    private static double[] minus(double[] a, double[] b) { return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }

    private static double[] unit(double[] a) {
        double l = Solar.len(a);
        return l == 0 ? new double[]{0, 0, 1} : new double[]{a[0] / l, a[1] / l, a[2] / l};
    }

    private boolean bind(Prog p, int unit, String sampler, String name) {
        Integer t = tex.get(name);
        GLES20.glUniform1i(p.u(sampler), unit);
        if (t == null) return false;
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t);
        return true;
    }

    @Override public void onDrawFrame(GL10 g) {
        long t = System.nanoTime();
        double dt = last == 0 ? 0 : Math.min(.1, (t - last) / 1e9);
        last = t;
        if (live) jd = Astro.jd(System.currentTimeMillis());
        else jd = Math.max(MIN_JD, Math.min(MAX_JD, jd + speed * dt));
        now = jd;
        double want = real ? 1 : 0;
        mode = mode < 0 ? want : mode + (want - mode) * Math.min(1, dt * 4);
        if (Math.abs(mode - want) < .001) mode = want;

        // Ziel wechseln: der alte Mittelpunkt gleitet zum neuen
        Solar.Body tg = target;
        double[] c = tg == null ? new double[3] : pos(tg);
        if (center != null && tg != shownTarget) for (int i = 0; i < 3; i++) fly[i] = center[i] - c[i];
        shownTarget = tg;
        double k = Math.exp(-dt * 3.5);
        center = new double[3];
        for (int i = 0; i < 3; i++) { fly[i] *= k; center[i] = c[i] + fly[i]; }
        shown = shown < 0 ? dist : shown * Math.pow(dist / shown, 1 - k);
        double a = Math.toRadians(az), e = Math.toRadians(el);
        double[] eye = {shown * Math.cos(e) * Math.cos(a), shown * Math.cos(e) * Math.sin(a), shown * Math.sin(e)};
        Matrix.setLookAtM(view, 0, (float) eye[0], (float) eye[1], (float) eye[2], 0, 0, 0, 0, 0, 1);
        double near = Math.max(.002, shown * .02);
        Matrix.perspectiveM(proj, 0, 42, (float) width / Math.max(1, height), (float) near, (float) (near + 700));

        GLES20.glDepthMask(true);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);

        // Sterne: nur die Drehung der Kamera zählt
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        float[] rot = view.clone(), sp = new float[16];
        rot[12] = rot[13] = rot[14] = 0;
        Matrix.multiplyMM(sp, 0, proj, 0, rot, 0);
        if (nStars > 0) {
            star.use(sp);
            star.f("uDp", dp * .8);
            attr(0, bStars, 3);
            attr(1, bStarC, 4);
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, nStars);
            GLES20.glDisableVertexAttribArray(1);
        }
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);

        // Körper (undurchsichtig)
        List<Object[]> l = new ArrayList<>();
        for (Solar.Body b : Solar.BODIES) {
            Solar.Body home = tg == null ? null : tg.parent != null ? tg.parent : tg;
            if (b.parent != null && b.parent != home && shown > 25) continue; // zu klein, um etwas zu sehen
            l.add(new Object[]{b, minus(pos(b), center)});
        }
        double[] sun = minus(new double[3], center);
        GLES20.glDisable(GLES20.GL_BLEND);
        ball.use(vp);
        ball.v("uEye", eye);
        attr(0, bBall, 3);
        attr(1, bBallT, 2);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, bBallI);
        for (Object[] o : l) {
            Solar.Body b = (Solar.Body) o[0];
            double[] p = (double[]) o[1];
            GLES20.glUniformMatrix3fv(ball.u("uRot"), 1, false, axes(b), 0);
            ball.v("uPos", p);
            ball.f("uR", size(b, mode));
            ball.v("uSun", unit(minus(sun, p)));
            ball.color("uColor", b.color);
            ball.f("uGlow", b == Solar.MAIN.get(0) ? 1 : 0);
            boolean earth = b.name.equals("Erde") && tex.containsKey("earth_night") && tex.containsKey("earth_clouds");
            ball.f("uEarth", earth ? 1 : 0);
            bind(ball, 1, "uNight", "earth_night");
            bind(ball, 2, "uCloud", "earth_clouds");
            ball.f("uHas", b.texture != null && bind(ball, 0, "uTex", b.texture) ? 1 : 0);
            ball.color("uAir", b.name.equals("Erde") ? 0x5090FF : b.name.equals("Venus") ? 0x605030 : b.name.equals("Uranus") || b.name.equals("Neptun") ? 0x304858 : b.name.equals("Titan") ? 0x604010 : 0);
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, nIndex, GLES20.GL_UNSIGNED_SHORT, 0);
        }
        GLES20.glDisableVertexAttribArray(1);

        // Bahnen, Asteroiden, Ringe, Glanz
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glDepthMask(false);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glLineWidth(Math.max(1, dp));
        orbit.use(vp);
        orbit.f("uMode", mode);
        orbit.v("uT", center);
        for (Solar.Body b : Solar.MAIN) {
            if (b.planet < 0) continue;
            attr(0, path(b), 3);
            orbit.color("uColor", b.color, b == tg ? .75f : .33f);
            GLES20.glDrawArrays(GLES20.GL_LINE_STRIP, 0, 361);
        }
        circle.use(vp);
        attr(0, bCircle, 3);
        for (Object[] o : l) {
            Solar.Body b = (Solar.Body) o[0];
            if (b.parent == null) continue;
            circle.v("uPos", minus(pos(b.parent), center));
            circle.v("uX", Solar.onOrbit(b, 0));
            circle.v("uY", Solar.onOrbit(b, Math.PI / 2));
            circle.f("uR", moonDist(b, mode));
            circle.color("uColor", 0xFFFFFF, b == tg ? .6f : .2f);
            GLES20.glDrawArrays(GLES20.GL_LINE_STRIP, 0, 129);
        }
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        belt.use(vp);
        belt.f("uMode", mode);
        belt.v("uT", center);
        belt.f("uDay", now - 2451545);
        belt.f("uDp", dp);
        attr(0, bBelt, 3);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, nBelt);

        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        for (Object[] o : l) {
            Solar.Body b = (Solar.Body) o[0];
            boolean s = b.name.equals("Saturn");
            if (!s && !b.name.equals("Uranus")) continue;
            double[] p = (double[]) o[1];
            ring.use(vp);
            GLES20.glUniformMatrix3fv(ring.u("uRot"), 1, false, axes(b), 0);
            ring.v("uPos", p);
            ring.f("uR", size(b, mode));
            ring.v("uSun", unit(minus(sun, p)));
            ring.f("uIn", s ? 1.28 : 1.98);
            ring.f("uOut", s ? 2.41 : 2.03);
            ring.color("uColor", 0xB0B8C0, s ? 0 : .45f);
            ring.f("uHas", s && bind(ring, 0, "uTex", "ring") ? 1 : 0);
            attr(0, bRing, 3);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 258);
        }
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        glow.use(vp);
        glow.v("uPos", sun);
        GLES20.glUniform3f(glow.u("uX"), view[0], view[4], view[8]);
        GLES20.glUniform3f(glow.u("uY"), view[1], view[5], view[9]);
        glow.f("uR", size(Solar.MAIN.get(0), mode) * 3.4);
        attr(0, bQuad, 3);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        names(l, tg);
    }

    private float[] axes(Solar.Body b) {
        double[][] x = Solar.axes(b, now);
        if (b.parent != null && b.texture == null) x = new double[][]{{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        float[] m = new float[9];
        for (int i = 0; i < 9; i++) m[i] = (float) x[i / 3][i % 3];
        return m;
    }

    /** Bahn eines Planeten als 361 Punkte in AE. */
    private int path(Solar.Body b) {
        Integer id = orbits.get(b);
        if (id != null) return id;
        float[] p = new float[361 * 3];
        double y = Solar.year(b);
        for (int i = 0; i <= 360; i++) {
            double[] v = Solar.sun(b, 2461000 + y * (i % 360) / 360);
            for (int k = 0; k < 3; k++) p[i * 3 + k] = (float) v[k];
        }
        int n = buffer(p);
        orbits.put(b, n);
        return n;
    }

    // ------------------------------------------------------------------ Namen

    private static final class Name { String t; float x, y, r; int color; boolean main; }

    private void names(List<Object[]> l, Solar.Body tg) {
        List<Name> r = new ArrayList<>();
        if (names) {
            Solar.Body home = tg == null ? null : tg.parent != null ? tg.parent : tg;
            List<Object[]> order = new ArrayList<>();
            for (Object[] o : l) if (o[0] == tg) order.add(o);
            for (Object[] o : l) if (o[0] != tg && ((Solar.Body) o[0]).parent == null) order.add(o);
            for (Object[] o : l) if (o[0] != tg && ((Solar.Body) o[0]).parent != null) order.add(o);
            float[] q = new float[4];
            for (Object[] o : order) {
                Solar.Body b = (Solar.Body) o[0];
                if (b.parent != null && b.parent != home) continue;
                double[] p = (double[]) o[1];
                Matrix.multiplyMV(q, 0, vp, 0, new float[]{(float) p[0], (float) p[1], (float) p[2], 1}, 0);
                if (q[3] <= 0) continue;
                Name n = new Name();
                n.t = b.name;
                n.x = (q[0] / q[3] + 1) / 2 * width;
                n.y = (1 - q[1] / q[3]) / 2 * height;
                n.r = (float) (size(b, mode) / q[3] * height / 2 / Math.tan(Math.toRadians(21)));
                n.color = b == tg ? 0xFFFFFFFF : b.color;
                n.main = b == tg;
                if (n.x < 0 || n.y < 0 || n.x > width || n.y > height) continue;
                r.add(n);
            }
        }
        labels.set(r);
    }

    private final class Labels extends View {
        private volatile List<Name> list = new ArrayList<>();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Labels(Context c) { super(c); }

        void set(List<Name> l) { list = l; postInvalidateOnAnimation(); }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            List<float[]> used = new ArrayList<>();
            for (Name n : list) {
                p.setTextSize((n.main ? 15 : 12.5f) * dp);
                float tw = p.measureText(n.t), x = n.x + n.r * .72f + 4 * dp, y = n.y + n.r * .72f + 10 * dp;
                if (x + tw > w - 4 * dp) x = n.x - n.r * .72f - 4 * dp - tw;
                y = Math.max(14 * dp, Math.min(h - 6 * dp, y));
                float[] b = {x - 2 * dp, y - p.getTextSize(), x + tw + 2 * dp, y + 3 * dp};
                boolean hit = false;
                for (float[] o : used) hit |= b[0] < o[2] && o[0] < b[2] && b[1] < o[3] && o[1] < b[3];
                if (hit) continue;
                used.add(b);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * dp);
                p.setColor(0xB0000000);
                c.drawText(n.t, x, y, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(n.color);
                c.drawText(n.t, x, y, p);
            }
            if (SolarView.this.isFocused()) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * dp);
                p.setColor(Ui.ACCENT);
                c.drawRect(1.5f * dp, 1.5f * dp, w - 1.5f * dp, h - 1.5f * dp, p);
            }
        }
    }
}
