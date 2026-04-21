package org.jim.aichatservice.apiconfig.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.encrypt.AesBytesEncryptor;
import org.springframework.security.crypto.keygen.KeyGenerators;

import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

/**
 * Configures AES-256-GCM encryption for user API keys.
 *
 * The secret is a Base64-encoded 32-byte (256-bit) key read from the
 * {@code API_KEY_ENCRYPTION_SECRET} environment variable.
 *
 * A new 12-byte random IV is generated per encrypt call, so two encryptions
 * of the same plaintext produce different ciphertext — ensuring no correlation
 * between stored values.
 *
 * Uses Spring Security Crypto's {@link AesBytesEncryptor} (already on the
 * classpath via {@code spring-boot-starter-security}) — no extra dependency.
 */
@Configuration
public class ApiKeyEncryptionConfig {

    @Bean
    public AesBytesEncryptor aesBytesEncryptor(
            @Value("${apikey.encryption.secret}") String base64Secret) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Secret);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "API_KEY_ENCRYPTION_SECRET is not valid Base64. "
                            + "Please set a Base64-encoded 32-byte (256-bit) key.", e);
        }
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException(
                    "API_KEY_ENCRYPTION_SECRET must be a Base64-encoded 32-byte (256-bit) key, got "
                            + keyBytes.length + " bytes");
        }
        SecretKeySpec secretKey = new SecretKeySpec(keyBytes, "AES");
        return new AesBytesEncryptor(
                secretKey,
                KeyGenerators.secureRandom(12),             // 12-byte random IV per call
                AesBytesEncryptor.CipherAlgorithm.GCM       // AES-256-GCM with 128-bit tag
        );
    }
}
