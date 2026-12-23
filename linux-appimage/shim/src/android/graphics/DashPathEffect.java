package android.graphics;

public class DashPathEffect extends PathEffect {
    public final float[] on; public final float phase;
    public DashPathEffect(float[] o, float p) { on = o; phase = p; }
}
