package com.schoolmanagement.finance.online;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Keeps a school's gateway secrets encrypted in the database (AES-256-GCM),
 * with a key only the application holds: {@code PAYMENTS_ENCRYPTION_KEY}, 32
 * random bytes in base64, from the environment and never from a file in the
 * repository. Without it online payments are simply unavailable.
 *
 * <p>The same key, through HMAC, also makes each invoice's pay-link token:
 * unguessable, and the same every time it is asked for, so nothing secret
 * needs storing to send the same link in every reminder.
 */
@Component
public class SecretBox {

    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    public SecretBox(@Value("${app.payments.encryption-key:}") String base64Key) {
        SecretKeySpec parsed = null;
        if (base64Key != null && !base64Key.isBlank()) {
            byte[] bytes = Base64.getDecoder().decode(base64Key.trim());
            if (bytes.length != 32) {
                throw new IllegalStateException("PAYMENTS_ENCRYPTION_KEY must be 32 bytes in base64");
            }
            parsed = new SecretKeySpec(bytes, "AES");
        }
        this.key = parsed;
    }

    public boolean isConfigured() {
        return key != null;
    }

    public String encrypt(String plain) {
        require();
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + sealed.length)
                    .put(nonce).put(sealed).array());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not encrypt", exception);
        }
    }

    public String decrypt(String box) {
        require();
        try {
            byte[] all = Base64.getDecoder().decode(box);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, NONCE_BYTES));
            return new String(cipher.doFinal(all, NONCE_BYTES, all.length - NONCE_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Could not decrypt a stored secret", exception);
        }
    }

    /** 22 URL-safe characters (128 bits), always the same for the same text. */
    public String token(String text) {
        require();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getEncoded(), "HmacSHA256"));
            byte[] digest = mac.doFinal(("pay-link:" + text).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(java.util.Arrays.copyOf(digest, 16));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is unavailable", exception);
        }
    }

    private void require() {
        if (key == null) {
            throw new IllegalStateException("Online payments need PAYMENTS_ENCRYPTION_KEY on the server");
        }
    }
}
