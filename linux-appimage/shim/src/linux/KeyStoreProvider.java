package linux;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.spec.AlgorithmParameterSpec;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.SecretKeySpec;
/** „AndroidKeyStore“: Schlüssel liegen in einer nur für den Benutzer lesbaren Datei. */
public final class KeyStoreProvider extends Provider {
    public KeyStoreProvider() {
        super("AndroidKeyStore", "1.0", "Schlüsselablage");
        put("KeyStore.AndroidKeyStore", Store.class.getName());
        put("KeyGenerator.AES", Gen.class.getName());
    }
    private static Path file(String a) { return new File(App.dir("keys"), a.replaceAll("[^\\w-]", "_")).toPath(); }
    public static final class Gen extends KeyGeneratorSpi {
        private String alias = "key";
        @Override protected void engineInit(SecureRandom r) { }
        @Override protected void engineInit(int n, SecureRandom r) { }
        @Override protected void engineInit(AlgorithmParameterSpec p, SecureRandom r) { alias = ((android.security.keystore.KeyGenParameterSpec) p).alias; }
        @Override protected SecretKey engineGenerateKey() {
            byte[] k = new byte[32];
            new SecureRandom().nextBytes(k);
            try {
                Files.deleteIfExists(file(alias));
                Files.createFile(file(alias), java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")));
                Files.write(file(alias), k);
            } catch (IOException e) { throw new ProviderException(e); }
            return new SecretKeySpec(k, "AES");
        }
    }
    public static final class Store extends KeyStoreSpi {
        @Override public Key engineGetKey(String a, char[] p) { try { return new SecretKeySpec(Files.readAllBytes(file(a)), "AES"); } catch (IOException e) { return null; } }
        @Override public boolean engineContainsAlias(String a) { return Files.exists(file(a)); }
        @Override public void engineDeleteEntry(String a) { try { Files.deleteIfExists(file(a)); } catch (IOException ignored) { } }
        @Override public java.security.cert.Certificate[] engineGetCertificateChain(String a) { return null; }
        @Override public java.security.cert.Certificate engineGetCertificate(String a) { return null; }
        @Override public Date engineGetCreationDate(String a) { return new Date(); }
        @Override public void engineSetKeyEntry(String a, Key k, char[] p, java.security.cert.Certificate[] c) { }
        @Override public void engineSetKeyEntry(String a, byte[] k, java.security.cert.Certificate[] c) { }
        @Override public void engineSetCertificateEntry(String a, java.security.cert.Certificate c) { }
        @Override public Enumeration<String> engineAliases() { return Collections.emptyEnumeration(); }
        @Override public int engineSize() { return 0; }
        @Override public boolean engineIsKeyEntry(String a) { return engineContainsAlias(a); }
        @Override public boolean engineIsCertificateEntry(String a) { return false; }
        @Override public String engineGetCertificateAlias(java.security.cert.Certificate c) { return null; }
        @Override public void engineStore(OutputStream s, char[] p) { }
        @Override public void engineLoad(InputStream s, char[] p) { }
    }
}
