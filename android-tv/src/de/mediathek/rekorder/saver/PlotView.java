package de.mediathek.rekorder.saver;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Zeigt die Engine über OpenGL: neue Punkte kommen als GL_POINTS in eine bleibende Textur,
 * je Bild wird nur diese Textur ausgegeben. Dadurch auch auf dem Chromecast flüssig. (Aus der App „Bunte Vierecke“.)
 */
public final class PlotView extends GLSurfaceView implements GLSurfaceView.Renderer {
    private static final int MAX_POINTS = 20000;
    private static final float FADE = 1.2f;

    private final Engine engine = new Engine(System.nanoTime());
    // nur im GL-Thread benutzt
    private Params p;
    private int sw, sh, tw, th, tex, fbo, progPoint, progQuad;
    private boolean started, repaint;
    private long last;
    private float credit, hold;
    private int[] pixels;
    private IntBuffer upload;
    private final ByteBuffer pts = ByteBuffer.allocateDirect(MAX_POINTS * 12).order(ByteOrder.nativeOrder());
    private final FloatBuffer quad = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final float[] tmp = new float[3];

    /** set: Regler als Text (Params.pack). */
    public PlotView(Context c, String set) {
        super(c);
        p = Params.parse(set);
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 0, 0, 0);
        setPreserveEGLContextOnPause(true);
        setRenderer(this);
    }

    @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
        progPoint = program("attribute vec2 p; attribute vec4 c; uniform vec2 s; varying vec4 v;"
                + "void main(){ v=c; gl_Position=vec4((p+0.5)/s*2.0-1.0,0.0,1.0); gl_PointSize=1.0; }",
                "precision mediump float; varying vec4 v; void main(){ gl_FragColor=v; }");
        progQuad = program("attribute vec2 p; uniform vec2 s; varying highp vec2 t;"
                + "void main(){ t=p*s; gl_Position=vec4(p.x*2.0-1.0,1.0-p.y*2.0,0.0,1.0); }",
                "precision mediump float; varying highp vec2 t; uniform sampler2D x; uniform float f;"
                + "void main(){ gl_FragColor=vec4(texture2D(x,t).rgb*f,1.0); }");
        quad.clear();
        quad.put(new float[]{0, 0, 1, 0, 0, 1, 1, 1}).position(0);
        tex = 0; tw = 0;                   // neue GL-Umgebung: Textur neu anlegen und Bild wieder hochladen
        repaint = true;
        GLES20.glDisable(GLES20.GL_DITHER);
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4);
    }

    @Override public void onSurfaceChanged(GL10 g, int w, int h) {
        if (w != sw || h != sh) started = false;
        sw = w; sh = h;
        Params.area = w * h;
    }

    @Override public void onDrawFrame(GL10 g) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;

        if (!started) {
            engine.reset(p, sw, sh);
            started = true; repaint = true; hold = 0; credit = 0;
        }
        if (repaint) { uploadAll(); repaint = false; }

        float fade = 1;
        if (engine.full) {
            hold += dt;
            float over = hold - p.v[Params.STAND];
            if (over > 0) fade = Math.max(0, 1 - over / FADE);
            if (over > FADE) started = false;
        } else {
            credit = Math.min(MAX_POINTS, credit + dt * Params.TEMPI[p.v[Params.TEMPO]]);
            int count = 0;
            pts.clear();
            while (credit >= 1 && !engine.full) {
                credit--;
                int c = engine.step();
                if (c >= 0) {
                    pts.putFloat(c % engine.w).putFloat(c / engine.w).putInt(engine.color(c, tmp));
                    count++;
                }
                if ((count & 63) == 0 && System.nanoTime() - now > 10_000_000L) { credit = 0; break; }
            }
            if (count > 0) drawPoints(count);
        }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, sw, sh);
        GLES20.glUseProgram(progQuad);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        int cell = p.v[Params.PIXEL];
        GLES20.glUniform2f(GLES20.glGetUniformLocation(progQuad, "s"),
                sw / (float) (engine.w * cell), sh / (float) (engine.h * cell));
        GLES20.glUniform1f(GLES20.glGetUniformLocation(progQuad, "f"), fade);
        int a = GLES20.glGetAttribLocation(progQuad, "p");
        GLES20.glEnableVertexAttribArray(a);
        GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 0, quad);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(a);
    }

    private void drawPoints(int count) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
        GLES20.glViewport(0, 0, tw, th);
        GLES20.glUseProgram(progPoint);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(progPoint, "s"), tw, th);
        int a = GLES20.glGetAttribLocation(progPoint, "p"), c = GLES20.glGetAttribLocation(progPoint, "c");
        GLES20.glEnableVertexAttribArray(a);
        GLES20.glEnableVertexAttribArray(c);
        pts.position(0);
        GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 12, pts);
        pts.position(8);
        GLES20.glVertexAttribPointer(c, 4, GLES20.GL_UNSIGNED_BYTE, true, 12, pts);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count);
        GLES20.glDisableVertexAttribArray(a);
        GLES20.glDisableVertexAttribArray(c);
    }

    private void uploadAll() {
        int w = engine.w, h = engine.h;
        if (pixels == null || pixels.length != w * h) {
            pixels = new int[w * h];
            upload = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        }
        engine.paint(pixels);
        upload.clear();
        upload.put(pixels).position(0);
        int[] id = new int[1];
        if (tex == 0) {
            GLES20.glGenTextures(1, id, 0); tex = id[0];
            GLES20.glGenFramebuffers(1, id, 0); fbo = id[0];
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        if (tw != w || th != h) {
            tw = w; th = h;
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, upload);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0);
        } else {
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, upload);
        }
    }

    private static int program(String vs, String fs) {
        int pr = GLES20.glCreateProgram();
        GLES20.glAttachShader(pr, shader(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(pr, shader(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(pr);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(pr, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new IllegalStateException(GLES20.glGetProgramInfoLog(pr));
        return pr;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }
}
