package de.mediathek.rekorder.core;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Text mit einem Passwort verschlüsseln (PBKDF2, AES-256-GCM), für die Passwörter in exportierten Einstellungen. */
public final class Secret {
    private Secret() {}

    private static final int ROUNDS = 210_000, SALT = 16, IV = 12;

    public static class Wrong extends Exception { Wrong() { super("Falsches Passwort oder beschädigte Datei"); } }

    private static SecretKeySpec key(String pass, byte[] salt, int rounds) throws Exception {
        PBEKeySpec s = new PBEKeySpec(pass.toCharArray(), salt, rounds, 256);
        return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).getEncoded(), "AES");
    }

    /** Ergebnis: Runden:Base64(Salz, IV, Daten). */
    public static String lock(String text, String pass) throws Exception {
        byte[] head = new byte[SALT + IV];
        new SecureRandom().nextBytes(head);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key(pass, Arrays.copyOf(head, SALT), ROUNDS), new GCMParameterSpec(128, head, SALT, IV));
        byte[] d = c.doFinal(text.getBytes(StandardCharsets.UTF_8)), r = Arrays.copyOf(head, head.length + d.length);
        System.arraycopy(d, 0, r, head.length, d.length);
        return ROUNDS + ":" + Base64.getEncoder().encodeToString(r);
    }

    public static String open(String s, String pass) throws Exception {
        try {
            int k = s.indexOf(':'), rounds = Integer.parseInt(s.substring(0, k));
            if (rounds < 1 || rounds > 5_000_000) throw new Wrong();
            byte[] b = Base64.getDecoder().decode(s.substring(k + 1));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(pass, Arrays.copyOf(b, SALT), rounds), new GCMParameterSpec(128, b, SALT, IV));
            return new String(c.doFinal(b, SALT + IV, b.length - SALT - IV), StandardCharsets.UTF_8);
        } catch (javax.crypto.BadPaddingException | IllegalArgumentException | IndexOutOfBoundsException e) {
            throw new Wrong();
        }
    }
}
