package com.courttrack.model;

import java.time.LocalDateTime;
import java.util.UUID;

public class CaseAnnotation {
    private String annotationId;
    private String documentId;
    private int startChar;
    private int endChar;
    private String highlightedText;
    private String noteText;
    private String color; // e.g. "Yellow", "Green", "Pink", "Blue"
    private String legalPoint; // e.g. "Precedent", "Evidence", "Fact Dispute", "Jurisdiction", "Other"
    private LocalDateTime createdAt;
    private String createdBy;

    public CaseAnnotation() {
        this.annotationId = UUID.randomUUID().toString();
        this.createdAt = LocalDateTime.now();
    }

    public CaseAnnotation(String annotationId) {
        this.annotationId = annotationId;
    }

    public String getAnnotationId() {
        return annotationId;
    }

    public void setAnnotationId(String annotationId) {
        this.annotationId = annotationId;
    }

    public String getDocumentId() {
        return documentId;
    }

    public void setDocumentId(String documentId) {
        this.documentId = documentId;
    }

    public int getStartChar() {
        return startChar;
    }

    public void setStartChar(int startChar) {
        this.startChar = startChar;
    }

    public int getEndChar() {
        return endChar;
    }

    public void setEndChar(int endChar) {
        this.endChar = endChar;
    }

    public String getHighlightedText() {
        return highlightedText;
    }

    public void setHighlightedText(String highlightedText) {
        this.highlightedText = highlightedText;
    }

    public String getNoteText() {
        return noteText;
    }

    public void setNoteText(String noteText) {
        this.noteText = noteText;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public String getLegalPoint() {
        return legalPoint;
    }

    public void setLegalPoint(String legalPoint) {
        this.legalPoint = legalPoint;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }
}
