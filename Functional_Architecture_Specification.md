# Functional Architecture Specification: VigilantForce
**Version:** 1.0.0  
**Project Package:** `com.fieldforce.vigilantforce`  
**Role:** Principal Android Systems Architect Document

---

## 1. GLOBAL SYSTEM ARCHITECTURE & ENVIRONMENT CORE

### 1.1 Dual-Permission Security Gate
The system operates on a Role-Based Access Control (RBAC) model. Authenticated credentials are encapsulated within a central session management layer that dictates the application’s behavioral state.
*   **Token Mapping:** Upon successful authentication (Firebase Auth or Sandbox Bypass), the system generates a session token containing the User ID, Display Name, and designated Authorization Role.
*   **Domain Isolation:** The UI dynamically reconfigures its navigation hierarchy and menu visibility based on whether the active token carries the `ADMIN` or `SALESMAN` flag. This ensures strict functional isolation between the corporate oversight and field operative domains.

### 1.2 Dual-Mode Network Engine
To support high-reliability operations in connectivity-challenged environments, the architecture utilizes a hybrid data-shuttling engine.
*   **Switchable Connectivity:** Controlled via a global compilation constant, the app can toggle between a **Live Cloud Mode** (Firebase-connected) and a **Standalone Sandbox Mode** (isolated offline testing).
*   **Single Source of Truth (SSOT):** Regardless of network mode, the local Room SQLite database serves as the primary data orchestrator. All inbound and outbound data packets pass through the Room layer first, ensuring that UI components always render from a consistent local cache, which is subsequently synchronized with the cloud via a background persistence worker.

---

## 2. ADMINISTRATIVE CONTROL PANEL CAPABILITIES

### 2.1 High-Density Directory Engine
The Admin dashboard is engineered to handle enterprise-scale datasets containing 1,500+ commercial merchant profiles without rendering latency.
*   **List Virtualization:** Utilizing a differential data-patching algorithm, the UI only renders visible rows, allowing for fluid search-filtering and scrolling across the entire retail directory.
*   **Stateful Badging:** Merchants are visually categorized by their relationship status (Active/Frozen Core vs. Prospect Lead), enabling rapid identification of route priorities.

### 2.2 Task Allocation Framework
Administrators govern the field workforce through a structured assignment workflow.
*   **Assignment Metadata:** Every allocation is a serialized object binding an Agent ID to a specific Date String and Store ID.
*   **Business Action Mapping:** Each assignment carries a mandatory `taskType` property (PAYMENT, ORDER, or PITCH), which dictates the specific interface and validation rules the agent will encounter in the field.

### 2.3 Live Performance Control Tower
Oversight is maintained through real-time mathematical aggregation of field activities.
*   **Completion Ratios:** The system dynamically computes the progress of each agent by calculating the ratio of `COMPLETED` allocations against the `TOTAL` daily assignments.
*   **Executive Metrics:** Aggregated data visualizations track unverified cash totals and lead conversion rates across the entire workforce.

### 2.4 Physical Cash Verification Queue
To eliminate financial discrepancies, the system employs a ledger escrow mechanism.
*   **Reconciliation Pipeline:** All cash collections submitted by field agents are locked under a `PENDING_VERIFICATION` state.
*   **Manual Clearance:** Funds are only applied to the merchant’s master ledger and deducted from their outstanding debt once an Administrator manually audits and clears the transaction from the audit queue.

---

## 3. FIELD INTELLIGENCE OPERATIONS

### 3.1 Mathematical Geofence Security Gate
To prevent fraudulent remote check-ins, the salesman's interface is gated by a rigid 50-meter geographical proximity boundary.
*   **Haversine Math Framework:** The system utilizes the Haversine Formula to calculate the great-circle distance between the agent's live hardware GPS coordinates and the merchant's fixed coordinate property in the database.
*   **Access Rules:** If the calculated distance exceeds 50 meters, the system blocks the interaction activity entirely, forcing the agent to move physically within the property boundary to unlock the operational forms.

### 3.2 Interactive Order-Taking Spreadsheet
The inventory module provides a digital replacement for traditional order sheets.
*   **Real-time SKU Matrix:** A quantitative interface allows for incremental stock selection with instant line-item subtotaling.
*   **Sticky Invoice Footer:** An intelligent UI element tracks the total item count and the overall invoice price accumulation across the entire order, updating reactively as selections are modified.

### 3.3 Dynamic Ledger Balance Reducer
The payment module handles complex financial settlement logic in the field.
*   **Balance Reconciliation:** Upon inputting a cash amount, the system automatically retrieves the merchant’s prior balance and calculates the post-payment debt.
*   **Audit Readiness:** Every submission requires a geotagged, watermarked photo capture that is hard-imprinted with the agent's ID and location metadata to prevent image spoofing.

---

## 4. DUAL-RECEIPT SYSTEM & REACTIVE TRANSITIONS

### 4.1 Instant Merchant Notification
The system utilizes high-priority push notification channels (FCM) to close data tracking loops.
*   **Transparency Engine:** Every cash collection triggers an immediate, un-bypassable transaction summary receipt sent directly to the merchant's device. 
*   **Embezzlement Mitigation:** By detailing the exact amount paid, the previous balance, and the remaining pending balance, the system ensures that agents and merchants are in perfect financial alignment.

### 4.2 Inter-Fragment Reactive Handshake
The UI utilizes asynchronous event streams (Flow/StateFlow) to maintain state consistency without manual refreshes.
*   **Signal Propagation:** When a field operation (such as a payment) is finalized, an internal app-wide signal is broadcast.
*   **Instant UI Refresh:** Background fragments catch these signals instantly, allowing the salesman’s route checklist and the admin’s progress indicators to transition their visual states and progress bars smoothly in real time.
