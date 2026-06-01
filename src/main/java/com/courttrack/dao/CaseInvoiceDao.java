package com.courttrack.dao;

import com.courttrack.db.DatabaseManager;
import com.courttrack.model.CaseInvoice;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

public class CaseInvoiceDao {
    private static final Logger LOGGER = Logger.getLogger(CaseInvoiceDao.class.getName());
    private final DatabaseManager db = DatabaseManager.getInstance();

    public List<CaseInvoice> findAll() {
        List<CaseInvoice> list = new ArrayList<>();
        String sql = "SELECT * FROM case_invoice ORDER BY created_at DESC";
        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            LOGGER.severe("Database error in CaseInvoiceDao.findAll: " + e.getMessage());
        }
        return list;
    }

    public List<CaseInvoice> findByCaseId(String caseId) {
        List<CaseInvoice> list = new ArrayList<>();
        String sql = "SELECT * FROM case_invoice WHERE case_id = ? ORDER BY created_at DESC";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, caseId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            LOGGER.severe("Database error in CaseInvoiceDao.findByCaseId: " + e.getMessage());
        }
        return list;
    }

    public CaseInvoice findById(String invoiceId) {
        String sql = "SELECT * FROM case_invoice WHERE invoice_id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, invoiceId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return mapRow(rs);
            }
        } catch (SQLException e) {
            LOGGER.severe("Database error in CaseInvoiceDao.findById: " + e.getMessage());
        }
        return null;
    }

    public CaseInvoice findByCheckoutId(String mpesaCheckoutId) {
        String sql = "SELECT * FROM case_invoice WHERE mpesa_checkout_id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mpesaCheckoutId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return mapRow(rs);
            }
        } catch (SQLException e) {
            LOGGER.severe("Database error in CaseInvoiceDao.findByCheckoutId: " + e.getMessage());
        }
        return null;
    }

    public void insert(CaseInvoice invoice) {
        String sql = """
            INSERT INTO case_invoice (invoice_id, case_id, invoice_number, amount, description, 
                                     payer_name, payer_phone, status, mpesa_checkout_id, 
                                     mpesa_receipt_number, receipt_number, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, invoice.getInvoiceId());
            ps.setString(2, invoice.getCaseId());
            ps.setString(3, invoice.getInvoiceNumber());
            ps.setDouble(4, invoice.getAmount());
            ps.setString(5, invoice.getDescription());
            ps.setString(6, invoice.getPayerName());
            ps.setString(7, invoice.getPayerPhone());
            ps.setString(8, invoice.getStatus());
            ps.setString(9, invoice.getMpesaCheckoutId());
            ps.setString(10, invoice.getMpesaReceiptNumber());
            ps.setString(11, invoice.getReceiptNumber());
            ps.setTimestamp(12, Timestamp.valueOf(invoice.getCreatedAt()));
            ps.setTimestamp(13, Timestamp.valueOf(invoice.getUpdatedAt()));
            ps.executeUpdate();
        } catch (SQLException e) {
            LOGGER.severe("Database error in CaseInvoiceDao.insert: " + e.getMessage());
        }
    }

    public void update(CaseInvoice invoice) {
        String sql = """
            UPDATE case_invoice SET case_id = ?, invoice_number = ?, amount = ?, description = ?, 
                                    payer_name = ?, payer_phone = ?, status = ?, mpesa_checkout_id = ?, 
                                    mpesa_receipt_number = ?, receipt_number = ?, updated_at = ?
            WHERE invoice_id = ?
        """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, invoice.getCaseId());
            ps.setString(2, invoice.getInvoiceNumber());
            ps.setDouble(3, invoice.getAmount());
            ps.setString(4, invoice.getDescription());
            ps.setString(5, invoice.getPayerName());
            ps.setString(6, invoice.getPayerPhone());
            ps.setString(7, invoice.getStatus());
            ps.setString(8, invoice.getMpesaCheckoutId());
            ps.setString(9, invoice.getMpesaReceiptNumber());
            ps.setString(10, invoice.getReceiptNumber());
            ps.setTimestamp(11, Timestamp.valueOf(LocalDateTime.now()));
            ps.setString(12, invoice.getInvoiceId());
            ps.executeUpdate();
        } catch (SQLException e) {
            LOGGER.severe("Database error in CaseInvoiceDao.update: " + e.getMessage());
        }
    }

    public void markAsPaid(String invoiceId, String mpesaReceiptNumber, String receiptNumber) {
        String sql = """
            UPDATE case_invoice SET status = 'Paid', mpesa_receipt_number = ?, receipt_number = ?, updated_at = ?
            WHERE invoice_id = ?
        """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mpesaReceiptNumber);
            ps.setString(2, receiptNumber);
            ps.setTimestamp(3, java.sql.Timestamp.valueOf(LocalDateTime.now()));
            ps.setString(4, invoiceId);
            ps.executeUpdate();
        } catch (SQLException e) {
            LOGGER.severe("Database error in CaseInvoiceDao.markAsPaid: " + e.getMessage());
        }
    }

    private CaseInvoice mapRow(ResultSet rs) throws SQLException {
        CaseInvoice inv = new CaseInvoice();
        inv.setInvoiceId(rs.getString("invoice_id"));
        inv.setCaseId(rs.getString("case_id"));
        inv.setInvoiceNumber(rs.getString("invoice_number"));
        inv.setAmount(rs.getDouble("amount"));
        inv.setDescription(rs.getString("description"));
        inv.setPayerName(rs.getString("payer_name"));
        inv.setPayerPhone(rs.getString("payer_phone"));
        inv.setStatus(rs.getString("status"));
        inv.setMpesaCheckoutId(rs.getString("mpesa_checkout_id"));
        inv.setMpesaReceiptNumber(rs.getString("mpesa_receipt_number"));
        inv.setReceiptNumber(rs.getString("receipt_number"));
        
        Timestamp createTs = rs.getTimestamp("created_at");
        if (createTs != null) {
            inv.setCreatedAt(createTs.toLocalDateTime());
        }
        Timestamp updateTs = rs.getTimestamp("updated_at");
        if (updateTs != null) {
            inv.setUpdatedAt(updateTs.toLocalDateTime());
        }
        return inv;
    }
}
