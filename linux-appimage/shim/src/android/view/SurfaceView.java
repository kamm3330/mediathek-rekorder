package android.view;

import android.graphics.Canvas;
/** Videofläche: stanzt ein durchsichtiges Loch; darunter liegt das mpv-Fenster. */
public class SurfaceView extends View {
    /** Zeigt gerade ein Player hier sein Bild? */
    public linux.MpvPlayer player;
    public SurfaceView(android.content.Context c) { super(c); }
    @Override public void draw(Canvas c) {
        java.awt.Composite o = c.g.getComposite();
        if (player != null && player.hasPicture()) c.g.setComposite(java.awt.AlphaComposite.Clear);
        else { c.g.setComposite(java.awt.AlphaComposite.Src); c.g.setPaint(java.awt.Color.BLACK); }
        c.g.fillRect(0, 0, getWidth(), getHeight());
        c.g.setComposite(o);
    }
    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) { if (player != null) player.place(); }
    @Override protected void onAttachedToWindow() { if (player != null) player.place(); }
    @Override protected void onDetachedFromWindow() { if (player != null) player.place(); }
}
