package android.security.keystore;

public class KeyGenParameterSpec implements java.security.spec.AlgorithmParameterSpec {
    public final String alias;
    private KeyGenParameterSpec(String a) { alias = a; }
    public static class Builder {
        private final String a;
        public Builder(String alias, int purposes) { a = alias; }
        public Builder setBlockModes(String... m) { return this; }
        public Builder setEncryptionPaddings(String... m) { return this; }
        public Builder setKeySize(int n) { return this; }
        public KeyGenParameterSpec build() { return new KeyGenParameterSpec(a); }
    }
}
