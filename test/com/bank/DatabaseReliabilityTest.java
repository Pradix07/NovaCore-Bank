package com.bank;

import com.bank.dao.DBConnectionManager;
import com.bank.dao.impl.AccountDAOImpl;
import com.bank.dao.impl.TransactionDAOImpl;
import com.bank.exceptions.DatabaseException;
import com.bank.exceptions.InsufficientFundsException;
import com.bank.model.Account;
import com.bank.model.Bank;
import com.bank.model.Investment;
import com.bank.model.LoanApplication;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.repository.DataStore;
import com.bank.service.BankingService;
import com.bank.service.TransactionService;

import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

/**
 * Stage 3 Verification Suite: Database Reliability, Error Propagation,
 * Atomic JDBC Commit/Rollback, and Swing Transaction Persistence.
 */
public class DatabaseReliabilityTest {

    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        File tempDb = Files.createTempFile("novacore_stage3_test_", ".db").toFile();
        tempDb.deleteOnExit();

        try {
            // Configure isolated SQLite DB BEFORE DataStore singleton initializes
            DBConnectionManager.getInstance().configure("jdbc:sqlite:" + tempDb.getAbsolutePath(), "", "");
            DataStore ds = DataStore.getInstance();

            TransactionService txService = new TransactionService();
            BankingService bankingService = new BankingService();
            AccountDAOImpl accountDAO = new AccountDAOImpl();
            TransactionDAOImpl txDAO = new TransactionDAOImpl();

            // 1. Database Connectivity & Seed Verification
            Account aarav = ds.getAccountByNumber("10010001001");
            Account priya = ds.getAccountByNumber("10010003003");
            assertTrue(aarav != null && priya != null, "Seed accounts loaded from SQLite");
            assertEquals(74500.00, queryDbBalance(aarav.getAccountNumber()), "Initial Aarav DB balance");
            assertEquals(58250.00, queryDbBalance(priya.getAccountNumber()), "Initial Priya DB balance");
            System.out.println("[PASS] 1. Database connectivity and schema initialization verified.");
            passed++;

            // 2. Successful Atomic Transfer
            int txCountBefore = countDbTransactions();
            Map<String, Object> transferRes = txService.transferFundsDetailed(
                    "USR-CUST-101", "10010001001", "10010003003",
                    5000.00, "IMPS", "NOVA0002002", "Stage3 Transfer Test", "1234"
            );
            assertEquals("SUCCESS", transferRes.get("status"), "Transfer response status");
            assertEquals(69500.00, aarav.getBalance(), "Aarav memory balance after transfer");
            assertEquals(63250.00, priya.getBalance(), "Priya memory balance after transfer");
            assertEquals(69500.00, queryDbBalance("10010001001"), "Aarav SQLite balance after transfer");
            assertEquals(63250.00, queryDbBalance("10010003003"), "Priya SQLite balance after transfer");
            assertEquals(txCountBefore + 2, countDbTransactions(), "Both debit & credit transactions persisted");
            System.out.println("[PASS] 2. Successful atomic transfer verified (memory + SQLite consistent).");
            passed++;

            // 3. Insufficient Balance Protection (transfer below per-tx limit of 20,000 that violates min balance)
            Account rohan = ds.getAccountByNumber("30010004004"); // balance 18450.00, minBalance 100.00
            int txCountBeforeInsuff = countDbTransactions();
            boolean threwInsuff = false;
            try {
                txService.transferFundsDetailed(
                        "USR-CUST-103", "30010004004", "10010003003",
                        18400.00, "IMPS", "NOVA0002002", "Should fail min balance", "1122"
                );
            } catch (InsufficientFundsException expected) {
                threwInsuff = true;
            }
            assertTrue(threwInsuff, "InsufficientFundsException thrown when violating min balance");
            assertEquals(18450.00, rohan.getBalance(), "Rohan memory balance unchanged after insufficient funds");
            assertEquals(18450.00, queryDbBalance("30010004004"), "Rohan DB balance unchanged after insufficient funds");
            assertEquals(63250.00, queryDbBalance("10010003003"), "Priya DB balance unchanged after insufficient funds");
            assertEquals(txCountBeforeInsuff, countDbTransactions(), "No transaction rows inserted on insufficient funds");
            System.out.println("[PASS] 3. Insufficient balance rejection verified.");
            passed++;

            // 4. Mid-Transaction Failure Rollback (Debit + Credit Updated, then TRANSFER_IN Insert Fails via SQLite Trigger)
            int txCountBeforeRollback = countDbTransactions();
            int auditCountBeforeRollback = countDbAuditLogs();
            try (Connection c = DBConnectionManager.getInstance().getConnection();
                 Statement st = c.createStatement()) {
                st.execute("CREATE TRIGGER fail_transfer_in BEFORE INSERT ON transactions "
                        + "WHEN NEW.type = 'TRANSFER_IN' "
                        + "BEGIN SELECT RAISE(ABORT, 'Simulated DB failure mid-transfer'); END;");
            }

            boolean threwDbErr = false;
            try {
                txService.transferFundsDetailed(
                        "USR-CUST-101", "10010001001", "10010003003",
                        4000.00, "UPI", "NOVA0002002", "Rollback Test", "1234"
                );
            } catch (DatabaseException expected) {
                threwDbErr = true;
            } finally {
                try (Connection c = DBConnectionManager.getInstance().getConnection();
                     Statement st = c.createStatement()) {
                    st.execute("DROP TRIGGER IF EXISTS fail_transfer_in;");
                }
            }

            assertTrue(threwDbErr, "DatabaseException propagated on mid-transaction SQL failure");
            assertEquals(69500.00, aarav.getBalance(), "Aarav memory balance rolled back");
            assertEquals(63250.00, priya.getBalance(), "Priya memory balance rolled back");
            assertEquals(69500.00, queryDbBalance("10010001001"), "Aarav SQLite balance rolled back (no partial debit)");
            assertEquals(63250.00, queryDbBalance("10010003003"), "Priya SQLite balance rolled back (no partial credit)");
            assertEquals(txCountBeforeRollback, countDbTransactions(), "Orphan debit transaction rolled back in SQLite");
            assertEquals(txCountBeforeRollback, ds.getAllTransactions().size(), "In-memory transactions list unchanged on rollback");
            assertEquals(auditCountBeforeRollback, countDbAuditLogs(), "Audit log rolled back in SQLite");
            System.out.println("[PASS] 4. Mid-transaction JDBC rollback & in-memory consistency verified.");
            passed++;

            // 5. Database Error Propagation on Standalone Write (No Silent Swallowing)
            int memTxBeforeDup = ds.getAllTransactions().size();
            boolean threwDup = false;
            try {
                Transaction dup = new Transaction("TXN-IN-001", TransactionType.DEPOSIT, 100.0,
                        "SRC", "10010001001", "Duplicate ID test", 69500.0, "USR-CUST-101", "REF-DUP");
                ds.addTransaction(dup);
            } catch (DatabaseException expected) {
                threwDup = true;
            }
            assertTrue(threwDup, "DatabaseException propagated on duplicate primary key");
            assertEquals(memTxBeforeDup, ds.getAllTransactions().size(), "In-memory list not polluted on failed DB write");
            System.out.println("[PASS] 5. Standalone DB error propagation verified (no silent swallowing).");
            passed++;

            // 6. Swing Bank.deposit & Bank.withdraw Transaction Record Persistence
            Bank swingBank = new Bank();
            int swingTxBefore = countDbTransactions();
            swingBank.deposit("10010001001", 2500.00, "Swing Teller Deposit");
            assertEquals(72000.00, queryDbBalance("10010001001"), "SQLite balance after Swing deposit");
            swingBank.withdraw("10010001001", 1000.00, "Swing Counter Withdrawal");
            assertEquals(71000.00, queryDbBalance("10010001001"), "SQLite balance after Swing withdrawal");
            assertEquals(swingTxBefore + 2, countDbTransactions(), "Swing deposit & withdrawal recorded in transactions table");
            List<Transaction> aaravTxs = txDAO.findByAccountNumber("10010001001", 20);
            assertTrue(aaravTxs.stream().anyMatch(t -> t.getDescription().contains("Swing Counter Withdrawal")),
                    "Swing withdrawal description persisted in SQLite");
            assertTrue(aaravTxs.stream().anyMatch(t -> t.getDescription().contains("Swing Teller Deposit")),
                    "Swing deposit description persisted in SQLite");
            System.out.println("[PASS] 6. Swing Bank.deposit() and Bank.withdraw() atomic transaction records verified.");
            passed++;

            // 7. Loan Disbursement + EMI Payment + Investment Creation + Withdrawal Atomicity
            LoanApplication loan = bankingService.applyForLoan("USR-CUST-102", "PERSONAL", 10000.0, 12, "Stage3 Test Loan");
            bankingService.reviewLoan("USR-ADMIN-01", loan.getId(), "APPROVE", "Approved for test", "10010003003");
            assertEquals(73250.00, queryDbBalance("10010003003"), "Priya DB balance credited on loan disbursement");

            Map<String, Object> emiRes = bankingService.payLoanEmi("USR-CUST-102", loan.getId(), "10010003003");
            double emiAmt = (Double) emiRes.get("emiAmount");
            assertEquals(73250.00 - emiAmt, queryDbBalance("10010003003"), "Priya DB balance debited on EMI payment");

            Investment inv = bankingService.createInvestment("USR-CUST-102", "10010003003", "FIXED_DEPOSIT", "Stage3 FD", 5000.00, 12);
            double balAfterInv = 73250.00 - emiAmt - 5000.00;
            assertEquals(balAfterInv, queryDbBalance("10010003003"), "Priya DB balance debited on investment creation");

            Map<String, Object> payoutRes = bankingService.withdrawInvestment("USR-CUST-102", inv.getId(), "10010003003");
            double payout = (Double) payoutRes.get("payoutAmount");
            assertEquals(balAfterInv + payout, queryDbBalance("10010003003"), "Priya DB balance credited on investment liquidation");
            assertEquals(accountDAO.findById("10010003003").get().getBalance(),
                    ds.getAccountByNumber("10010003003").getBalance(), "Memory & DB match after all operations");
            System.out.println("[PASS] 7. Loan disbursement, EMI, and investment atomic operations verified.");
            passed++;

            System.out.println("\nALL " + passed + " STAGE 3 DATABASE RELIABILITY TESTS PASSED.");
        } finally {
            Files.deleteIfExists(tempDb.toPath());
            Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-wal").toPath());
            Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-shm").toPath());
        }
    }

    private static double queryDbBalance(String accNum) throws Exception {
        try (Connection conn = DBConnectionManager.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT balance FROM accounts WHERE account_number = ?")) {
            ps.setString(1, accNum);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new AssertionError("Account not found in DB: " + accNum);
                return rs.getDouble("balance");
            }
        }
    }

    private static int countDbTransactions() throws Exception {
        try (Connection conn = DBConnectionManager.getInstance().getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM transactions")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static int countDbAuditLogs() throws Exception {
        try (Connection conn = DBConnectionManager.getInstance().getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM audit_logs")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Assertion failed: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Assertion failed [" + msg + "]: expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertEquals(double expected, double actual, String msg) {
        if (Math.abs(expected - actual) > 0.001) {
            throw new AssertionError("Assertion failed [" + msg + "]: expected=" + expected + ", actual=" + actual);
        }
    }
}
