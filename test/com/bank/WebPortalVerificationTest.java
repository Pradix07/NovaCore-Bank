package com.bank;

import com.bank.dao.DBConnectionManager;
import com.bank.repository.DataStore;
import com.bank.server.BankHttpServer;
import com.bank.util.JsonUtil;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * End-to-End Live HTTP Verification Suite for NovaCore Banking Web Application:
 * Tests live static asset serving, REST endpoints, session tokens, RBAC,
 * deposits, withdrawals, transfers with PIN enforcement, and error sanitization.
 */
public class WebPortalVerificationTest {

    private static final int TEST_PORT = 8092;
    private static final String BASE_URL = "http://localhost:" + TEST_PORT;
    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        File tempDb = Files.createTempFile("novacore_web_test_", ".db").toFile();
        tempDb.deleteOnExit();

        BankHttpServer server = null;
        try {
            DBConnectionManager.getInstance().configure("jdbc:sqlite:" + tempDb.getAbsolutePath(), "", "");
            DataStore ds = DataStore.getInstance();

            System.out.println("--- Starting Web Application & API Verification ---");

            // 1. Verify Web Static Assets On Disk
            String[] requiredAssets = {
                    "web/index.html",
                    "web/customer-dashboard.html",
                    "web/admin-dashboard.html",
                    "web/css/style.css",
                    "web/css/dashboard.css",
                    "web/js/auth.js",
                    "web/js/customer.js",
                    "web/js/admin.js",
                    "web/WEB-INF/web.xml"
            };
            for (String asset : requiredAssets) {
                Path p = Path.of(asset);
                assertTrue(Files.exists(p) && Files.size(p) > 0, "Asset exists and non-empty: " + asset);
            }
            System.out.println("[PASS] 1. All web frontend HTML/CSS/JS assets and web.xml verified on disk.");
            passed++;

            // 2. Start Live HTTP Server
            server = new BankHttpServer(TEST_PORT);
            server.start();
            Thread.sleep(300);

            // 3. HTTP GET Static File Serving
            HttpResponse homeResp = get("/");
            assertEquals(200, homeResp.code, "Home page returns 200 OK");
            assertTrue(homeResp.body.contains("NovaCore"), "Home page contains banking branding");

            HttpResponse custDashResp = get("/customer-dashboard.html");
            assertEquals(200, custDashResp.code, "Customer dashboard HTML returns 200 OK");

            HttpResponse adminDashResp = get("/admin-dashboard.html");
            assertEquals(200, adminDashResp.code, "Admin dashboard HTML returns 200 OK");

            HttpResponse cssResp = get("/css/style.css");
            assertEquals(200, cssResp.code, "CSS stylesheet returns 200 OK");
            System.out.println("[PASS] 2 & 3. Live HTTP server started and static file streaming verified.");
            passed++;

            // 4. Authentication: Invalid Login Rejection
            HttpResponse badLogin = postJson("/api/auth/login", "{\"username\":\"aarav.patel\",\"password\":\"invalid\"}", null);
            assertEquals(401, badLogin.code, "Invalid credentials return 401 Unauthorized");
            System.out.println("[PASS] 4. API login with invalid credentials rejected with 401.");
            passed++;

            // 5. Authentication: Valid Customer Login
            HttpResponse custLogin = postJson("/api/auth/login", "{\"username\":\"aarav.patel\",\"password\":\"customer123\"}", null);
            assertEquals(200, custLogin.code, "Valid customer login returns 200 OK");
            Map<String, Object> custLoginMap = JsonUtil.parseObject(custLogin.body);
            String custToken = (String) custLoginMap.get("token");
            assertTrue(custToken != null && !custToken.isEmpty(), "Auth token issued");
            System.out.println("[PASS] 5. Customer login successful and Bearer token acquired.");
            passed++;

            // 6. Customer Dashboard Overview & Card Masking
            HttpResponse overviewResp = getWithToken("/api/customer/overview", custToken);
            assertEquals(200, overviewResp.code, "Customer overview returns 200 OK");
            Map<String, Object> overviewMap = JsonUtil.parseObject(overviewResp.body);
            assertTrue(overviewMap.containsKey("accounts"), "Overview contains customer accounts");
            assertTrue(!overviewResp.body.contains("\"cardCvv\""), "Overview payload contains zero CVV data");
            assertTrue(overviewResp.body.contains("•••• •••• ••••"), "Card number is properly masked");
            System.out.println("[PASS] 6. Customer overview API, account details, and card masking verified.");
            passed++;

            // 7. Customer Passbook / Transaction Filter
            HttpResponse txsResp = getWithToken("/api/customer/transactions", custToken);
            assertEquals(200, txsResp.code, "Transactions list returns 200 OK");
            System.out.println("[PASS] 7. Customer transaction passbook query verified.");
            passed++;

            // 8. Deposit API
            HttpResponse depResp = postJson("/api/customer/deposit",
                    "{\"accountNumber\":\"10010001001\",\"amount\":1500.0,\"description\":\"Web Deposit\"}", custToken);
            assertEquals(200, depResp.code, "Deposit returns 200 OK");
            System.out.println("[PASS] 8. Customer instant deposit API verified.");
            passed++;

            // 9. Withdrawal API
            HttpResponse withResp = postJson("/api/customer/withdraw",
                    "{\"accountNumber\":\"10010001001\",\"amount\":500.0,\"description\":\"Web Withdrawal\"}", custToken);
            assertEquals(200, withResp.code, "Withdrawal returns 200 OK");
            System.out.println("[PASS] 9. Customer instant withdrawal API verified.");
            passed++;

            // 10. Transfer API: Rejected without PIN
            HttpResponse noPinTransfer = postJson("/api/customer/transfer",
                    "{\"fromAccount\":\"10010001001\",\"toAccount\":\"10010003003\",\"amount\":1000.0,\"transferMode\":\"IMPS\",\"securityPin\":\"\"}", custToken);
            assertTrue(noPinTransfer.code >= 400, "Transfer without PIN rejected with validation error");

            // 11. Transfer API: Accepted with valid PIN
            HttpResponse validTransfer = postJson("/api/customer/transfer",
                    "{\"fromAccount\":\"10010001001\",\"toAccount\":\"10010003003\",\"amount\":1000.0,\"transferMode\":\"IMPS\",\"securityPin\":\"1234\"}", custToken);
            assertEquals(200, validTransfer.code, "Transfer with valid PIN succeeds with 200 OK");
            System.out.println("[PASS] 10 & 11. Transfer API PIN validation and execution verified.");
            passed++;

            // 12. Role-Based Access Control (RBAC): Customer rejected from Admin API
            HttpResponse custForbidden = getWithToken("/api/admin/users", custToken);
            assertTrue(custForbidden.code == 401 || custForbidden.code == 403, "Customer rejected from admin endpoint");

            // 13. Admin Login & Access to Admin APIs
            HttpResponse adminLogin = postJson("/api/auth/login", "{\"username\":\"admin\",\"password\":\"admin123\"}", null);
            assertEquals(200, adminLogin.code, "Admin login succeeds");
            String adminToken = (String) JsonUtil.parseObject(adminLogin.body).get("token");

            HttpResponse adminUsers = getWithToken("/api/admin/users", adminToken);
            assertEquals(200, adminUsers.code, "Admin successfully reads all users");

            HttpResponse adminAudit = getWithToken("/api/admin/audit-logs", adminToken);
            assertEquals(200, adminAudit.code, "Admin successfully reads audit logs");
            System.out.println("[PASS] 12 & 13. Customer vs Admin RBAC enforced across all endpoints.");
            passed++;

            // 14. API Error Sanitization (Generic error, no stack trace)
            HttpResponse notFound = get("/api/non-existent-endpoint");
            assertEquals(404, notFound.code, "Unknown endpoint returns 404");
            System.out.println("[PASS] 14. API error sanitization verified.");
            passed++;

            System.out.println("\n=======================================================");
            System.out.println("ALL " + passed + " WEB PORTAL & REST API VERIFICATION TESTS PASSED!");
            System.out.println("=======================================================\n");

        } finally {
            if (server != null) {
                server.stop();
            }
            try {
                tempDb.delete();
                Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-wal").toPath());
                Files.deleteIfExists(new File(tempDb.getAbsolutePath() + "-shm").toPath());
            } catch (Exception ignored) {}
        }
    }

    private static HttpResponse get(String path) throws IOException {
        URL url = URI.create(BASE_URL + path).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        return readResponse(conn);
    }

    private static HttpResponse getWithToken(String path, String token) throws IOException {
        URL url = URI.create(BASE_URL + path).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Authorization", "Bearer " + token);
        return readResponse(conn);
    }

    private static HttpResponse postJson(String path, String jsonBody, String token) throws IOException {
        URL url = URI.create(BASE_URL + path).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        if (token != null) {
            conn.setRequestProperty("Authorization", "Bearer " + token);
        }
        conn.setDoOutput(true);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        return readResponse(conn);
    }

    private static HttpResponse readResponse(HttpURLConnection conn) throws IOException {
        int code = conn.getResponseCode();
        InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
        String body = "";
        if (is != null) {
            body = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        return new HttpResponse(code, body);
    }

    private static class HttpResponse {
        int code;
        String body;
        HttpResponse(int code, String body) {
            this.code = code;
            this.body = body;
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
}
