package com.bank;

import com.bank.dao.DBConnectionManager;
import com.bank.exceptions.BankingException;
import com.bank.exceptions.InsufficientFundsException;
import com.bank.exceptions.InvalidAmountException;
import com.bank.model.Account;
import com.bank.model.Bank;
import com.bank.model.SavingsAccount;
import com.bank.model.Transaction;
import com.bank.model.User;
import com.bank.repository.DataStore;
import com.bank.service.TransactionService;
import com.bank.util.SecurityUtil;

import javax.swing.DefaultListModel;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

/**
 * Headless Automated Verification Suite for Java Swing Desktop Application logic and models:
 * 1. Application initialization & database connection.
 * 2. User login and authentication verification with BCrypt.
 * 3. Account opening and retrieval.
 * 4. Cash deposit with atomic balance & transaction recording.
 * 5. Cash withdrawal with balance validation and atomic transaction recording.
 * 6. Fund transfer between accounts with atomic balance updates and audit trail.
 * 7. Transaction history / passbook display querying (DefaultListModel).
 * 8. Error handling for negative amounts and insufficient funds.
 */
public class SwingAppVerificationTest {

    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        File tempDb = Files.createTempFile("novacore_swing_test_", ".db").toFile();
        tempDb.deleteOnExit();

        try {
            DBConnectionManager.getInstance().configure("jdbc:sqlite:" + tempDb.getAbsolutePath(), "", "");
            DataStore ds = DataStore.getInstance();
            Bank bank = new Bank();
            TransactionService txService = new TransactionService();

            System.out.println("--- Starting Java Swing Application Verification ---");

            // 1. Database Connection & System Initialization
            assertTrue(ds != null, "DataStore initialized");
            assertTrue(bank.getAccounts().size() > 0, "Initial seed accounts loaded for Swing");
            System.out.println("[PASS] 1. Swing application and Bank domain initialized successfully.");
            passed++;

            // 2. Authentication & Login Verification
            User aarav = ds.getUserByUsername("aarav.patel");
            assertTrue(aarav != null, "Aarav user found");
            assertTrue(SecurityUtil.verifyPassword("customer123", aarav.getPasswordHash()), "Valid login password verified");
            assertTrue(!SecurityUtil.verifyPassword("wrongpass", aarav.getPasswordHash()), "Invalid password rejected");
            System.out.println("[PASS] 2. Swing user authentication & password checking verified.");
            passed++;

            // 3. Open New Account via Swing Bank API
            SavingsAccount openedAcc = bank.addSavingsAccount(aarav.getId(), "Aarav Patel", 5000.0, 0.04, 1000.0);
            String newAccNum = openedAcc.getAccountNumber();
            Account retrievedAcc = bank.findAccount(newAccNum);
            assertTrue(retrievedAcc != null, "New account created via Bank API");
            assertEquals(5000.0, retrievedAcc.getBalance(), "Initial balance matches deposit");
            System.out.println("[PASS] 3. Swing account creation verified.");
            passed++;

            // 4. Deposit Operation
            int txCountBeforeDeposit = ds.getTransactionsByCustomerId(aarav.getId()).size();
            bank.deposit(newAccNum, 2500.0, "Cash counter deposit");
            assertEquals(7500.0, bank.findAccount(newAccNum).getBalance(), "Balance updated after deposit");
            List<Transaction> depTxs = ds.getTransactionsByCustomerId(aarav.getId());
            assertTrue(depTxs.size() > txCountBeforeDeposit, "Deposit transaction record generated");
            System.out.println("[PASS] 4. Swing deposit operation and transaction recording verified.");
            passed++;

            // 5. Withdrawal Operation
            int txCountBeforeWithdraw = ds.getTransactionsByCustomerId(aarav.getId()).size();
            bank.withdraw(newAccNum, 1500.0, "Teller cash withdrawal");
            assertEquals(6000.0, bank.findAccount(newAccNum).getBalance(), "Balance updated after withdrawal");
            List<Transaction> withTxs = ds.getTransactionsByCustomerId(aarav.getId());
            assertTrue(withTxs.size() > txCountBeforeWithdraw, "Withdrawal transaction record generated");
            System.out.println("[PASS] 5. Swing withdrawal operation and transaction recording verified.");
            passed++;

            // 6. Fund Transfer Operation (via TransactionService with PIN verification)
            Account destAcc = bank.findAccount("10010003003"); // Priya
            double prevDestBal = destAcc.getBalance();
            txService.transferFundsDetailed(aarav.getId(), newAccNum, destAcc.getAccountNumber(), 2000.0, "IMPS", "NOVA0001001", "Inter-account transfer", "1234");
            assertEquals(4000.0, bank.findAccount(newAccNum).getBalance(), "Source balance debited");
            assertEquals(prevDestBal + 2000.0, bank.findAccount(destAcc.getAccountNumber()).getBalance(), "Destination balance credited");
            System.out.println("[PASS] 6. Swing fund transfer and balance synchronization verified.");
            passed++;

            // 7. Transaction History & Swing DefaultListModel Display
            DefaultListModel<String> listModel = bank.display();
            assertTrue(listModel.getSize() > 0, "Swing DefaultListModel populated with account items");
            List<Transaction> allTxs = ds.getTransactionsByCustomerId(aarav.getId());
            assertTrue(allTxs.size() >= 3, "All operations (Deposit, Withdraw, Transfer) present in customer ledger");
            assertTrue(ds.getAllAuditLogs().size() > 0, "Audit logs populated");
            System.out.println("[PASS] 7. Swing transaction history and audit log accessibility verified.");
            passed++;

            // 8. Graceful Handling of Invalid Inputs
            boolean caughtInsufficient = false;
            try {
                bank.withdraw(newAccNum, 999999.0, "Excessive withdrawal");
            } catch (BankingException e) {
                caughtInsufficient = true;
            }
            assertTrue(caughtInsufficient, "Excessive withdrawal gracefully rejected");

            boolean caughtNegative = false;
            try {
                bank.deposit(newAccNum, -500.0, "Negative deposit");
            } catch (BankingException | IllegalArgumentException e) {
                caughtNegative = true;
            }
            assertTrue(caughtNegative, "Negative deposit gracefully rejected");
            System.out.println("[PASS] 8. Swing error handling for invalid inputs verified.");
            passed++;

            System.out.println("\n=======================================================");
            System.out.println("ALL " + passed + " SWING APPLICATION VERIFICATION TESTS PASSED!");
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

    private static void assertEquals(double expected, double actual, String msg) {
        if (Math.abs(expected - actual) > 0.001) {
            throw new AssertionError("Assertion failed [" + msg + "]: expected=" + expected + ", actual=" + actual);
        }
    }
}
