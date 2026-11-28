package com.bank;

import com.bank.dao.DBConnectionManager;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;

/**
 * Database Schema and Relational Constraint Verification Suite:
 * 1. Schema DDL execution from data/schema.sql on fresh SQLite instance.
 * 2. Primary key uniqueness enforcement.
 * 3. Unique username constraint enforcement.
 * 4. Foreign key integrity enforcement (PRAGMA foreign_keys = ON).
 * 5. ON DELETE CASCADE behavior for accounts, loans, and investments.
 * 6. ON DELETE SET NULL behavior for transactions history preservation.
 */
public class DatabaseConstraintVerificationTest {

    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        File tempDb = Files.createTempFile("novacore_db_constraints_", ".db").toFile();
        tempDb.deleteOnExit();

        String jdbcUrl = "jdbc:sqlite:" + tempDb.getAbsolutePath();

        try (Connection conn = DriverManager.getConnection(jdbcUrl)) {
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON;");
            }

            System.out.println("--- Starting Database Relational Constraint Verification ---");

            // 1. Execute schema.sql
            String schemaSql = Files.readString(Path.of("data/schema.sql"));
            String[] statements = schemaSql.split(";");
            try (Statement st = conn.createStatement()) {
                for (String rawStmt : statements) {
                    String stmt = rawStmt.trim();
                    if (!stmt.isEmpty()) {
                        st.execute(stmt);
                    }
                }
            }
            System.out.println("[PASS] 1. data/schema.sql executed and all tables/indexes created.");
            passed++;

            // 2. Primary Key Uniqueness Constraint
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO users (id, username, password_hash, role, full_name, email) VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, "USR-TEST-01");
                ps.setString(2, "user.one");
                ps.setString(3, "$2a$10$hash1");
                ps.setString(4, "CUSTOMER");
                ps.setString(5, "User One");
                ps.setString(6, "user1@bank.in");
                ps.executeUpdate();
            }

            boolean duplicatePkRejected = false;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO users (id, username, password_hash, role, full_name, email) VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, "USR-TEST-01"); // Duplicate PK
                ps.setString(2, "user.two");
                ps.setString(3, "$2a$10$hash2");
                ps.setString(4, "CUSTOMER");
                ps.setString(5, "User Two");
                ps.setString(6, "user2@bank.in");
                ps.executeUpdate();
            } catch (SQLException e) {
                duplicatePkRejected = true;
            }
            assertTrue(duplicatePkRejected, "Duplicate primary key rejected by SQLite constraint");
            System.out.println("[PASS] 2. Primary key uniqueness constraint verified.");
            passed++;

            // 3. Unique Username Constraint
            boolean duplicateUsernameRejected = false;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO users (id, username, password_hash, role, full_name, email) VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, "USR-TEST-02");
                ps.setString(2, "user.one"); // Duplicate username
                ps.setString(3, "$2a$10$hash3");
                ps.setString(4, "CUSTOMER");
                ps.setString(5, "User Duplicate");
                ps.setString(6, "userdup@bank.in");
                ps.executeUpdate();
            } catch (SQLException e) {
                duplicateUsernameRejected = true;
            }
            assertTrue(duplicateUsernameRejected, "Duplicate username rejected by SQLite unique constraint");
            System.out.println("[PASS] 3. Unique username constraint verified.");
            passed++;

            // 4. Foreign Key Integrity Constraint (Reject orphan accounts)
            boolean orphanAccountRejected = false;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO accounts (account_number, customer_id, account_type, balance) VALUES (?, ?, ?, ?)")) {
                ps.setString(1, "ACC-ORPHAN-01");
                ps.setString(2, "USR-NON-EXISTENT"); // Non-existent parent
                ps.setString(3, "SAVINGS");
                ps.setDouble(4, 1000.0);
                ps.executeUpdate();
            } catch (SQLException e) {
                orphanAccountRejected = true;
            }
            assertTrue(orphanAccountRejected, "Foreign key rejects insertion with non-existent parent customer_id");
            System.out.println("[PASS] 4. Foreign key integrity constraint verified.");
            passed++;

            // Insert child records for USR-TEST-01: account, loan, investment, transaction
            try (PreparedStatement psAcc = conn.prepareStatement(
                    "INSERT INTO accounts (account_number, customer_id, account_type, balance) VALUES (?, ?, ?, ?)");
                 PreparedStatement psLoan = conn.prepareStatement(
                         "INSERT INTO loans (id, customer_id, applicant_name, loan_type, amount, tenure_months, interest_rate, monthly_emi, total_payable, applied_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
                 PreparedStatement psInv = conn.prepareStatement(
                         "INSERT INTO investments (id, customer_id, type, name, principal_amount, interest_rate, duration_months, expected_return, current_maturity_value) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)");
                 PreparedStatement psTx = conn.prepareStatement(
                         "INSERT INTO transactions (id, customer_id, source_account, amount, type, timestamp) VALUES (?, ?, ?, ?, ?, ?)")) {

                psAcc.setString(1, "ACC-TEST-01");
                psAcc.setString(2, "USR-TEST-01");
                psAcc.setString(3, "SAVINGS");
                psAcc.setDouble(4, 5000.0);
                psAcc.executeUpdate();

                psLoan.setString(1, "LOAN-TEST-01");
                psLoan.setString(2, "USR-TEST-01");
                psLoan.setString(3, "User One");
                psLoan.setString(4, "PERSONAL");
                psLoan.setDouble(5, 50000.0);
                psLoan.setInt(6, 12);
                psLoan.setDouble(7, 10.5);
                psLoan.setDouble(8, 4400.0);
                psLoan.setDouble(9, 52800.0);
                psLoan.setString(10, "2026-11-27T12:00:00");
                psLoan.executeUpdate();

                psInv.setString(1, "INV-TEST-01");
                psInv.setString(2, "USR-TEST-01");
                psInv.setString(3, "FIXED_DEPOSIT");
                psInv.setString(4, "FD 1 Year");
                psInv.setDouble(5, 25000.0);
                psInv.setDouble(6, 7.5);
                psInv.setInt(7, 12);
                psInv.setDouble(8, 1875.0);
                psInv.setDouble(9, 26875.0);
                psInv.executeUpdate();

                psTx.setString(1, "TXN-TEST-01");
                psTx.setString(2, "USR-TEST-01");
                psTx.setString(3, "ACC-TEST-01");
                psTx.setDouble(4, 500.0);
                psTx.setString(5, "DEPOSIT");
                psTx.setString(6, "2026-11-27T12:05:00");
                psTx.executeUpdate();
            }

            // 5. Test ON DELETE CASCADE on accounts, loans, and investments
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("DELETE FROM users WHERE id = 'USR-TEST-01'");
            }

            try (Statement st = conn.createStatement()) {
                ResultSet rsAcc = st.executeQuery("SELECT COUNT(*) FROM accounts WHERE account_number = 'ACC-TEST-01'");
                assertTrue(rsAcc.next() && rsAcc.getInt(1) == 0, "Account deleted via CASCADE");

                ResultSet rsLoan = st.executeQuery("SELECT COUNT(*) FROM loans WHERE id = 'LOAN-TEST-01'");
                assertTrue(rsLoan.next() && rsLoan.getInt(1) == 0, "Loan deleted via CASCADE");

                ResultSet rsInv = st.executeQuery("SELECT COUNT(*) FROM investments WHERE id = 'INV-TEST-01'");
                assertTrue(rsInv.next() && rsInv.getInt(1) == 0, "Investment deleted via CASCADE");
            }
            System.out.println("[PASS] 5. ON DELETE CASCADE verified for accounts, loans, and investments.");
            passed++;

            // 6. Test ON DELETE SET NULL on transactions
            try (Statement st = conn.createStatement()) {
                ResultSet rsTx = st.executeQuery("SELECT customer_id FROM transactions WHERE id = 'TXN-TEST-01'");
                assertTrue(rsTx.next(), "Transaction record preserved");
                assertTrue(rsTx.getString(1) == null, "Transaction customer_id set to NULL to preserve financial audit history");
            }
            System.out.println("[PASS] 6. ON DELETE SET NULL verified for financial transactions audit preservation.");
            passed++;

            System.out.println("\n=======================================================");
            System.out.println("ALL " + passed + " DATABASE CONSTRAINT VERIFICATION TESTS PASSED!");
            System.out.println("=======================================================\n");

        } finally {
            try {
                tempDb.delete();
                Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-wal").toPath());
                Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-shm").toPath());
            } catch (Exception ignored) {}
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Assertion failed: " + msg);
    }
}
