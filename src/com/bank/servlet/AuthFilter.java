package com.bank.servlet;

import com.bank.exceptions.BankingException;
import com.bank.model.User;
import com.bank.service.AuthService;
import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Servlet Filter enforcing session/token authentication and role-based access control (RBAC)
 * across all /api/* endpoints.
 */
@WebFilter(filterName = "AuthFilter", urlPatterns = {"/api/*"})
public class AuthFilter implements Filter {

    private final AuthService authService = new AuthService();

    private boolean isTrustedOrigin(String origin) {
        if (origin == null || origin.isEmpty()) return false;
        return origin.matches("^https?://(localhost|127\\.0\\.0\\.1)(:\\d+)?$");
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        req.setCharacterEncoding("UTF-8");
        resp.setCharacterEncoding("UTF-8");

        String origin = req.getHeader("Origin");
        if (isTrustedOrigin(origin)) {
            resp.setHeader("Access-Control-Allow-Origin", origin);
            resp.setHeader("Vary", "Origin");
            resp.setHeader("Access-Control-Allow-Credentials", "true");
        }
        resp.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        resp.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");

        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            return;
        }

        String contextPath = req.getContextPath() != null ? req.getContextPath() : "";
        String uri = req.getRequestURI();
        String route = uri.startsWith(contextPath) ? uri.substring(contextPath.length()) : uri;

        // Public authentication routes
        if ("/api/auth/login".equals(route)
                || "/api/auth/register".equals(route)
                || "/api/auth/logout".equals(route)) {
            chain.doFilter(request, response);
            return;
        }

        User user;
        try {
            user = ServletUtil.resolveAuthenticatedUser(req, authService);
        } catch (BankingException be) {
            ServletUtil.sendError(resp, be.getStatusCode(), be.getMessage());
            return;
        }

        if (user == null) {
            ServletUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED,
                    "Session expired or missing authentication. Please log in.");
            return;
        }

        // Role-based access control
        if (route.startsWith("/api/admin/") && !"ADMIN".equalsIgnoreCase(user.getRole())) {
            ServletUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Administrative privileges are required.");
            return;
        }

        if (route.startsWith("/api/customer/") && !"CUSTOMER".equalsIgnoreCase(user.getRole())) {
            ServletUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Customer role access is required for this endpoint.");
            return;
        }

        req.setAttribute(ServletUtil.ATTR_AUTHENTICATED_USER, user);
        chain.doFilter(request, response);
    }
}
