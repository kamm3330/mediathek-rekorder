package android.graphics;

public class Matrix {
    public java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform();
    public boolean postRotate(float d) { t.preConcatenate(java.awt.geom.AffineTransform.getRotateInstance(Math.toRadians(d))); return true; }
    public boolean postScale(float x, float y) { t.preConcatenate(java.awt.geom.AffineTransform.getScaleInstance(x, y)); return true; }
    public void setScale(float x, float y) { t.setToScale(x, y); }
    public boolean postTranslate(float x, float y) { t.preConcatenate(java.awt.geom.AffineTransform.getTranslateInstance(x, y)); return true; }
}
