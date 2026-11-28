package com.bank.servlet;

import com.bank.exceptions.BankingException;
import com.bank.exceptions.ValidationException;
import com.bank.model.User;
import com.bank.repository.DataStore;
import com.bank.service.AuthService;
import com.bank.util.JsonUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Shared utility methods for Jakarta Servlet controllers and filters.
 * Centralizes JSON I/O, session/token extraction, and exception-to-HTTP mapping.
 */
public final class ServletUtil {

    public static final String ATTR_AUTHENTICATED_USER = "authenticatedUser";
    public static final String SESSION_USER_ID = "userId";
    public static final String SESSION_USERNAME = "username";
    public static final String SESSION_ROLE = "role";
    public static final String SESSION_TOKEN = "authToken";

    private ServletUtil() {
    }

    public static Map<String, Object> readJsonBody(HttpServletRequest req) throws IOException {
        byte[] bytes = req.getInputStream().readAllBytes();
        String json = new String(bytes, StandardCharsets.UTF_8);
        if (json.trim().isEmpty()) {
            return new HashMap<>();
        }
        Map<String, Object> parsed = JsonUtil.parseObject(json);
        return parsed != null ? parsed : new HashMap<>();
    }

    public static void sendJson(HttpServletResponse resp, int statusCode, Object data) throws IOException {
        resp.setStatus(statusCode);
        resp.setCharacterEncoding("UTF-8");
        resp.setContentType("application/json; charset=UTF-8");
        String json = JsonUtil.toJson(data);
        PrintWriter writer = resp.getWriter();
        writer.write(json);
        writer.flush();
    }

    public static void sendError(HttpServletResponse resp, int statusCode, String message) throws IOException {
        Map<String, Object> err = new HashMap<>();
        err.put("status", "ERROR");
        err.put("statusCode", statusCode);
        err.put("message", message);
        sendJson(resp, statusCode, err);
    }

    public static void handleException(HttpServletResponse resp, Exception e) throws IOException {
        if (e instanceof BankingException) {
            BankingException be = (BankingException) e;
            sendError(resp, be.getStatusCode(), be.getMessage());
        } else if (e instanceof IllegalArgumentException) {
            sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } else {
            e.printStackTrace();
            sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Internal Server Error");
        }
    }

    public static String extractBearerToken(HttpServletRequest req) {
        String authHeader = req.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            if (!token.isEmpty()) {
                return token;
            }
        }
        HttpSession session = req.getSession(false);
        if (session != null) {
            Object sessionToken = session.getAttribute(SESSION_TOKEN);
            if (sessionToken instanceof String && !((String) sessionToken).isEmpty()) {
                return (String) sessionToken;
            }
        }
        return null;
    }

    public static User resolveAuthenticatedUser(HttpServletRequest req, AuthService authService) {
        // 1. Prefer HttpSession if already established
        HttpSession session = req.getSession(false);
        if (session != null) {
            Object uid = session.getAttribute(SESSION_USER_ID);
            if (uid instanceof String && !((String) uid).isEmpty()) {
                User user = DataStore.getInstance().getUserById((String) uid);
                if (user != null && user.isActive()) {
                    return user;
                }
            }
        }

        // 2. Fallback to Bearer token (used by existing SPA fetch calls)
        String token = extractBearerToken(req);
        if (token != null && !token.isEmpty()) {
            User user = authService.authenticateToken(token);
            if (user != null) {
                HttpSession newSession = req.getSession(true);
                newSession.setAttribute(SESSION_USER_ID, user.getId());
                newSession.setAttribute(SESSION_USERNAME, user.getUsername());
                newSession.setAttribute(SESSION_ROLE, user.getRole());
                newSession.setAttribute(SESSION_TOKEN, token);
                return user;
            }
        }
        return null;
    }

    public static User getRequiredUser(HttpServletRequest req) {
        Object attr = req.getAttribute(ATTR_AUTHENTICATED_USER);
        if (attr instanceof User) {
            return (User) attr;
        }
        return null;
    }

    public static String normalizeSubPath(HttpServletRequest req) {
        String pathInfo = req.getPathInfo();
        if (pathInfo == null || pathInfo.isEmpty()) {
            return "/";
        }
        if (pathInfo.length() > 1 && pathInfo.endsWith("/")) {
            return pathInfo.substring(0, pathInfo.length() - 1);
        }
        return pathInfo;
    }

    public static String getString(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val != null ? String.valueOf(val) : null;
    }

    public static double getDouble(Map<String, Object> map, String key, double defaultVal) {
        Object val = map.get(key);
        if (val == null) return defaultVal;
        if (val instanceof Number) return ((Number) val).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(val));
        } catch (NumberFormatException e) {
            throw new ValidationException("Invalid numeric value for field '" + key + "'.");
        }
    }

    public static int getInt(Map<String, Object> map, String key, int defaultVal) {
        Object val = map.get(key);
        if (val == null) return defaultVal;
        if (val instanceof Number) return ((Number) val).intValue();
        try {
            return Integer.parseInt(String.valueOf(val));
        } catch (NumberFormatException e) {
            throw new ValidationException("Invalid integer value for field '" + key + "'.");
        }
    }

    public static Double parseOptionalDouble(String value, String paramName) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException("Invalid numeric query parameter '" + paramName + "'.");
        }
    }
}
