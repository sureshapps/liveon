package app.liveon.daily;

import java.security.SecureRandom;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets;

public class Seal {
    public static byte[] encrypt(String report, char[] password) throws Exception {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        PBEKeySpec spec = new PBEKeySpec(password, salt, 600000, 256);
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
        byte[] ciphertext = aes.doFinal(report.getBytes(StandardCharsets.UTF_8));
        return java.nio.ByteBuffer.allocate(28 + ciphertext.length)
            .put(salt).put(aes.getIV()).put(ciphertext).array();
    }
}
