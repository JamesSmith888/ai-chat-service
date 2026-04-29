package org.jim.aichatservice.mcp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.encrypt.AesBytesEncryptor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AES-256-GCM encryption for MCP server custom HTTP headers.
 *
 * <p>The full headers map is JSON-serialised, then encrypted as a single
 * BYTEA blob.  This keeps the schema simple (one column) while being
 * equally secure to per-value encryption — each encrypt call uses a fresh
 * 12-byte random IV so ciphertexts are non-deterministic.
 *
 * <p>Reuses the same {@link AesBytesEncryptor} Bean configured by
 * {@code ApiKeyEncryptionConfig} (key = {@code API_KEY_ENCRYPTION_SECRET}).
 *
 * <p>Thread-safe: {@link AesBytesEncryptor} is stateless except for the
 * key material which is read-only after construction.
 */
@Component
@RequiredArgsConstructor
public class McpHeadersCrypto {

    private static final TypeReference<LinkedHashMap<String, String>> MAP_TYPE =
            new TypeReference<>() {};

    private final AesBytesEncryptor encryptor;
    private final ObjectMapper objectMapper;

    /**
     * Encrypt a headers map to an opaque byte array for DB storage.
     * Returns {@code null} when {@code headers} is null or empty.
     */
    public byte[] encrypt(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(headers);
            return encryptor.encrypt(json.getBytes(StandardCharsets.UTF_8));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialise MCP headers for encryption", e);
        }
    }

    /**
     * Decrypt a previously encrypted byte array back to a headers map.
     * Returns an empty map when {@code encrypted} is null or empty.
     *
     * @throws McpHeadersDecryptionException when the ciphertext is corrupted
     *         or was encrypted with a different secret.
     */
    public Map<String, String> decrypt(byte[] encrypted) {
        if (encrypted == null || encrypted.length == 0) {
            return Collections.emptyMap();
        }
        byte[] plainBytes;
        try {
            plainBytes = encryptor.decrypt(encrypted);
        } catch (Exception e) {
            throw new McpHeadersDecryptionException(
                    "Failed to decrypt MCP headers — possible secret mismatch or data corruption", e);
        }
        try {
            String json = new String(plainBytes, StandardCharsets.UTF_8);
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException e) {
            throw new McpHeadersDecryptionException("Failed to deserialise decrypted MCP headers", e);
        }
    }

    /**
     * Unchecked exception indicating MCP headers decryption / deserialisation failed.
     * Callers should catch this and degrade to an empty headers map for the affected entry.
     */
    public static class McpHeadersDecryptionException extends RuntimeException {
        public McpHeadersDecryptionException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Mask header values for display: preserves the key in plaintext but
     * replaces the value with first-2 + {@code ***} + last-2 characters.
     * This lets users confirm which headers are set without exposing secrets.
     *
     * <p>Values shorter than 6 characters are fully masked as {@code "****"}.
     */
    public static Map<String, String> maskValues(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> masked = new LinkedHashMap<>(headers.size());
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String value = entry.getValue();
            String maskedValue;
            if (value == null || value.length() < 6) {
                maskedValue = "****";
            } else {
                maskedValue = value.substring(0, 2) + "***" + value.substring(value.length() - 2);
            }
            masked.put(entry.getKey(), maskedValue);
        }
        return masked;
    }
}
