package com.courttrack.dao;

import com.courttrack.db.DatabaseManager;
import com.courttrack.model.CaseAnnotation;
import com.courttrack.sync.CourtContext;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

public class AnnotationDao {
    private static final Logger LOGGER = Logger.getLogger(AnnotationDao.class.getName());
    private final DatabaseManager db = DatabaseManager.getInstance();

    private String currentUserId() {
        return CourtContext.getInstance().getUserId();
    }

    private String currentUsername() {
        String email = CourtContext.getInstance().getUserEmail();
        return email != null ? email : "system";
    }

    public List<CaseAnnotation> getAnnotationsForDocument(String documentId) {
        List<CaseAnnotation> list = new ArrayList<>();
        String sql = "SELECT * FROM case_annotation WHERE document_id = ? ORDER BY created_at ASC";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, documentId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                CaseAnnotation ann = new CaseAnnotation(rs.getString("annotation_id"));
                ann.setDocumentId(rs.getString("document_id"));
                ann.setStartChar(rs.getInt("start_char"));
                ann.setEndChar(rs.getInt("end_char"));
                ann.setHighlightedText(rs.getString("highlighted_text"));
                ann.setNoteText(rs.getString("note_text"));
                ann.setColor(rs.getString("color"));
                ann.setLegalPoint(rs.getString("legal_point"));
                
                Timestamp ts = rs.getTimestamp("created_at");
                if (ts != null) {
                    ann.setCreatedAt(ts.toLocalDateTime());
                }
                ann.setCreatedBy(rs.getString("created_by"));
                list.add(ann);
            }
        } catch (SQLException e) {
            LOGGER.severe("Error loading annotations: " + e.getMessage());
        }
        return list;
    }

    public void insertAnnotation(CaseAnnotation ann) {
        String sql = """
            INSERT INTO case_annotation (annotation_id, document_id, start_char, end_char, 
                highlighted_text, note_text, color, legal_point, created_by, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
        """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ann.getAnnotationId());
            ps.setString(2, ann.getDocumentId());
            ps.setInt(3, ann.getStartChar());
            ps.setInt(4, ann.getEndChar());
            ps.setString(5, ann.getHighlightedText());
            ps.setString(6, ann.getNoteText());
            ps.setString(7, ann.getColor());
            ps.setString(8, ann.getLegalPoint());
            ps.setString(9, currentUsername());
            ps.executeUpdate();
        } catch (SQLException e) {
            LOGGER.severe("Error inserting annotation: " + e.getMessage());
        }
    }

    public void updateAnnotation(CaseAnnotation ann) {
        String sql = """
            UPDATE case_annotation 
            SET note_text = ?, color = ?, legal_point = ? 
            WHERE annotation_id = ?
        """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ann.getNoteText());
            ps.setString(2, ann.getColor());
            ps.setString(3, ann.getLegalPoint());
            ps.setString(4, ann.getAnnotationId());
            ps.executeUpdate();
        } catch (SQLException e) {
            LOGGER.severe("Error updating annotation: " + e.getMessage());
        }
    }

    public void deleteAnnotation(String annotationId) {
        String sql = "DELETE FROM case_annotation WHERE annotation_id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, annotationId);
            ps.executeUpdate();
        } catch (SQLException e) {
            LOGGER.severe("Error deleting annotation: " + e.getMessage());
        }
    }
}
