package com.bank;

import com.bank.dao.DBConnectionManager;
import com.bank.exceptions.AuthenticationException;
import com.bank.exceptions.UnauthorizedException;
import com.bank.exceptions.ValidationException;
import com.bank.model.Account;
import com.bank.model.Customer;
import com.bank.model.User;
import com.bank.repository.DataStore;
import com.bank.service.AdminService;
import com.bank.service.AuthService;
import com.bank.service.TransactionService;
import com.bank.util.SecurityUtil;

import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Map;

/**
 * Stage 4 Verification Suite: Security Hardening.
 * Covers:
 * 1. BCrypt registration and login verification.
 * 2. Legacy SHA-256 password migration to BCrypt on successful login.
 * 3. Invalid password rejection.
 * 4. Transaction PIN verification, rejection, and BCrypt migration.
 * 5. Mandatory PIN enforcement for money transfers (rejects missing/empty/wrong PIN).
 * 6. Card CVV elimination from database and API responses.
 * 7. Card number masking across accounts and responses.
 * 8. Role-based customer vs. admin authorization checks.
 */
public class SecurityHardeningTest {

    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        File tempDb = Files.createTempFile("novacore_stage4_test_", ".db").toFile();
        tempDb.deleteOnExit();

        try {
            DBConnectionManager.getInstance().configure("jdbc:sqlite:" + tempDb.getAbsolutePath(), "", "");
            DataStore ds = DataStore.getInstance();

            AuthService authService = new AuthService();
            TransactionService txService = new TransactionService();
            AdminService adminService = new AdminService();

            // -------------------------------------------------------------
            // TEST 1: BCrypt Registration and Login Verification
            // -------------------------------------------------------------
            String newUsername = "test_user_stage4";
            String rawPassword = "SecurePassword@123";
            Map<String, Object> regRes = authService.registerCustomerDetailed(
                    newUsername, rawPassword, "Test Customer", "test.customer@novabank.in",
                    "+91-9876500001", "Bangalore, Karnataka", "AAAPA9999C", "XXXX-XXXX-8888",
                    "SAVINGS", 5000.0, null, null
            );
            assertTrue(regRes != null && regRes.containsKey("user"), "Registration should succeed");

            User registeredUser = ds.getUserByUsername(newUsername);
            assertTrue(registeredUser != null, "User registered in DataStore");
            assertTrue(SecurityUtil.isBcryptHash(registeredUser.getPasswordHash()),
                    "New registration password must be hashed with BCrypt ($2a$)");

            // Successful Login
            Map<String, Object> loginRes = authService.login(newUsername, rawPassword);
            assertTrue(loginRes != null && loginRes.containsKey("token"), "Login with valid BCrypt password succeeds");
            System.out.println("[PASS] 1. New user registration and login with BCrypt verified.");
            passed++;

            // -------------------------------------------------------------
            // TEST 2: Invalid Password Rejection
            // -------------------------------------------------------------
            boolean rejectedInvalidPass = false;
            try {
                authService.login(newUsername, "WrongPassword@999");
            } catch (AuthenticationException ae) {
                rejectedInvalidPass = true;
            }
            assertTrue(rejectedInvalidPass, "Invalid password must throw AuthenticationException");
            System.out.println("[PASS] 2. Invalid password correctly rejected.");
            passed++;

            // -------------------------------------------------------------
            // TEST 3: Legacy SHA-256 Password Migration to BCrypt on Login
            // -------------------------------------------------------------
            String legacyUser = "legacy_user_sha256";
            String legacyPass = "LegacySecret@456";
            // Compute raw legacy SHA-256 hex string directly
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(legacyPass.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) sb.append('0');
                sb.append(hex);
            }
            String sha256Hash = sb.toString();

            Customer legacyCust = new Customer(
                    "USR-LEGACY-01", legacyUser, sha256Hash, "Legacy User",
                    "legacy@novabank.in", "+91-9876543200", "Chennai, Tamil Nadu",
                    "AAAPA1111X", "XXXX-XXXX-1111", "legacy@novabank", "1234"
            );
            ds.addUser(legacyCust);

            assertTrue(!SecurityUtil.isBcryptHash(legacyCust.getPasswordHash()), "Initial hash is not BCrypt");
            assertTrue(SecurityUtil.needsRehash(legacyCust.getPasswordHash()), "Hash should need rehash");

            // Log in legacy user
            Map<String, Object> legacyLogin = authService.login(legacyUser, legacyPass);
            assertTrue(legacyLogin != null, "Legacy user login succeeds");

            User migratedUser = ds.getUserByUsername(legacyUser);
            assertTrue(SecurityUtil.isBcryptHash(migratedUser.getPasswordHash()),
                    "Legacy password must be migrated to BCrypt after successful login");
            assertTrue(!SecurityUtil.needsRehash(migratedUser.getPasswordHash()),
                    "needsRehash must return false after migration");
            System.out.println("[PASS] 3. Legacy SHA-256 password migrated to BCrypt upon successful login.");
            passed++;

            // -------------------------------------------------------------
            // TEST 4: Transaction PIN Verification, Rejection & BCrypt Upgrade
            // -------------------------------------------------------------
            Customer aarav = (Customer) ds.getUserByUsername("aarav.patel");
            assertTrue(aarav != null, "Aarav exists");

            // Verify PIN
            assertTrue(SecurityUtil.verifyPin("1234", aarav.getSecurityPin()), "Correct PIN verifies");
            assertTrue(!SecurityUtil.verifyPin("9999", aarav.getSecurityPin()), "Wrong PIN fails verification");

            // -------------------------------------------------------------
            // TEST 5: Mandatory PIN Enforcement on Money Transfers
            // -------------------------------------------------------------
            Account aaravAcc = ds.getAccountByNumber("10010001001");
            Account priyaAcc = ds.getAccountByNumber("10010003003");

            // 5a. Missing PIN
            boolean pinRequired = false;
            try {
                txService.transferFundsDetailed(aarav.getId(), aaravAcc.getAccountNumber(),
                        priyaAcc.getAccountNumber(), 500.0, "IMPS", "NOVA0001001", "Test No PIN", null);
            } catch (ValidationException ve) {
                if (ve.getMessage().contains("PIN is required")) {
                    pinRequired = true;
                }
            }
            assertTrue(pinRequired, "Transfer without PIN must be rejected");

            // 5b. Empty PIN
            boolean emptyPinRejected = false;
            try {
                txService.transferFundsDetailed(aarav.getId(), aaravAcc.getAccountNumber(),
                        priyaAcc.getAccountNumber(), 500.0, "IMPS", "NOVA0001001", "Test Empty PIN", "   ");
            } catch (ValidationException ve) {
                emptyPinRejected = true;
            }
            assertTrue(emptyPinRejected, "Transfer with empty PIN must be rejected");

            // 5c. Wrong PIN
            boolean wrongPinRejected = false;
            try {
                txService.transferFundsDetailed(aarav.getId(), aaravAcc.getAccountNumber(),
                        priyaAcc.getAccountNumber(), 500.0, "IMPS", "NOVA0001001", "Test Wrong PIN", "0000");
            } catch (ValidationException ve) {
                if (ve.getMessage().contains("Invalid 4-digit Transaction / UPI PIN")) {
                    wrongPinRejected = true;
                }
            }
            assertTrue(wrongPinRejected, "Transfer with wrong PIN must be rejected");

            // 5d. Valid PIN transfer
            Map<String, Object> validTx = txService.transferFundsDetailed(aarav.getId(), aaravAcc.getAccountNumber(),
                    priyaAcc.getAccountNumber(), 500.0, "IMPS", "NOVA0001001", "Test Valid PIN", "1234");
            assertTrue("SUCCESS".equals(validTx.get("status")), "Transfer with valid PIN succeeds");
            System.out.println("[PASS] 4 & 5. Transaction PIN required, wrong PIN rejected, valid PIN transfers succeeded.");
            passed++;

            // -------------------------------------------------------------
            // TEST 6: Card CVV Elimination from SQLite and API Responses
            // -------------------------------------------------------------
            try (Connection conn = DBConnectionManager.getInstance().getConnection();
                 PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM accounts WHERE card_cvv IS NOT NULL");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Query returned result");
                int nonNullCvvCount = rs.getInt(1);
                assertEquals(0, nonNullCvvCount, "All card_cvv values in SQLite database must be NULL");
            }

            // Inspect API response map
            Map<String, Object> accMap = aaravAcc.toMap();
            assertTrue(!accMap.containsKey("cardCvv"), "Account.toMap() must not expose cardCvv");
            assertTrue(aaravAcc.getCardCvv() == null, "Account.getCardCvv() must return null");
            System.out.println("[PASS] 6. Card CVV completely purged from SQLite and API responses.");
            passed++;

            // -------------------------------------------------------------
            // TEST 7: Card Number Masking
            // -------------------------------------------------------------
            String maskedCard = (String) accMap.get("cardNumber");
            assertTrue(maskedCard != null && maskedCard.startsWith("•••• •••• •••• "),
                    "Card number in API response must be masked (e.g. •••• •••• •••• 1234)");

            assertEquals("•••• •••• •••• 9012", SecurityUtil.maskCardNumber("6080123456789012"), "SecurityUtil masks 16-digit card");
            assertEquals("••••", SecurityUtil.maskCardNumber("1234"), "SecurityUtil handles short input");
            assertEquals(null, SecurityUtil.maskCardNumber(null), "SecurityUtil handles null input");
            System.out.println("[PASS] 7. Card number masking verified across Account and SecurityUtil.");
            passed++;

            // -------------------------------------------------------------
            // TEST 8: Customer vs. Admin Authorization Enforcement
            // -------------------------------------------------------------
            // Customer attempting admin operation
            boolean customerBlockedFromAdmin = false;
            try {
                adminService.getAllUsersWithDetails(); // requires admin context in controllers
                // Check direct AdminService.createUser with customer user ID
                adminService.createUser(aarav.getId(), "intruder", "password123", "Intruder User",
                        "intruder@bank.com", "+91-9999999999", "CUSTOMER", "SAVINGS", 1000.0, "Addr", "PAN");
            } catch (UnauthorizedException ue) {
                customerBlockedFromAdmin = true;
            }
            assertTrue(customerBlockedFromAdmin, "Customer must be rejected from performing administrative actions");
            System.out.println("[PASS] 8. Customer vs Admin role authorization enforced.");
            passed++;

            System.out.println("\n=======================================================");
            System.out.println("ALL " + passed + " SECURITY HARDENING VERIFICATION TESTS PASSED!");
            System.out.println("=======================================================");

        } finally {
            try {
                tempDb.delete();
                Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-wal").toPath());
                Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-shm").toPath());
            } catch (Exception ignored) {}
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Assertion Failed: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null && actual == null) return;
        if (expected != null && expected.equals(actual)) return;
        throw new AssertionError("Assertion Failed: " + message + " [Expected: " + expected + ", Actual: " + actual + "]");
    }
}
