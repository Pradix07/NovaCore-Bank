package com.bank.util;

import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * Cryptographic and identity helpers using BCrypt for passwords and transaction PINs,
 * with constant-time verification fallback for legacy SHA-256 password migration.
 */
public class SecurityUtil {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int BCRYPT_WORK_FACTOR = 10;

    /**
     * Hashes a raw password using salted BCrypt.
     */
    public static String hashPassword(String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Password cannot be null or empty.");
        }
        return BCrypt.hashpw(password, BCrypt.gensalt(BCRYPT_WORK_FACTOR));
    }

    /**
     * Verifies a raw password against a stored BCrypt hash, or legacy SHA-256 hex digest for migration.
     */
    public static boolean verifyPassword(String rawPassword, String storedHash) {
        if (rawPassword == null || rawPassword.isEmpty() || storedHash == null || storedHash.isEmpty()) {
            return false;
        }
        if (isBcryptHash(storedHash)) {
            try {
                return BCrypt.checkpw(rawPassword, storedHash);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        String legacyHex = legacySha256Hex(rawPassword);
        return MessageDigest.isEqual(
                legacyHex.toLowerCase().getBytes(StandardCharsets.UTF_8),
                storedHash.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    /**
     * Returns true if the stored hash uses a BCrypt prefix.
     */
    public static boolean isBcryptHash(String storedHash) {
        return storedHash != null
                && (storedHash.startsWith("$2a$") || storedHash.startsWith("$2b$") || storedHash.startsWith("$2y$"));
    }

    /**
     * Returns true when a legacy hash should be upgraded to BCrypt upon successful login.
     */
    public static boolean needsRehash(String storedHash) {
        return storedHash != null && !storedHash.isEmpty() && !isBcryptHash(storedHash);
    }

    /**
     * Hashes a transaction PIN using salted BCrypt.
     */
    public static String hashPin(String rawPin) {
        if (rawPin == null || rawPin.trim().isEmpty()) {
            throw new IllegalArgumentException("Transaction PIN cannot be empty.");
        }
        return BCrypt.hashpw(rawPin.trim(), BCrypt.gensalt(BCRYPT_WORK_FACTOR));
    }

    /**
     * Verifies a transaction PIN against a BCrypt hash (or legacy plaintext PIN prior to migration).
     */
    public static boolean verifyPin(String rawPin, String storedPin) {
        if (rawPin == null || rawPin.trim().isEmpty() || storedPin == null || storedPin.isEmpty()) {
            return false;
        }
        String candidate = rawPin.trim();
        if (isBcryptHash(storedPin)) {
            try {
                return BCrypt.checkpw(candidate, storedPin);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        return MessageDigest.isEqual(
                candidate.getBytes(StandardCharsets.UTF_8),
                storedPin.getBytes(StandardCharsets.UTF_8)
        );
    }

    /**
     * Masks a card number so only the last 4 digits are visible.
     */
    public static String maskCardNumber(String cardNumber) {
        if (cardNumber == null || cardNumber.trim().isEmpty()) {
            return null;
        }
        String digits = cardNumber.replaceAll("\\s+", "");
        if (digits.length() <= 4) {
            return "••••";
        }
        return "•••• •••• •••• " + digits.substring(digits.length() - 4);
    }

    private static String legacySha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encodedHash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : encodedHash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    public static String generateId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    public static String generateAccountNumber(String accountType) {
        String prefix = "SAVINGS".equalsIgnoreCase(accountType) ? "100" : "200";
        int randomDigits = 1000000 + RANDOM.nextInt(9000000);
        return prefix + randomDigits;
    }

    public static String generateCardNumber() {
        long part1 = 453200000000L + RANDOM.nextLong(100000000L);
        return String.format("%016d", part1);
    }

    public static String generateCardExpiry() {
        return "12/29";
    }

    public static String generateReferenceNumber() {
        return "TXN" + System.currentTimeMillis() + (100 + RANDOM.nextInt(900));
    }
}
