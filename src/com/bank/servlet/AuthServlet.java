package com.bank.servlet;

import com.bank.model.User;
import com.bank.service.AuthService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Jakarta Servlet handling authentication, KYC registration, session lifecycle, and profile lookup.
 */
@WebServlet(name = "AuthServlet", urlPatterns = {"/api/auth/*"})
public class AuthServlet extends HttpServlet {

    private final AuthService authService = new AuthService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String subPath = ServletUtil.normalizeSubPath(req);
        try {
            if ("/me".equals(subPath)) {
                User user = ServletUtil.getRequiredUser(req);
                if (user == null) {
                    ServletUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required.");
                    return;
                }
                Map<String, Object> res = new HashMap<>();
                res.put("user", user.toMap());
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);
            } else {
                ServletUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown auth route: " + subPath);
            }
        } catch (Exception e) {
            ServletUtil.handleException(resp, e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String subPath = ServletUtil.normalizeSubPath(req);
        try {
            if ("/login".equals(subPath)) {
                Map<String, Object> body = ServletUtil.readJsonBody(req);
                String username = ServletUtil.getString(body, "username");
                String password = ServletUtil.getString(body, "password");

                Map<String, Object> res = authService.login(username, password);
                establishSession(req, res);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else if ("/register".equals(subPath)) {
                Map<String, Object> body = ServletUtil.readJsonBody(req);
                String username = ServletUtil.getString(body, "username");
                String password = ServletUtil.getString(body, "password");
                String fullName = ServletUtil.getString(body, "fullName");
                String email = ServletUtil.getString(body, "email");
                String phone = ServletUtil.getString(body, "phone");
                String address = ServletUtil.getString(body, "address");
                String pan = ServletUtil.getString(body, "panOrTaxId");
                String aadhaar = ServletUtil.getString(body, "aadhaarNumber");
                String accType = ServletUtil.getString(body, "accountType");
                String extra1 = ServletUtil.getString(body, "extra1");
                String extra2 = ServletUtil.getString(body, "extra2");
                double initialDeposit = ServletUtil.getDouble(body, "initialDeposit", 1000.0);

                Map<String, Object> res = authService.registerCustomerDetailed(
                        username, password, fullName, email, phone, address,
                        pan, aadhaar, accType, initialDeposit, extra1, extra2
                );
                establishSession(req, res);
                ServletUtil.sendJson(resp, HttpServletResponse.SC_CREATED, res);

            } else if ("/logout".equals(subPath)) {
                String token = ServletUtil.extractBearerToken(req);
                authService.logout(token);
                HttpSession session = req.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                Map<String, Object> res = new HashMap<>();
                res.put("status", "SUCCESS");
                res.put("message", "Logged out successfully from NovaCore Bank of India.");
                ServletUtil.sendJson(resp, HttpServletResponse.SC_OK, res);

            } else {
                ServletUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown auth route: " + subPath);
            }
        } catch (Exception e) {
            ServletUtil.handleException(resp, e);
        }
    }

    @SuppressWarnings("unchecked")
    private void establishSession(HttpServletRequest req, Map<String, Object> authResponse) {
        HttpSession oldSession = req.getSession(false);
        if (oldSession != null) {
            oldSession.invalidate();
        }
        HttpSession session = req.getSession(true);
        session.setMaxInactiveInterval(30 * 60);

        Object tokenObj = authResponse.get("token");
        if (tokenObj instanceof String) {
            session.setAttribute(ServletUtil.SESSION_TOKEN, tokenObj);
        }
        Object userObj = authResponse.get("user");
        if (userObj instanceof Map) {
            Map<String, Object> userMap = (Map<String, Object>) userObj;
            session.setAttribute(ServletUtil.SESSION_USER_ID, userMap.get("id"));
            session.setAttribute(ServletUtil.SESSION_USERNAME, userMap.get("username"));
            session.setAttribute(ServletUtil.SESSION_ROLE, userMap.get("role"));
        }
    }
}
