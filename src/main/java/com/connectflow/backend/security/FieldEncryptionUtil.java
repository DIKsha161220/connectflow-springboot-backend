package com.connectflow.backend.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Field-level AES-256-GCM encryption, SHA-256 blind-index hashing, and PII masking
 * for DPDP Act 2023 and IT Act 2000 compliance.
 */
public final class FieldEncryptionUtil {

    public static final String ENC_PREFIX = "ENC:";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final Set<String> SECRET_FIELDS = Set.of(
            "password", "passwordhash", "password_hash", "secret", "token", "accesstoken"
    );
    private static final Set<String> EMAIL_FIELDS = Set.of("email");
    private static final Set<String> PHONE_FIELDS = Set.of("phone", "contactphone", "contact_phone");
    private static final Set<String> PII_TEXT_FIELDS = Set.of(
            "fullname", "full_name", "contactname", "contact_name", "contactperson", "contact_person",
            "dateofbirth", "date_of_birth", "dob", "referenceby", "reference_by"
    );

    private static volatile byte[] cachedKeyBytes = deriveKeyBytes(resolveInitialSecret());

    private FieldEncryptionUtil() {
    }

    public static void configureKey(String rawSecret) {
        if (rawSecret != null && !rawSecret.isBlank()) {
            cachedKeyBytes = deriveKeyBytes(rawSecret.trim());
        }
    }

    private static String resolveInitialSecret() {
        String envKey = System.getenv("APP_ENCRYPTION_KEY");
        if (envKey != null && !envKey.isBlank()) {
            return envKey.trim();
        }
        String jwtKey = System.getenv("APP_JWT_SECRET");
        if (jwtKey != null && !jwtKey.isBlank()) {
            return jwtKey.trim();
        }
        return "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYtY29ubmVjdGZsb3ctc2VjcmV0LWtleS0yMDI2";
    }

    private static byte[] deriveKeyBytes(String secret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(secret.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to derive AES-256 encryption key", e);
        }
    }

    /**
     * Encrypts plaintext using AES-256-GCM with a random 12-byte IV.
     * Already-encrypted values (prefixed with ENC:) are returned unchanged.
     */
    public static String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            return plaintext;
        }
        if (plaintext.startsWith(ENC_PREFIX)) {
            return plaintext;
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            SECURE_RANDOM.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            SecretKeySpec keySpec = new SecretKeySpec(cachedKeyBytes, "AES");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));

            byte[] cipherText = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherText.length);
            buffer.put(iv);
            buffer.put(cipherText);
            return ENC_PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception e) {
            throw new IllegalStateException("Field encryption failed", e);
        }
    }

    /**
     * Decrypts AES-256-GCM ciphertext prefixed with ENC:.
     * Legacy plaintext values (without ENC: prefix) are returned as-is for zero-downtime compatibility.
     */
    public static String decrypt(String dbValue) {
        if (dbValue == null || dbValue.isEmpty() || !dbValue.startsWith(ENC_PREFIX)) {
            return dbValue;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(dbValue.substring(ENC_PREFIX.length()));
            if (decoded.length <= GCM_IV_LENGTH_BYTES) {
                return dbValue;
            }
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            byte[] cipherText = new byte[decoded.length - GCM_IV_LENGTH_BYTES];
            System.arraycopy(decoded, 0, iv, 0, iv.length);
            System.arraycopy(decoded, iv.length, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            SecretKeySpec keySpec = new SecretKeySpec(cachedKeyBytes, "AES");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));

            byte[] plainBytes = cipher.doFinal(cipherText);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            // Fallback safely if key rotated or corrupted legacy data
            return dbValue;
        }
    }

    /**
     * Deterministic SHA-256 hex digest (blind index) for searchable encrypted columns.
     */
    public static String sha256Hash(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawValue.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 hashing failed", e);
        }
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return email;
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return phone;
        }
        String clean = phone.trim();
        if (clean.length() <= 4) {
            return "****";
        }
        return "******" + clean.substring(clean.length() - 4);
    }

    public static String maskText(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String clean = text.trim();
        if (clean.length() <= 2) {
            return "**";
        }
        return clean.charAt(0) + "***" + clean.charAt(clean.length() - 1);
    }

    /**
     * Returns a deep copy of JsonNode with PII/credential fields masked for audit log storage.
     */
    public static JsonNode maskPiiJson(JsonNode node, ObjectMapper mapper) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode copy = mapper.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String key = entry.getKey();
                String lowerKey = key.toLowerCase();
                JsonNode val = entry.getValue();
                if (val != null && val.isTextual()) {
                    if (SECRET_FIELDS.contains(lowerKey)) {
                        copy.put(key, "[REDACTED]");
                    } else if (EMAIL_FIELDS.contains(lowerKey)) {
                        copy.put(key, maskEmail(val.asText()));
                    } else if (PHONE_FIELDS.contains(lowerKey)) {
                        copy.put(key, maskPhone(val.asText()));
                    } else if (PII_TEXT_FIELDS.contains(lowerKey)) {
                        copy.put(key, maskText(val.asText()));
                    } else {
                        copy.set(key, val);
                    }
                } else {
                    copy.set(key, maskPiiJson(val, mapper));
                }
            }
            return copy;
        }
        if (node.isArray()) {
            ArrayNode arr = mapper.createArrayNode();
            for (JsonNode item : node) {
                arr.add(maskPiiJson(item, mapper));
            }
            return arr;
        }
        return node;
    }
}
