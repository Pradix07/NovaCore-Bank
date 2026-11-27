# 🏦 NovaCore Bank of India — Review 2 Presentation Deck

> **Project:** Core Banking & Enterprise Financial Management System  
> **Course / Program:** HCL GUVI Project Review 2  
> **Runtime Environment:** Java SE 25 | Apache Tomcat 10.1 Target | Jakarta Servlet 6.0 | SQLite 3 JDBC  
> **Submission Date:** 28 November 2026

---

## 📑 Slide Directory
- **Slide 1:** Title & Project Overview
- **Slide 2:** Problem Statement
- **Slide 3:** Project Objectives for Review 2
- **Slide 4:** Technology Stack & Environment
- **Slide 5:** Multi-Tier System Architecture
- **Slide 6:** Relational Database Schema & ER Design
- **Slide 7:** Jakarta Servlet & Enterprise JDBC Integration
- **Slide 8:** Dual Client Interfaces: Java Swing & Web Portal
- **Slide 9:** Cryptographic & API Security Hardening
- **Slide 10:** Comprehensive Verification & Automated Test Results
- **Slide 11:** Team Roles & Development Milestones
- **Slide 12:** Project Innovation & Conclusion

---

<!-- SLIDE 1 -->
## 📌 Slide 1: Title & Project Overview

### **NovaCore Bank of India**
*Next-Generation Dual-Channel Core Banking Platform*

* **Domain:** Core Financial Services & Retail/Corporate Banking
* **Architecture:** Enterprise Multi-Tier Client-Server Architecture (Java Swing Desktop + Jakarta Servlet Web Backend)
* **Target Audience:** Indian retail customers, micro-businesses/MSMEs, university students, and bank administrative officers
* **Current Milestone:** HCL GUVI Review 2 Qualification & Submission

---

<!-- SLIDE 2 -->
## 📌 Slide 2: Problem Statement

### Challenges in Traditional Academic & Core Banking Implementations:
1. **Architectural Channel Fragmentation:** Most banking software projects either provide only a desktop GUI or an isolated web page without a shared, synchronized transactional persistence layer.
2. **Lack of ACID Reliability:** Simultaneous fund transfers often perform multi-step debit and credit operations without transactional atomicity—risking corrupted ledger balances on runtime exceptions.
3. **Weak Authentication & Credential Storage:** Legacy projects frequently store passwords in plaintext or un-salted SHA-256 hashes, expose sensitive CVV values in databases and APIs, and permit transfers without PIN validation.
4. **Servlet Specification Disconnect:** Previous versions relied on embedded custom HTTP dispatchers rather than the enterprise Jakarta Servlet specification required for standard Java EE/Jakarta EE application servers.

---

<!-- SLIDE 3 -->
## 📌 Slide 3: Project Objectives for Review 2

### Review 2 Milestone Goals:
* **Jakarta Servlet 6.0 Migration:** Implement proper Jakarta Servlet controllers (`AuthServlet`, `CustomerServlet`, `AdminServlet`) and `AuthFilter` targeting Apache Tomcat 10.1+.
* **Atomic JDBC Transactions:** Replace uncoordinated writes with atomic `connection.setAutoCommit(false)`, `commit()`, and `rollback()` across all money transfers, loan disbursements, and investments.
* **Modern Security Hardening:** Replace SHA-256 with salted BCrypt (work factor 10), provide transparent on-the-fly legacy migration, permanently eliminate CVV storage, mask card credentials, and enforce strict RBAC.
* **Dual-Interface Coexistence:** Preserve 100% of the existing Java Swing desktop GUI while connecting the responsive web client to the new servlet architecture.
* **Production Packaging:** Establish standard Maven WAR packaging (`novacore-bank.war`) alongside automated PowerShell and Batch execution scripts.

---

<!-- SLIDE 4 -->
## 📌 Slide 4: Technology Stack & Environment

| Component | Technology | Version / Specification | Role in NovaCore Bank |
| :--- | :--- | :--- | :--- |
| **Language** | Java SE | **JDK 25.0.3 (Oracle Corp)** | Core application logic, polymorphism, and concurrency |
| **Build System** | Apache Maven | **Maven 3.10.0** | Dependency resolution, test orchestration, and WAR packaging |
| **Web Tier** | Jakarta Servlet API | **6.0.0 (Jakarta EE 10)** | Enterprise request handling, sessions, and RBAC filters |
| **Servlet Target**| Apache Tomcat | **10.1+ Compatible** | Target production application server for WAR deployment |
| **Database** | SQLite Relational DB | **3.45.2.0 via JDBC 4.3** | ACID relational storage (`data/bank_master.db`) with WAL mode |
| **Cryptography** | jBCrypt | **0.4** | Salted password and transaction PIN hashing (Work factor 10) |
| **Desktop UI** | Java Swing & AWT | Standard Java 25 Runtime | Native desktop client for teller operations and customer banking |
| **Web UI** | HTML5 / CSS3 / ES6 | Vanilla Modern Web | Responsive customer and administrative banking dashboards |

---

<!-- SLIDE 5 -->
## 📌 Slide 5: Multi-Tier System Architecture

```mermaid
flowchart TD
    subgraph Client_Tier["Client Presentation Tier (Dual Channel)"]
        Swing["Java Swing GUI Desktop\n(LoginFrame, MainMenu, TransferFrame)"]
        Browser["Modern Web Browser SPA\n(HTML5, CSS3 Glassmorphism, Vanilla JS)"]
    end

    subgraph Web_Tier["Web & Controller Tier (Jakarta EE)"]
        AuthFilter["AuthFilter (Jakarta Filter)\n[Session, RBAC, Trusted CORS]"]
        AuthServ["AuthServlet (/api/auth/*)"]
        CustServ["CustomerServlet (/api/customer/*)"]
        AdminServ["AdminServlet (/api/admin/*)"]
    end

    subgraph Service_Tier["Business Logic & Security Tier"]
        AuthSvc["AuthService (BCrypt & Migration)"]
        TxnSvc["TransactionService (Atomic Transfers & PINs)"]
        BankSvc["BankingService (Loans, EMIs, SGBs)"]
        AdmSvc["AdminService (Underwriting & Audit Logs)"]
    end

    subgraph Data_Tier["Data Access & Persistence Tier"]
        DataStore["DataStore (In-Memory Cache & Atomic Coordinator)"]
        DAOs["Connection-Scoped DAOs (Account, Txn, User, Loan, Audit)"]
        DBMgr["DBConnectionManager (JDBC Connection Pool & WAL Mode)"]
        SQLite[("SQLite Relational Database\ndata/bank_master.db")]
    end

    Swing --> Service_Tier
    Swing --> DataStore
    Browser --> AuthFilter
    AuthFilter --> AuthServ & CustServ & AdminServ
    AuthServ & CustServ & AdminServ --> Service_Tier
    Service_Tier --> DataStore
    DataStore --> DAOs
    DAOs --> DBMgr
    DBMgr --> SQLite
```

---

<!-- SLIDE 6 -->
## 📌 Slide 6: Relational Database Schema & ER Design

### Exact Relational Schema (`data/schema.sql`):
* **`users` (Primary Entity):** `id` (PK), `username` (UK), `password_hash` (BCrypt `$2a$`), `role`, `transaction_pin` (BCrypt), KYC info.
* **`accounts` (Financial Entity):** `account_number` (PK), `customer_id` (FK -> `users.id` ON DELETE CASCADE), `balance`, `account_type`, `status`, `card_number` (Masked), `card_cvv` (NULL).
* **`transactions` (Audit Ledger):** `id` (PK), `source_account`, `destination_account`, `customer_id` (FK -> `users.id` ON DELETE SET NULL), `amount`, `balance_after`, `timestamp`.
* **`loans` (Credit Workflow):** `id` (PK), `customer_id` (FK -> `users.id` ON DELETE CASCADE), `amount`, `tenure_months`, `monthly_emi`, `status`.
* **`investments` (Wealth Portfolio):** `id` (PK), `customer_id` (FK -> `users.id` ON DELETE CASCADE), `type`, `principal_amount`, `current_maturity_value`.
* **`audit_logs` (Security Trail):** `id` (PK), `user_id`, `action`, `details`, `ip_address`, `timestamp`.
* **`system_settings` (Singleton Configuration):** `id` (PK), interest rates, limits, maintenance mode.

---

<!-- SLIDE 7 -->
## 📌 Slide 7: Jakarta Servlet & Enterprise JDBC Integration

### 1. Jakarta Servlet 6.0 Implementation:
* Implemented `@WebServlet` endpoints: `AuthServlet`, `CustomerServlet`, and `AdminServlet`.
* Implemented `@WebFilter` `AuthFilter` enforcing session resolution via `HttpSession` and Authorization headers, alongside role-based access control (Admin vs Customer).
* Deployed standard `web/WEB-INF/web.xml` deployment descriptor.

### 2. JDBC Transaction Management:
* **Atomic Execution:** Operations use connection-scoped methods `dao.update(conn, ...)` with `connection.setAutoCommit(false)`.
* **Guaranteed Rollback:** Any `SQLException` or validation error triggers an immediate `conn.rollback()` before propagating a descriptive `DatabaseException`.
* **Cache Synchronization:** In-memory caches in `DataStore` synchronize balances only after successful physical SQLite commits.

---

<!-- SLIDE 8 -->
## 📌 Slide 8: Dual Client Interfaces: Swing & Web

### 1. Desktop Java Swing Channel (`com.bank.gui.*`):
* **Target Users:** Branch bank managers, desk tellers, and offline-capable workstations.
* **Screens:** `LoginFrame` (with BCrypt upgrade), `MainMenuFrame`, `DepositFrame`, `WithdrawFrame`, `TransferFrame` (with PIN verification), `DisplayAccountsFrame`.
* **Real-time Sync:** Swing actions persist directly into `data/bank_master.db` with corresponding transaction records.

### 2. Web Portal Channel (`web/*.html`):
* **Target Users:** Retail banking customers and remote bank administrators.
* **Customer Portal (`customer-dashboard.html`):** Virtual RuPay debit card with card lock toggle, instant transfer modal (UPI/IMPS/NEFT), dynamic loan EMI slider calculator, and transaction passbook.
* **Admin Portal (`admin-dashboard.html`):** System metric cards, loan underwriting approval/rejection panel, user account freeze controls, rate configuration, and real-time security audit log inspector.

---

<!-- SLIDE 9 -->
## 📌 Slide 9: Cryptographic & API Security Hardening

### Comprehensive Security Upgrades Implemented in Stage 4:
1. **BCrypt Password Hashing:** Replaced legacy SHA-256 with salted BCrypt (`$2a$`, work factor 10).
2. **Transparent On-the-Fly Migration:** Legacy users logging in with valid SHA-256 passwords are automatically upgraded to BCrypt in SQLite without disruption.
3. **Transaction PIN Hashing:** 4-digit transaction and UPI PINs are hashed using BCrypt; transfers without valid PINs are rejected.
4. **CVV Elimination:** Scrubbed all persisted CVV values to `NULL` via safe migration; removed CVV fields from models, APIs, and dashboard displays.
5. **Card Number Masking:** Card numbers are formatted as `•••• •••• •••• 9012` in all API responses.
6. **API Hardening:** Removed token query parameter authentication (`?token=`), restricted CORS to trusted local loopback origins, and sanitized HTTP 500 error messages.

---

<!-- SLIDE 10 -->
## 📌 Slide 10: Verification & Automated Test Results

### 100% Passing Automated Verification Suites on JDK 25:

| Verification Suite | Target Areas Verified | Tests | Result |
| :--- | :--- | :---: | :---: |
| **`DatabaseReliabilityTest`** | Atomic money transfers, insufficient balance rejection, mid-transaction rollback, DB error propagation, and Swing deposit/withdrawal records | 7 / 7 | **PASSED** ✅ |
| **`SecurityHardeningTest`** | BCrypt registration, legacy SHA-256 migration, invalid password rejection, PIN verification/rejection, mandatory transfer PIN, CVV elimination, card masking, and RBAC | 8 / 8 | **PASSED** ✅ |
| **`SwingAppVerificationTest`** | Headless Swing Bank lifecycle, account creation, deposits, withdrawals, fund transfers with PIN, DefaultListModel display, and input error handling | 8 / 8 | **PASSED** ✅ |
| **`WebPortalVerificationTest`** | Live HTTP server, static asset streaming, customer & admin authentication, overview API, masked cards, deposits, withdrawals, PIN transfers, RBAC, and error sanitization | 11 / 11 | **PASSED** ✅ |
| **`DatabaseConstraintVerificationTest`** | DDL schema execution, primary key uniqueness, unique usernames, foreign key constraints, ON DELETE CASCADE, and ON DELETE SET NULL audit preservation | 6 / 6 | **PASSED** ✅ |
| **Source Compilation** | Compilation of all 75 production and test classes with JDK 25 | 75 Files | **0 Errors** ✅ |
| **Maven Package** | Generation of deployable `target/novacore-bank.war` | Maven WAR | **BUILD SUCCESS** ✅ |
| **Apache Tomcat 10.1** | Live WAR deployment & ₹100 deposit workflow (Ref: DEPTXN1795790) | Container | **VERIFIED (Tomcat 10.1.62)** ✅ |

---

<!-- SLIDE 11 -->
## 📌 Slide 11: Team Roles & Development Milestones

### Evolution from Review 0 to Review 2:
* **Review 0 Milestone:** Fundamental Java OOP domain model, basic account inheritance hierarchy, and initial Swing prototype.
* **Review 1 Milestone:** File-based data persistence, Indian banking features (UPI, IFSC, RuPay debit cards, Loans, Gold Bonds), and embedded web server.
* **Review 2 Milestone (Current Submission):**
  - **Milestone 1 (Audit & Architecture):** Full project audit, packaging strategy, and database backup.
  - **Milestone 2 (Jakarta Servlets):** Complete Jakarta Servlet 6.0 controllers, filters, and `web.xml` deployment descriptor.
  - **Milestone 3 (Database Reliability):** Connection-scoped DAOs, atomic multi-operation JDBC transactions, and mid-transaction rollback safety.
  - **Milestone 4 (Security Hardening):** BCrypt password and PIN hashing, legacy hash migration, CVV elimination, and card masking.
  - **Milestone 5 (Submission Readiness):** Documentation, ER & Architecture diagrams, test validation, and Review 2 presentation.

---

<!-- SLIDE 12 -->
## 📌 Slide 12: Project Innovation & Conclusion

### Key Project Innovations:
* **True Dual-Channel Coexistence:** Seamless shared transactional state across desktop Swing GUI and modern web portal without data collisions.
* **Zero-Downtime Security Migration:** Upgraded legacy cryptographic credentials to salted BCrypt automatically as users authenticate.
* **Robust Financial Integrity:** Prevents partial transfers and inconsistent account balances under unexpected runtime failures.
* **Enterprise-Ready Packaging:** Full Jakarta EE 10 WAR compliance ready for deployment on Apache Tomcat 10.1.

### Conclusion:
NovaCore Bank of India delivers a secure, robust, and scalable core banking solution that fully satisfies all rubric guidelines for HCL GUVI Review 2.
