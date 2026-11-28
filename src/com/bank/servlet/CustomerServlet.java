package com.bank.servlet;

import com.bank.model.User;
import com.bank.service.AccountService;
import com.bank.service.BankingService;
import com.bank.service.TransactionService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Jakarta Servlet handling customer banking operations:
 * overview, transfers, deposits, withdrawals, passbook filtering, loans, investments, cards, and profile.
 */
@WebServlet(name = "CustomerServlet", urlPatterns = {"/api/customer/*"})
public class CustomerServlet extends HttpServlet {

    private final AccountService accountService = new AccountService();
    private final TransactionService transactionService = new TransactionService();
    private final BankingService bankingService = new BankingService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String subPath = ServletUtil.normalizeSubPath(req);
        User user = ServletUtil.getRequiredUser(req);
        if (user == null) {
            ServletUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required.");
            return;
        }

        try {
            if ("/overview".equals(subPath)) {
                Map<String, Object> res = accountService.getCustomerDashboardOverview(user.getId());
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/transactions".equals(subPath)) {
                String type = req.getParameter("type");
                String search = req.getParameter("search");
                Double min = ServletUtil.parseOptionalDouble(req.getParameter("min"), "min");
                Double max = ServletUtil.parseOptionalDouble(req.getParameter("max"), "max");
                List<Map<String, Object>> res = transactionService.filterTransactions(user.getId(), type, search, min, max);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else {
                ServletUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown customer endpoint: " + subPath);
            }
        } catch (Exception e) {
            ServletUtil.handleException(resp, e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String subPath = ServletUtil.normalizeSubPath(req);
        User user = ServletUtil.getRequiredUser(req);
        if (user == null) {
            ServletUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required.");
            return;
        }

        try {
            Map<String, Object> body = ServletUtil.readJsonBody(req);

            if ("/transfer".equals(subPath)) {
                String fromAcc = ServletUtil.getString(body, "fromAccount");
                String toAcc = ServletUtil.getString(body, "toAccount");
                double amount = ServletUtil.getDouble(body, "amount", 0.0);
                String transferMode = ServletUtil.getString(body, "transferMode");
                String recipientIfsc = ServletUtil.getString(body, "recipientIfsc");
                String desc = ServletUtil.getString(body, "description");
                String pin = ServletUtil.getString(body, "securityPin");
                Map<String, Object> res = transactionService.transferFundsDetailed(
                        user.getId(), fromAcc, toAcc, amount, transferMode, recipientIfsc, desc, pin);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/deposit".equals(subPath)) {
                String acc = ServletUtil.getString(body, "accountNumber");
                double amount = ServletUtil.getDouble(body, "amount", 0.0);
                String desc = ServletUtil.getString(body, "description");
                Map<String, Object> res = transactionService.deposit(user.getId(), acc, amount, desc);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/withdraw".equals(subPath)) {
                String acc = ServletUtil.getString(body, "accountNumber");
                double amount = ServletUtil.getDouble(body, "amount", 0.0);
                String desc = ServletUtil.getString(body, "description");
                Map<String, Object> res = transactionService.withdraw(user.getId(), acc, amount, desc);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/loans/apply".equals(subPath)) {
                String loanType = ServletUtil.getString(body, "loanType");
                double amount = ServletUtil.getDouble(body, "amount", 0.0);
                int tenure = ServletUtil.getInt(body, "tenureMonths", 12);
                String purpose = ServletUtil.getString(body, "purpose");
                Object res = bankingService.applyForLoan(user.getId(), loanType, amount, tenure, purpose).toMap();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_CREATED, res);

            } else if ("/loans/pay-emi".equals(subPath)) {
                String loanId = ServletUtil.getString(body, "loanId");
                String fromAcc = ServletUtil.getString(body, "fromAccount");
                Map<String, Object> res = bankingService.payLoanEmi(user.getId(), loanId, fromAcc);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/investments/create".equals(subPath)) {
                String fromAcc = ServletUtil.getString(body, "fromAccount");
                String invType = ServletUtil.getString(body, "type");
                String name = ServletUtil.getString(body, "name");
                double amount = ServletUtil.getDouble(body, "amount", 0.0);
                int duration = ServletUtil.getInt(body, "durationMonths", 12);
                Object res = bankingService.createInvestment(user.getId(), fromAcc, invType, name, amount, duration).toMap();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_CREATED, res);

            } else if ("/investments/withdraw".equals(subPath)) {
                String invId = ServletUtil.getString(body, "investmentId");
                String toAcc = ServletUtil.getString(body, "toAccount");
                Map<String, Object> res = bankingService.withdrawInvestment(user.getId(), invId, toAcc);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/accounts/open".equals(subPath)) {
                String type = ServletUtil.getString(body, "accountType");
                double initDep = ServletUtil.getDouble(body, "initialDeposit", 1000.0);
                String extra1 = ServletUtil.getString(body, "extra1");
                String extra2 = ServletUtil.getString(body, "extra2");
                Object res = accountService.openNewAccountDetailed(user.getId(), type, initDep, extra1, extra2).toMap();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_CREATED, res);

            } else if ("/cards/toggle-freeze".equals(subPath)) {
                String acc = ServletUtil.getString(body, "accountNumber");
                boolean frozen = accountService.toggleCardFreeze(user.getId(), acc);
                Map<String, Object> res = new HashMap<>();
                res.put("status", "SUCCESS");
                res.put("cardFrozen", frozen);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/profile/update".equals(subPath)) {
                String fn = ServletUtil.getString(body, "fullName");
                String em = ServletUtil.getString(body, "email");
                String ph = ServletUtil.getString(body, "phone");
                String addr = ServletUtil.getString(body, "address");
                String curPass = ServletUtil.getString(body, "currentPassword");
                String newPass = ServletUtil.getString(body, "newPassword");
                String pin = ServletUtil.getString(body, "securityPin");
                accountService.updateCustomerProfile(user.getId(), fn, em, ph, addr, curPass, newPass, pin);
                Map<String, Object> res = new HashMap<>();
                res.put("status", "SUCCESS");
                res.put("message", "Profile updated successfully.");
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else {
                ServletUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown customer endpoint: " + subPath);
            }
        } catch (Exception e) {
            ServletUtil.handleException(resp, e);
        }
    }
}
