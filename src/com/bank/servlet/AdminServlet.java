package com.bank.servlet;

import com.bank.model.LoanApplication;
import com.bank.model.User;
import com.bank.repository.DataStore;
import com.bank.service.AdminService;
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
import java.util.stream.Collectors;

/**
 * Jakarta Servlet handling administrative endpoints:
 * metrics, user management, transaction monitoring, loan underwriting, system settings, and audit logs.
 */
@WebServlet(name = "AdminServlet", urlPatterns = {"/api/admin/*"})
public class AdminServlet extends HttpServlet {

    private final AdminService adminService = new AdminService();
    private final BankingService bankingService = new BankingService();
    private final TransactionService transactionService = new TransactionService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String subPath = ServletUtil.normalizeSubPath(req);
        try {
            if ("/metrics".equals(subPath)) {
                Map<String, Object> res = adminService.getAdminDashboardMetrics();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/users".equals(subPath)) {
                List<Map<String, Object>> res = adminService.getAllUsersWithDetails();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/transactions".equals(subPath)) {
                String type = req.getParameter("type");
                String search = req.getParameter("search");
                Double min = ServletUtil.parseOptionalDouble(req.getParameter("min"), "min");
                Double max = ServletUtil.parseOptionalDouble(req.getParameter("max"), "max");
                List<Map<String, Object>> res = transactionService.filterTransactions(null, type, search, min, max);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/loans".equals(subPath)) {
                List<Map<String, Object>> res = DataStore.getInstance().getAllLoans().stream()
                        .map(LoanApplication::toMap)
                        .collect(Collectors.toList());
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/settings".equals(subPath)) {
                Map<String, Object> res = DataStore.getInstance().getSystemSettings().toMap();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/audit-logs".equals(subPath)) {
                List<Map<String, Object>> res = adminService.getAllAuditLogs();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else {
                ServletUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown admin endpoint: " + subPath);
            }
        } catch (Exception e) {
            ServletUtil.handleException(resp, e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String subPath = ServletUtil.normalizeSubPath(req);
        User admin = ServletUtil.getRequiredUser(req);
        if (admin == null) {
            ServletUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required.");
            return;
        }

        try {
            Map<String, Object> body = ServletUtil.readJsonBody(req);

            if ("/users/create".equals(subPath)) {
                String u = ServletUtil.getString(body, "username");
                String p = ServletUtil.getString(body, "password");
                String fn = ServletUtil.getString(body, "fullName");
                String em = ServletUtil.getString(body, "email");
                String ph = ServletUtil.getString(body, "phone");
                String role = ServletUtil.getString(body, "role");
                String accType = ServletUtil.getString(body, "accountType");
                double initBal = ServletUtil.getDouble(body, "initialBalance", 1000.0);
                String addr = ServletUtil.getString(body, "address");
                String pan = ServletUtil.getString(body, "panOrTaxId");
                User created = adminService.createUser(admin.getId(), u, p, fn, em, ph, role, accType, initBal, addr, pan);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_CREATED, created.toMap());

            } else if ("/users/status".equals(subPath)) {
                String targetId = ServletUtil.getString(body, "userId");
                boolean active = body.containsKey("active") && Boolean.TRUE.equals(body.get("active"));
                adminService.updateUserStatus(admin.getId(), targetId, active);
                Map<String, Object> res = new HashMap<>();
                res.put("status", "SUCCESS");
                res.put("active", active);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/users/delete".equals(subPath)) {
                String targetId = ServletUtil.getString(body, "userId");
                adminService.deleteUser(admin.getId(), targetId);
                Map<String, Object> res = new HashMap<>();
                res.put("status", "SUCCESS");
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/loans/review".equals(subPath)) {
                String loanId = ServletUtil.getString(body, "loanId");
                String action = ServletUtil.getString(body, "action");
                String remarks = ServletUtil.getString(body, "remarks");
                String targetAcc = ServletUtil.getString(body, "targetAccountNumber");
                Object res = bankingService.reviewLoan(admin.getId(), loanId, action, remarks, targetAcc).toMap();
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/settings/update".equals(subPath)) {
                adminService.updateSystemSettings(admin.getId(), body);
                Map<String, Object> res = new HashMap<>();
                res.put("status", "SUCCESS");
                res.put("message", "System settings updated successfully.");
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else {
                ServletUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown admin endpoint: " + subPath);
            }
        } catch (Exception e) {
            ServletUtil.handleException(resp, e);
        }
    }
}
