# VigilantForce — Enterprise Field-Force Management System

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)](#)
[![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)](#)
[![Architecture](https://img.shields.io/badge/Architecture-MVVM%20+%20Clean-blue)](#)
[![Status](https://img.shields.io/badge/Status-Active%20Development%20/%20WIP-orange)](#)

> 🚧 **Work In Progress (WIP Notice):** This repository represents an active internship engineering project. The core infrastructure, security gates, and network engine are fully architected, while final module debugging and optimization are ongoing.

**VigilantForce** is an enterprise-scale, offline-first Android application designed to optimize field-force operations, logistics, track-and-trace monitoring, and secure financial reconciliation for field agents and administrators.

---

## 🏗️ Architectural Core & Global Systems

The system is built on a highly resilient runtime environment designed to handle enterprise data loads under strict security protocols.

### 1. Dual-Permission Security Gate (RBAC)
The application implements a strict **Role-Based Access Control (RBAC)** model powered by a central session management layer.
* **Token Mapping:** Upon successful authentication, a session token is generated containing the User ID, Display Name, and an explicit Authorization Role (`ADMIN` or `SALESMAN`).
* **Domain Isolation:** The entire UI dynamically reconfigures its navigation graph, menu visibility, and accessible activities at runtime based on the token's flags, ensuring absolute data isolation between corporate oversight and field operations.

### 2. Dual-Mode Network Engine
To handle low-connectivity or remote field environments, the system utilizes a custom data-shuttling hybrid engine:
* **Switchable Connectivity:** Controlled via a global compilation constant, the app instantly toggles between **Live Cloud Mode** (Firebase-connected) and a completely isolated **Standalone Sandbox Mode** (offline mock environment).
* **Single Source of Truth (SSOT):** Regardless of network status, all inbound/outbound packets flow through a local **Room SQLite Database** first. UI components observe the local Room layer via reactive streams, ensuring zero UI latency. A background persistence worker handles downstream synchronization when internet access stabilizes.

---

## 🎛️ Administrative Control Tower Capabilities

The Administrative dashboard provides corporate oversight with zero-latency data visualization and tight financial ledger escrow management.

| Feature Component | Technical Execution | Business Impact |
| :--- | :--- | :--- |
| **High-Density Directory** | List Virtualization using a differential data-patching algorithm (`DiffUtil`). Easily renders 1,500+ merchant records. | Eliminates rendering lag, allowing smooth search-filtering of massive client bases. |
| **Task Allocation Engine** | Serialized metadata binding Agent ID, Date String, Store ID, and a mandatory `taskType` enum (`PAYMENT`, `ORDER`, `PITCH`). | Mandates rigid validation workflows and custom UI rendering based on assigned task types. |
| **Live Control Tower** | Asynchronous mathematical aggregation calculating the ratio of `COMPLETED` assignments against `TOTAL` daily tasks. | Provides live tracking of workforce completion ratios, unverified cash pools, and lead conversion rates. |
| **Cash Verification Queue** | Financial ledger escrow tracking. All field collections are locked in a `PENDING_VERIFICATION` state. | Mitigates financial discrepancy; funds are only applied to the master ledger after a manual admin audit. |

---

## 🏃 Field Intelligence Operations (Salesman Module)

The mobile agent interface maximizes operational accountability through math-gated security and defensive data capture.

### 📍 Mathematical Geofence Security Gate
To completely eliminate fraudulent remote check-ins, access to a merchant's dashboard is strictly gated by a 50-meter geographical boundary. The system calculates the great-circle distance between the device's live hardware GPS and the merchant's fixed database coordinates using the **Haversine Formula**:

$$d = 2R \arcsin\left(\sqrt{\sin^2\left(\frac{\Delta \phi}{2}\right) + \cos(\phi_1)\cos(\phi_2)\sin^2\left(\frac{\Delta \lambda}{2}\right)}\right)$$

If $d > 50\text{ meters}$, the system hard-locks the interaction activity, preventing spoofed check-ins.

### 🛒 Interactive Order Spreadsheet
* **Real-Time SKU Matrix:** Quantitative matrix selection with instant line-item subtotaling.
* **Sticky Invoice Footer:** Uses reactive data structures to track total item count and overall cumulative price changes dynamically as inventory levels scale.

### 📉 Dynamic Ledger Balance Reducer
* **Automated Reconciliation:** Processes cash inputs against historical client balances to compute post-payment debt on the fly.
* **Anti-Spoofing Audit:** Demands a mandatory camera capture that hard-imprints agent metadata, location coordinates, and timestamps onto the image file.

---

## 🔄 Reactive Data Flow & Synchronization

The app utilizes reactive streams to maintain absolute state consistency across independent UI modules without expensive manual lifecycle refreshes.
