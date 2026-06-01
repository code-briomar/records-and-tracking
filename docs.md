# Clerk Workflow Enhancements Walkthrough

We have successfully implemented and integrated three major clerk productivity features on the `feature/clerk-features` branch.

---

## 🛠️ Changes Implemented

We created new data entities, API services, and user interfaces to bridge the interoperability gaps and automate tasks:

```mermaid
graph TD
    subgraph eCitizen & Uadilifu Portal
        EC[eCitizen Gateway] -->|Pull Data| ES[ECitizenImportService]
        ES -->|Register Case & Assess Fees| DB[(Local Database)]
    end

    subgraph M-Pesa STK & Reconciliation
        CI[CaseInvoice] -->|Simulate STK| PR[PaymentReconciliationService]
        PR -->|Webhook Callback :9090| DB
        PR -->|Generate Electronic Receipt| UI[Registry & Case Details UI]
    end

    subgraph Standardized Cause Lists
        DB -->|Query Case Advocates| RV[ReportsView]
        RV -->|Export Standardized Layout| HTML[Printable HTML Cause List]
        RV -->|Email Broadcast| SMTP[Judiciary SMTP Simulator]
    end
```

### 1. Database Model (`case_invoice`)
- We defined the SQL schema for `case_invoice` inside `DatabaseManager.java`.
- Created the domain model class `CaseInvoice.java` and its repository access class `CaseInvoiceDao.java`.
- Seeded initial dummy invoices for direct clerk testing during database setup.

### 2. M-Pesa Automated Payment Reconciliation
- Built `PaymentReconciliationService.java` which runs an embedded HTTP server on port `9090`.
- The webhook listens for incoming Safaricom STK Push callback JSONs.
- It parses callback results: if successful, it maps the `CheckoutRequestID` to the invoice, changes the status to **"Paid"**, generates a unique receipt number (`JUD-REC-2026-XXXXXX`), and issues a real-time system notification and UI refresh.
- Implemented a simulated STK push progress dialog with visual spinners mimicking Daraja API handset deliveries.

### 3. eCitizen & Uadilifu Interoperability (Case Import)
- Implemented `ECitizenImportService.java` returning full case filing structures for preset application IDs (`EC-2026-8902`, `EC-2026-4412`, `UAD-2026-1052`).
- Structured case registration previews: displays claimant, accused, and advocate credentials (including verified LSK ID badges).
- Automated database imports: clicking "File Case" inserts the court case, maps case participants, links advocate profiles, and auto-assesses court fees creating an unpaid invoice.

### 4. Interactive User Interface
- **Registry Portal**: We created the side-navigation dashboard `RegistryPortalView.java` to house eCitizen imports and M-Pesa billing tables.
- **Fees & Payments Details**: Added a dynamic fee monitoring panel to `CaseDetailView.java` enabling clerks to check individual case accounts, trigger STK payments, and view/print official electronic receipts.
- **Cause List Advocation**: Integrated advocate details in `ReportsView.java` so they render under "Representation" in printed cause lists, and added a mock SMTP broadcast tool to email court lists to counselors.

---

## 🔍 Verification Steps

### 1. Run & Load View
1. Run the application (`npm run dev` or launch the jar).
2. Go to the new **Registry Portal** item in the sidebar.

### 2. Pull eCitizen filings
1. Select the `EC-2026-8902` preset from the dropdown and click **Pull Data Structure**.
2. Inspect the preview card: verify that parties (Mombasa Maize Millers and Alpha Logistics) and their advocates (Kamau Kuria LSK ID and Jane Mwangi LSK ID) are populated.
3. Click **Register & File Case in System**. This registers the case and creates an invoice of KES 1,500.00.

### 3. Reconcile Payments (M-Pesa STK push)
1. Navigate to the **Fee Payments & Reconciliation** tab.
2. Find the unpaid `INV-2026-...` generated for the case you just registered.
3. Click **Simulate STK**.
4. A popup will simulate delivering the request and waiting for handset PIN entry.
5. In 3 seconds, see the status update to **PAID** in real-time, generating a unique electronic receipt.
6. Click **View Receipt** to view the printable electronic receipt containing gold & green borders and the Judiciary header.

### 4. Automated Cause List & Emailing
1. Go to **Reports** -> **Weekly Cause List**.
2. Select a day where the new case is listed. Verify that the case contains the advocate details under the parties name in the preview.
3. Click **Email to Advocates**. Verify the simulated email broadcast sends correctly to the counselors.

---

## 🐛 Bug Fix: Stuck M-Pesa STK Dialog
We resolved the issue where the progress modal became stuck on *"Awaiting customer PIN on handset..."* even though the transaction successfully completed in the background:
- **Root Cause**: JavaFX `Dialog` requires at least one `ButtonType` to be added to its `DialogPane` to support programmatic close events correctly. Because no button type was added to the spinner dialog, the system was unable to close the modal programmatically upon transaction completion.
- **Resolution**: Added a hidden `ButtonType` to the progress dialogs in both `RegistryPortalView.java` and `CaseDetailView.java`. The button is visually hidden so clerks only see the loading spinner, but it enables programmatic closure immediately upon receiving the callback notification.
