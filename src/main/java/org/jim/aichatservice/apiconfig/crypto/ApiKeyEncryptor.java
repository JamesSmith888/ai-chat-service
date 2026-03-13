package org.jim.aichatservice.apiconfig.crypto;

import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.encrypt.AesBytesEncryptor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Convenience wrapper around {@link AesBytesEncryptor} for API key encryption.
 *
 * <ul>
 *   <li>{@link #encrypt(String)} — UTF-8 → AES-256-GCM → Base64 string</li>
 *   <li>{@link #decrypt(String)} — Base64 → AES-256-GCM decrypt → UTF-8</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ApiKeyEncryptor {

    private final AesBytesEncryptor encryptor;

    /** Encrypts a plaintext API key to a Base64-encoded ciphertext. */
    public String encrypt(String plaintext) {
        byte[] cipherBytes = encryptor.encrypt(plaintext.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(cipherBytes);
    }

    /** Decrypts a Base64-encoded ciphertext back to the plaintext API key. */
    public String decrypt(String base64Cipher) {
        byte[] cipherBytes = Base64.getDecoder().decode(base64Cipher);
        byte[] plainBytes = encryptor.decrypt(cipherBytes);
        return new String(plainBytes, StandardCharsets.UTF_8);
    }

    /** Returns a masked representation: first 4 chars + **** + last 4 chars. */
    public static String mask(String apiKey) {
        if (apiKey == null || apiKey.length() < 12) {
            return "****";
        }
        return apiKey.substring(0, 4) + "****" + apiKey.substring(apiKey.length() - 4);
    }
}
