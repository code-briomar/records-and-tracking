package com.courttrack.model;

import java.time.LocalDateTime;
import java.util.UUID;

public class CaseInvoice {
    private String invoiceId;
    private String caseId;
    private String invoiceNumber;
    private double amount;
    private String description;
    private String payerName;
    private String payerPhone;
    private String status; // "Unpaid", "Paid"
    private String mpesaCheckoutId;
    private String mpesaReceiptNumber;
    private String receiptNumber;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public CaseInvoice() {
        this.invoiceId = UUID.randomUUID().toString();
        this.status = "Unpaid";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public String getInvoiceId() { return invoiceId; }
    public void setInvoiceId(String invoiceId) { this.invoiceId = invoiceId; }

    public String getCaseId() { return caseId; }
    public void setCaseId(String caseId) { this.caseId = caseId; }

    public String getInvoiceNumber() { return invoiceNumber; }
    public void setInvoiceNumber(String invoiceNumber) { this.invoiceNumber = invoiceNumber; }

    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getPayerName() { return payerName; }
    public void setPayerName(String payerName) { this.payerName = payerName; }

    public String getPayerPhone() { return payerPhone; }
    public void setPayerPhone(String payerPhone) { this.payerPhone = payerPhone; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getMpesaCheckoutId() { return mpesaCheckoutId; }
    public void setMpesaCheckoutId(String mpesaCheckoutId) { this.mpesaCheckoutId = mpesaCheckoutId; }

    public String getMpesaReceiptNumber() { return mpesaReceiptNumber; }
    public void setMpesaReceiptNumber(String mpesaReceiptNumber) { this.mpesaReceiptNumber = mpesaReceiptNumber; }

    public String getReceiptNumber() { return receiptNumber; }
    public void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
