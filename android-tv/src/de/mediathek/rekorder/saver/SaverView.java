package de.mediathek.rekorder.saver;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/** Zeigt einen gezeichneten Schoner; läuft, solange die Ansicht im Fenster hängt. */
public final class SaverView extends View {
    private final Saver s;
    private long last;

    private SaverView(Context c, Saver s) {
        super(c);
        this.s = s;
        setBackgroundColor(0xFF000000);
    }

    /** null = diesen Namen gibt es nicht. */
    public static View create(Context c, String id) {
        switch (id) {
            case "matrix": return new SaverView(c, new Saver.Matrix());
            case "sterne": return new SaverView(c, new Saver.Stars());
            case "linien": return new SaverView(c, new Saver.Lines());
            case "feuerwerk": return new SaverView(c, new Saver.Fireworks());
            case "plasma": return new SaverView(c, new Saver.Plasma());
            case "uhr": return new SaverView(c, new Saver.Clock());
            case "roehren": return new SaverView(c, new Saver.Pipes());
            case "labyrinth": return new SaverView(c, new Saver.Maze());
            case "spirograph": return new SaverView(c, new Saver.Spiro());
            case "abstractile": return new SaverView(c, new Abstractile());
            case "binaryring": return new SaverView(c, new XsPix.BinaryRing());
            case "boxfit": return new SaverView(c, new XsArt.BoxFit());
            case "cloudlife": return new SaverView(c, new XsPix.CloudLife());
            case "coral": return new SaverView(c, new XsPix.Coral());
            case "deco": return new SaverView(c, new XsArt.Deco());
            case "euler2d": return new SaverView(c, new XsArt.Euler2D());
            case "fadeplot": return new SaverView(c, new XsPix.FadePlot());
            case "flame": return new SaverView(c, new XsPix.Flame());
            case "fluidballs": return new SaverView(c, new XsArt.FluidBalls());
            case "galaxy": return new SaverView(c, new XsPix.Galaxy());
            case "halftone": return new SaverView(c, new XsPix.Halftone());
            case "halo": return new SaverView(c, new XsPix.Halo());
            case "hexadrop": return new SaverView(c, new XsArt.HexaDrop());
            case "interaggregate": return new SaverView(c, new XsPix.Interaggregate());
            case "moire": return new SaverView(c, new XsPix.Moire());
            case "squiral": return new SaverView(c, new XsPix.Squiral());
            case "substrate": return new SaverView(c, new XsPix.Substrate());
            case "thornbird": return new SaverView(c, new XsPix.Thornbird());
            case "schwarz": {
                View v = new View(c);
                v.setBackgroundColor(0xFF000000);
                return v;
            }
            default: return XsGl.create(c, id);
        }
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { if (w > 0 && h > 0) s.size(w, h); }

    @Override protected void onDraw(Canvas c) {
        if (s.w == 0) return;
        long now = System.nanoTime();
        s.draw(c, last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f));
        last = now;
        if (s.fps >= 60) postInvalidateOnAnimation(); else postInvalidateDelayed(Math.max(1, 1000 / s.fps - (System.nanoTime() - now) / 1_000_000));
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        s.w = 0;
        s.release();
    }
}
