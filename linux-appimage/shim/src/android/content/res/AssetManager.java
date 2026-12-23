package android.content.res;

public class AssetManager {
    public java.io.InputStream open(String n) throws java.io.IOException {
        java.io.InputStream in = AssetManager.class.getResourceAsStream("/assets/" + n);
        if (in == null) throw new java.io.FileNotFoundException(n);
        return in;
    }
}
