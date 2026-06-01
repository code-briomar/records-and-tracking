package com.courttrack.ui;

import com.courttrack.model.CourtCase;
import com.courttrack.model.Charge;
import com.courttrack.model.CaseStageHistory;
import com.courttrack.dao.CaseStageHistoryDao;
import com.courttrack.repository.CaseRepository;
import com.courttrack.util.DialogUtil;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * A dialog that generates standard legal templates based on case records
 * and allows judges to edit, copy, and export drafts to MS Word or PDF/HTML.
 */
public class DraftingShortcutsDialog extends Dialog<ButtonType> {
    private static final Logger LOGGER = Logger.getLogger(DraftingShortcutsDialog.class.getName());
    private final CourtCase courtCase;
    private final CaseRepository caseRepo = CaseRepository.getInstance();
    private final CaseStageHistoryDao stageHistoryDao = new CaseStageHistoryDao();
    private final ThemeManager tm = ThemeManager.getInstance();

    private List<Charge> caseCharges = new ArrayList<>();
    private List<CaseStageHistory> caseHistory = new ArrayList<>();

    // Controls
    private final ComboBox<String> templateCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Ruling", "Judgment", "Court Order", "Directions"
    ));

    private final CheckBox headerCheck = new CheckBox("Include Legal Header");
    private final CheckBox citationCheck = new CheckBox("Include Official Citation");
    private final CheckBox summaryCheck = new CheckBox("Include Historical Summary");
    private final CheckBox chargesCheck = new CheckBox("Include Charges & Pleas");
    private final CheckBox evidenceCheck = new CheckBox("Include Evidence & Witnesses");
    private final CheckBox signaturesCheck = new CheckBox("Include Signature Lines");

    private final TextField subjectField = new TextField();
    private final TextField titleField = new TextField();
    private final TextField citationField = new TextField();

    private final TextArea previewArea = new TextArea();

    private boolean isGenerating = false;

    public DraftingShortcutsDialog(CourtCase courtCase) {
        this.courtCase = courtCase;
        
        setTitle("Drafting Shortcuts & Ruling Templates");
        setHeaderText(null);
        setResizable(true);
        initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(this);

        // Fetch case details asynchronously and regenerate text
        loadCaseData();

        // Build UI Components
        Node mainContent = buildLayout();
        getDialogPane().setContent(mainContent);

        // Dialog buttons
        getDialogPane().getButtonTypes().addAll(ButtonType.CLOSE);
        
        // Add styling chrome on shown
        setOnShown(ev -> {
            Node buttonBar = getDialogPane().lookup(".button-bar");
            if (buttonBar != null) {
                String btnBg  = tm.isDark() ? "#1c1c1c" : "#f0f0f0";
                String btnBrd = tm.isDark() ? "#333333" : "#d0d0d0";
                buttonBar.setStyle(String.format(
                        "-fx-background-color: %s; -fx-border-color: %s transparent transparent transparent;" +
                        "-fx-border-width: 1 0 0 0; -fx-padding: 10 16;", btnBg, btnBrd));
            }
        });

        Stage stage = (Stage) getDialogPane().getScene().getWindow();
        stage.setMinWidth(920);
        stage.setMinHeight(650);
        stage.setWidth(1000);
        stage.setHeight(700);

        // Initial generation
        regeneratePreview();
    }

    private void loadCaseData() {
        // Query SQLite synchronously or in background. It is safe and fast locally.
        try {
            this.caseHistory = stageHistoryDao.findByCaseId(courtCase.getCaseId());
        } catch (Exception e) {
            LOGGER.severe("Failed to load stage history: " + e.getMessage());
        }

        caseRepo.getCharges(courtCase.getCaseId(), charges -> {
            Platform.runLater(() -> {
                this.caseCharges = charges;
                regeneratePreview();
            });
        });
    }

    private Node buildLayout() {
        String bg = tm.isDark() ? "#161616" : "#f4f4f4";
        String cardBg = tm.isDark() ? "#1e1e1e" : "#ffffff";
        String border = tm.isDark() ? "#333333" : "#e5e5e5";

        // Left Panel - Options VBox
        VBox leftPanel = new VBox(14);
        leftPanel.setPrefWidth(300);
        leftPanel.setMinWidth(280);
        leftPanel.setMaxWidth(340);
        leftPanel.setPadding(new Insets(16));
        leftPanel.setStyle(String.format(
                "-fx-background-color: %s; -fx-border-color: %s; -fx-border-width: 0 1 0 0;",
                cardBg, border
        ));

        // Header Title
        Label configTitle = new Label("TEMPLATE CONFIGURATION");
        configTitle.setFont(Font.font("System", FontWeight.BOLD, 12));
        configTitle.setStyle("-fx-text-fill: " + (tm.isDark() ? "#8a8a8a" : "#5a5a5a") + ";");

        // Template Dropdown
        VBox templateBox = new VBox(4);
        Label templateLabel = new Label("Template Type");
        templateLabel.setFont(Font.font("System", FontWeight.SEMI_BOLD, 12));
        templateCombo.setMaxWidth(Double.MAX_VALUE);
        templateCombo.setValue("Ruling");
        templateCombo.setOnAction(e -> regeneratePreview());
        templateBox.getChildren().addAll(templateLabel, templateCombo);

        // Checkboxes Section
        VBox checkContainer = new VBox(8);
        checkContainer.setPadding(new Insets(6, 0, 6, 0));
        
        headerCheck.setSelected(true);
        citationCheck.setSelected(true);
        summaryCheck.setSelected(true);
        chargesCheck.setSelected(true);
        evidenceCheck.setSelected(true);
        signaturesCheck.setSelected(true);

        List<CheckBox> checkBoxes = List.of(headerCheck, citationCheck, summaryCheck, chargesCheck, evidenceCheck, signaturesCheck);
        for (CheckBox cb : checkBoxes) {
            cb.setStyle("-fx-font-size: 12px;");
            cb.setOnAction(e -> regeneratePreview());
            checkContainer.getChildren().add(cb);
        }

        // Custom inputs VBox
        VBox fieldsBox = new VBox(10);
        
        subjectField.setPromptText("e.g. Application for Bail");
        subjectField.textProperty().addListener((obs, old, nv) -> regeneratePreview());
        VBox subjectBox = new VBox(4, new Label("Subject / Nature of Application"), subjectField);

        titleField.setPromptText("e.g. Hon. Judge");
        titleField.setText(courtCase.getCaseCategory() != null && courtCase.getCaseCategory().equalsIgnoreCase("Civil") ? "Hon. Judge" : "Hon. Magistrate");
        titleField.textProperty().addListener((obs, old, nv) -> regeneratePreview());
        VBox titleBox = new VBox(4, new Label("Presiding Officer Title"), titleField);

        citationField.setPromptText("Default auto-generated");
        citationField.textProperty().addListener((obs, old, nv) -> regeneratePreview());
        VBox citationBox = new VBox(4, new Label("Custom Case Citation"), citationField);

        // Style helper label font
        for (var node : List.of(subjectBox, titleBox, citationBox)) {
            Label l = (Label) node.getChildren().get(0);
            l.setFont(Font.font("System", FontWeight.SEMI_BOLD, 11));
            l.setStyle("-fx-text-fill: " + (tm.isDark() ? "#aaaaaa" : "#666666") + ";");
        }

        fieldsBox.getChildren().addAll(subjectBox, titleBox, citationBox);

        leftPanel.getChildren().addAll(
                configTitle,
                new Separator(),
                templateBox,
                new Separator(),
                checkContainer,
                new Separator(),
                fieldsBox
        );

        // Right Panel - Preview VBox
        VBox rightPanel = new VBox(10);
        rightPanel.setPadding(new Insets(16));
        HBox.setHgrow(rightPanel, Priority.ALWAYS);

        // Preview Label & Info Row
        HBox rightHeader = new HBox(8);
        rightHeader.setAlignment(Pos.CENTER_LEFT);
        
        Label previewLabel = new Label("DRAFT DOCUMENT PREVIEW");
        previewLabel.setFont(Font.font("System", FontWeight.BOLD, 12));
        previewLabel.setStyle("-fx-text-fill: " + (tm.isDark() ? "#8a8a8a" : "#5a5a5a") + ";");
        
        Region rightSpacer = new Region();
        HBox.setHgrow(rightSpacer, Priority.ALWAYS);

        Label editableLabel = new Label("Editable Text Area — edits will be exported");
        editableLabel.setFont(Font.font("System", 11));
        editableLabel.getStyleClass().add("text-muted");

        rightHeader.getChildren().addAll(previewLabel, rightSpacer, editableLabel);

        // Styled Text Area
        previewArea.setWrapText(true);
        previewArea.setStyle("""
            -fx-font-family: 'Consolas', 'Courier New', monospace;
            -fx-font-size: 13px;
            -fx-control-inner-background: %s;
        """.formatted(tm.isDark() ? "#111111" : "#ffffff"));
        VBox.setVgrow(previewArea, Priority.ALWAYS);

        // Action Buttons HBox
        HBox actionsRow = new HBox(12);
        actionsRow.setAlignment(Pos.CENTER_LEFT);
        actionsRow.setPadding(new Insets(6, 0, 0, 0));

        Button copyBtn = new Button("Copy to Clipboard");
        FontIcon copyIcon = new FontIcon(Feather.COPY);
        copyIcon.setIconSize(14);
        copyBtn.setGraphic(copyIcon);
        copyBtn.setOnAction(e -> copyToClipboard());
        copyBtn.setStyle("-fx-padding: 8 16; -fx-cursor: hand;");

        Button wordBtn = new Button("Open in Word");
        FontIcon wordIcon = new FontIcon(Feather.FILE_TEXT);
        wordIcon.setIconSize(14);
        wordIcon.setIconColor(Color.web(tm.accentBlue()));
        wordBtn.setGraphic(wordIcon);
        wordBtn.setOnAction(e -> openInWord());
        wordBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 8 16;
            -fx-cursor: hand;
            -fx-font-weight: bold;
        """, tm.accentBlue(), tm.accentBlue()));

        Button pdfBtn = new Button("Export PDF (Browser Print)");
        FontIcon pdfIcon = new FontIcon(Feather.PRINTER);
        pdfIcon.setIconSize(14);
        pdfIcon.setIconColor(Color.web(tm.accentGreen()));
        pdfBtn.setGraphic(pdfIcon);
        pdfBtn.setOnAction(e -> exportToPdf());
        pdfBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 8 16;
            -fx-cursor: hand;
            -fx-font-weight: bold;
        """, tm.accentGreen(), tm.accentGreen()));

        actionsRow.getChildren().addAll(copyBtn, wordBtn, pdfBtn);

        rightPanel.getChildren().addAll(rightHeader, previewArea, actionsRow);

        // Split Root
        HBox rootLayout = new HBox(0, leftPanel, rightPanel);
        rootLayout.setStyle("-fx-background-color: " + bg + ";");
        return rootLayout;
    }

    private void regeneratePreview() {
        if (isGenerating) return;
        isGenerating = true;

        String templateType = templateCombo.getValue();
        if (templateType == null) templateType = "Ruling";

        StringBuilder sb = new StringBuilder();

        // 1. LEGAL HEADER
        if (headerCheck.isSelected()) {
            sb.append("                               REPUBLIC OF KENYA\n");
            String courtName = courtCase.getCourtName();
            if (courtName == null || courtName.isBlank()) courtName = "KILUNGU LAW COURTS";
            sb.append("                 IN THE ").append(courtName.toUpperCase()).append("\n");

            String cat = courtCase.getCaseCategory();
            if (cat == null) cat = "Criminal";
            String caseNum = courtCase.getCaseNumber();
            if (caseNum == null || caseNum.isBlank()) caseNum = "[CASE NUMBER]";

            int year = courtCase.getFilingDate() != null ? courtCase.getFilingDate().getYear() : LocalDate.now().getYear();
            sb.append("                   ").append(cat.toUpperCase()).append(" CASE NO. ").append(caseNum).append(" OF ").append(year).append("\n\n");

            // Parties
            String complainant = courtCase.getComplainantName();
            if (complainant == null || complainant.isBlank()) {
                complainant = "REPUBLIC";
            }
            String accused = courtCase.getAccusedName();
            if (accused == null || accused.isBlank()) {
                accused = "ACCUSED";
            }

            sb.append("BETWEEN\n");
            sb.append(complainant.toUpperCase()).append(" ............................ COMPLAINANT/PLAINTIFF\n\n");
            sb.append("AND\n");
            sb.append(accused.toUpperCase()).append(" ............................ ACCUSED/DEFENDANT\n\n");

            sb.append("--------------------------------------------------------------------------------\n");
            sb.append("                                   ").append(templateType.toUpperCase()).append("\n");
            sb.append("--------------------------------------------------------------------------------\n\n");
        } else {
            sb.append("=== ").append(templateType.toUpperCase()).append(" ===\n\n");
        }

        // Subject / In the matter of
        String subject = subjectField.getText().trim();
        if (!subject.isEmpty()) {
            sb.append("IN THE MATTER OF: ").append(subject.toUpperCase()).append("\n\n");
        }

        // 2. CITATION
        if (citationCheck.isSelected()) {
            String citation = citationField.getText().trim();
            if (citation.isEmpty()) {
                String complainant = courtCase.getComplainantName();
                if (complainant == null || complainant.isBlank()) complainant = "Republic";
                String accused = courtCase.getAccusedName();
                if (accused == null || accused.isBlank()) accused = "Omondi";
                int year = courtCase.getFilingDate() != null ? courtCase.getFilingDate().getYear() : LocalDate.now().getYear();
                citation = complainant + " v. " + accused + " [" + year + "] eKLR";
            }
            sb.append("Case Citation: ").append(citation).append("\n\n");
        }

        // 3. HISTORICAL CASE SUMMARY
        if (summaryCheck.isSelected()) {
            sb.append("I. HISTORICAL CASE SUMMARY & PROCEDURAL HISTORY\n");
            sb.append("-------------------------------------------------\n");
            String filingDateStr = courtCase.getFilingDate() != null 
                    ? courtCase.getFilingDate().format(DateTimeFormatter.ofPattern("dd MMMM yyyy")) 
                    : "an unknown date";
            sb.append("This case was commenced by filing on ").append(filingDateStr).append(". ");

            String officerTitle = titleField.getText().trim();
            if (officerTitle.isEmpty()) officerTitle = "Hon. Judge / Magistrate";
            String judgeName = courtCase.getJudgeName();
            if (judgeName == null || judgeName.isBlank()) judgeName = "Presiding Officer";

            sb.append("The matter is currently placed before ").append(officerTitle).append(" ").append(judgeName);

            String assistant = courtCase.getCourtAssistant();
            if (assistant != null && !assistant.isBlank()) {
                sb.append(" with the administrative assistance of Court Assistant ").append(assistant);
            }
            sb.append(".\n\n");

            if (!caseHistory.isEmpty()) {
                sb.append("The procedural history and stage transitions of the case are recorded as follows:\n");
                for (CaseStageHistory hist : caseHistory) {
                    String dateStr = hist.getChangedAt() != null 
                            ? hist.getChangedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"))
                            : "N/A";
                    String fromSt = hist.getFromStatus() != null ? hist.getFromStatus() : "Registry";
                    String toSt = hist.getToStatus() != null ? hist.getToStatus() : "Unknown";
                    sb.append("  • [").append(dateStr).append("] Transition from ").append(fromSt).append(" to ").append(toSt);
                    if (hist.getNotes() != null && !hist.getNotes().isBlank()) {
                        sb.append(" - ").append(hist.getNotes().trim());
                    }
                    sb.append("\n");
                }
                sb.append("\n");
            } else {
                sb.append("No official stage transition logs have been recorded in the system for this case.\n\n");
            }
        }

        // 4. CHARGES & PLEAS
        if (chargesCheck.isSelected()) {
            sb.append("II. CHARGES AND PLEAS\n");
            sb.append("---------------------\n");
            String accused = courtCase.getAccusedName();
            if (accused == null || accused.isBlank()) accused = "The Accused";

            sb.append("The Accused, ").append(accused).append(", stands charged before this Court with the following offense(s):\n");

            if (caseCharges != null && !caseCharges.isEmpty()) {
                for (int i = 0; i < caseCharges.size(); i++) {
                    Charge ch = caseCharges.get(i);
                    sb.append("  Charge ").append(i + 1).append(":\n");
                    sb.append("    • Offense Code / Section: ").append(ch.getOffenseCode() != null ? ch.getOffenseCode() : "N/A").append("\n");
                    sb.append("    • Particulars of Offense: ").append(ch.getParticulars() != null ? ch.getParticulars() : "N/A").append("\n");
                    sb.append("    • Plea Entered: ").append(ch.getPlea() != null ? ch.getPlea() : "N/A").append("\n");
                    if (ch.getVerdict() != null && !ch.getVerdict().isBlank()) {
                        sb.append("    • Verdict: ").append(ch.getVerdict()).append("\n");
                    }
                }
            } else {
                sb.append("  Charge 1:\n");
                sb.append("    • Offense Code / Section: ").append(courtCase.getApplicableLaw() != null ? courtCase.getApplicableLaw() : "N/A").append("\n");
                sb.append("    • Particulars of Offense: ").append(courtCase.getChargeParticulars() != null ? courtCase.getChargeParticulars() : "N/A").append("\n");
                sb.append("    • Plea Entered: ").append(courtCase.getChargePlea() != null ? courtCase.getChargePlea() : "N/A").append("\n");
                if (courtCase.getChargeVerdict() != null && !courtCase.getChargeVerdict().isBlank()) {
                    sb.append("    • Verdict: ").append(courtCase.getChargeVerdict()).append("\n");
                }
            }
            sb.append("\n");
        }

        // 5. EVIDENCE & WITNESSES
        if (evidenceCheck.isSelected()) {
            sb.append("III. EVIDENCE AND WITNESS SUMMARY\n");
            sb.append("---------------------------------\n");

            sb.append("Prosecution Witnesses:\n");
            String pWitnesses = courtCase.getProsecutionWitnesses();
            if (pWitnesses != null && !pWitnesses.isBlank()) {
                sb.append("  ").append(pWitnesses.trim()).append("\n");
            } else {
                sb.append("  [No prosecution witnesses listed]\n");
            }
            sb.append("\n");

            sb.append("Defense Witnesses:\n");
            String dWitnesses = courtCase.getDefenseWitnesses();
            if (dWitnesses != null && !dWitnesses.isBlank()) {
                sb.append("  ").append(dWitnesses.trim()).append("\n");
            } else {
                sb.append("  [No defense witnesses listed]\n");
            }
            sb.append("\n");

            sb.append("Summary of Evidence & Exhibits:\n");
            String evidence = courtCase.getEvidenceSummary();
            if (evidence != null && !evidence.isBlank()) {
                sb.append("  ").append(evidence.trim()).append("\n");
            } else {
                sb.append("  [No key evidence summary listed]\n");
            }
            sb.append("\n");
        }

        // 6. ANALYSIS & DETERMINATION
        sb.append("IV. ANALYSIS AND DETERMINATION\n");
        sb.append("-----------------------------\n");
        sb.append("[State the issues for determination, evaluate the evidence, apply the applicable law, and make findings on each issue.]\n\n\n");

        sb.append("V. DECISION AND ORDER\n");
        sb.append("---------------------\n");
        sb.append("[Insert final orders or judgment here.]\n\n\n");

        // 7. SIGNATURES
        if (signaturesCheck.isSelected()) {
            String courtName = courtCase.getCourtName();
            if (courtName == null || courtName.isBlank()) courtName = "KILUNGU LAW COURTS";

            sb.append("DATED and DELIVERED at ").append(courtName.toUpperCase()).append(" this _____ day of ________________, 20___. \n\n\n");

            String officerTitle = titleField.getText().trim();
            if (officerTitle.isEmpty()) officerTitle = "Hon. Judge / Magistrate";
            String judgeName = courtCase.getJudgeName();
            if (judgeName == null || judgeName.isBlank()) judgeName = "Presiding Officer";

            sb.append("                                  ___________________________________\n");
            sb.append("                                  ").append(officerTitle.toUpperCase()).append(" ").append(judgeName.toUpperCase()).append("\n");
            sb.append("                                  THE JUDICIARY OF KENYA\n\n\n");

            sb.append("In the presence of:\n");
            String assistant = courtCase.getCourtAssistant();
            if (assistant == null || assistant.isBlank()) assistant = "____________________";
            sb.append("Court Assistant: ").append(assistant).append("\n");
            sb.append("For Plaintiff/Complainant: ____________________\n");
            sb.append("For Defendant/Accused: ____________________\n");
        }

        previewArea.setText(sb.toString());
        isGenerating = false;
    }

    private void copyToClipboard() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(previewArea.getText());
        clipboard.setContent(content);
        Toast.showSuccess("Draft copied to clipboard!");
    }

    private void openInWord() {
        String draftText = previewArea.getText();
        String html = convertTextToHtml(draftText);

        try {
            Path tempDir = Path.of(System.getProperty("user.home"), ".courttrack", "temp");
            Files.createDirectories(tempDir);
            String cleanNum = courtCase.getCaseNumber() != null ? courtCase.getCaseNumber().replace("/", "_") : "unlisted";
            String filename = "ruling-draft-" + cleanNum + ".doc";
            File tempFile = tempDir.resolve(filename).toFile();

            try (FileWriter writer = new FileWriter(tempFile)) {
                writer.write(html);
            }

            openFile(tempFile);
            Toast.showSuccess("Word document generated! Opening in Word...");
        } catch (IOException e) {
            LOGGER.severe("Failed to export Word document: " + e.getMessage());
            Toast.showError("Failed to export Word document.");
        }
    }

    private String convertTextToHtml(String text) {
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n<html>\n<head>\n");
        html.append("<meta charset='UTF-8'>\n");
        html.append("<title>Ruling Draft - ").append(courtCase.getCaseNumber()).append("</title>\n");
        html.append("<style>\n");
        html.append("  @page {\n");
        html.append("    margin: 1.0in;\n");
        html.append("  }\n");
        html.append("  body {\n");
        html.append("    font-family: 'Times New Roman', Times, Georgia, serif;\n");
        html.append("    font-size: 12pt;\n");
        html.append("    line-height: 1.5;\n");
        html.append("    color: #000000;\n");
        html.append("    margin: 0;\n");
        html.append("  }\n");
        html.append("  p {\n");
        html.append("    margin: 0 0 10pt 0;\n");
        html.append("    text-align: justify;\n");
        html.append("  }\n");
        html.append("  .center {\n");
        html.append("    text-align: center;\n");
        html.append("    font-weight: bold;\n");
        html.append("    margin-bottom: 6pt;\n");
        html.append("  }\n");
        html.append("  .header-section {\n");
        html.append("    font-size: 13pt;\n");
        html.append("    font-weight: bold;\n");
        html.append("    text-decoration: underline;\n");
        html.append("    margin-top: 20pt;\n");
        html.append("    margin-bottom: 10pt;\n");
        html.append("  }\n");
        html.append("  .bullet-item {\n");
        html.append("    margin-left: 0.5in;\n");
        html.append("    text-indent: -0.25in;\n");
        html.append("    margin-bottom: 6pt;\n");
        html.append("  }\n");
        html.append("  .indent-item {\n");
        html.append("    margin-left: 0.5in;\n");
        html.append("    margin-bottom: 6pt;\n");
        html.append("  }\n");
        html.append("</style>\n</head>\n<body>\n");

        String[] lines = text.split("\\r?\\n");
        List<String> currentSignatureBlock = new ArrayList<>();
        
        for (int i = 0; i < lines.length; i++) {
            String originalLine = lines[i];
            String trimmedLine = originalLine.trim();
            
            // Skip or replace ASCII divider lines
            if (trimmedLine.matches("^[-_=#\\s]+$") && trimmedLine.length() > 5) {
                flushSignatureBlock(html, currentSignatureBlock);
                html.append("  <hr style='border: none; border-top: 1px solid #000; margin: 12pt 0;' />\n");
                continue;
            }
            
            if (trimmedLine.isEmpty()) {
                flushSignatureBlock(html, currentSignatureBlock);
                html.append("  <p style='margin-bottom: 10pt;'>&nbsp;</p>\n");
                continue;
            }
            
            // Escape HTML characters
            String escapedLine = trimmedLine.replace("&", "&amp;")
                                            .replace("<", "&lt;")
                                            .replace(">", "&gt;");
            
            // Determine leading spaces to check formatting/indents
            int leadingSpaces = 0;
            for (int j = 0; j < originalLine.length(); j++) {
                if (originalLine.charAt(j) == ' ') {
                    leadingSpaces++;
                } else if (originalLine.charAt(j) == '\t') {
                    leadingSpaces += 4;
                } else {
                    break;
                }
            }
            
            // Check for centered text
            boolean isTitle = trimmedLine.equals("REPUBLIC OF KENYA") || 
                              trimmedLine.startsWith("IN THE ") || 
                              trimmedLine.startsWith("CIVIL CASE ") || 
                              trimmedLine.startsWith("CRIMINAL CASE ") || 
                              trimmedLine.startsWith("TRAFFIC CASE ") || 
                              trimmedLine.startsWith("SUCCESSION CASE ") || 
                              trimmedLine.startsWith("CHILDREN CASE ") || 
                              trimmedLine.equals("BETWEEN") || 
                              trimmedLine.equals("AND") || 
                              trimmedLine.equals("RULING") || 
                              trimmedLine.equals("JUDGMENT") || 
                              trimmedLine.equals("COURT ORDER") || 
                              trimmedLine.equals("DIRECTIONS") ||
                              trimmedLine.startsWith("IN THE MATTER OF");
            
            boolean isCentered = isTitle || (leadingSpaces >= 8 && leadingSpaces < 20 && trimmedLine.length() < 60);
            
            // Check signature block alignment
            boolean isSig = !isCentered && (leadingSpaces >= 20 || (signaturesCheck.isSelected() && 
                (trimmedLine.contains("Presiding Officer") || trimmedLine.contains("HON. ") || 
                 trimmedLine.contains("JUDICIARY OF KENYA") || trimmedLine.startsWith("____") || 
                 trimmedLine.contains("JUDGE") || trimmedLine.contains("MAGISTRATE")) && 
                leadingSpaces >= 10));
            
            if (isSig) {
                currentSignatureBlock.add(escapedLine);
            } else {
                // First flush any signature block
                flushSignatureBlock(html, currentSignatureBlock);
                
                // Now process the regular line
                if (isCentered) {
                    html.append("  <p class='center'>").append(escapedLine).append("</p>\n");
                } else if (trimmedLine.matches("^(I|II|III|IV|V|VI|VII|VIII|IX|X)\\.\\s+.*") || 
                           trimmedLine.equals("HISTORICAL CASE SUMMARY") ||
                           trimmedLine.equals("CHARGES AND PLEAS") ||
                           trimmedLine.equals("EVIDENCE AND WITNESS SUMMARY") ||
                           trimmedLine.equals("ANALYSIS AND DETERMINATION") ||
                           trimmedLine.equals("DECISION AND ORDER")) {
                    html.append("  <p class='header-section'>").append(escapedLine).append("</p>\n");
                } else if (trimmedLine.startsWith("•") || trimmedLine.startsWith("-") || trimmedLine.startsWith("*")) {
                    String cleanItem = trimmedLine.substring(1).trim();
                    html.append("  <p class='bullet-item'>&bull; ").append(cleanItem).append("</p>\n");
                } else if (leadingSpaces >= 4 && leadingSpaces < 20) {
                    html.append("  <p class='indent-item'>").append(escapedLine).append("</p>\n");
                } else {
                    html.append("  <p>").append(escapedLine).append("</p>\n");
                }
            }
        }
        
        // Flush any remaining signature block at the end
        flushSignatureBlock(html, currentSignatureBlock);
        
        html.append("</body>\n</html>\n");
        return html.toString();
    }

    private void flushSignatureBlock(StringBuilder html, List<String> lines) {
        if (lines.isEmpty()) return;
        
        html.append("<table border='0' cellpadding='0' cellspacing='0' style='width: 100%; border-collapse: collapse; margin-top: 12pt; margin-bottom: 12pt;'>\n");
        html.append("  <tr>\n");
        html.append("    <td style='width: 55%;'>&nbsp;</td>\n");
        html.append("    <td style='width: 45%; text-align: left; font-family: \"Times New Roman\", serif; font-size: 12pt; line-height: 1.5;'>\n");
        
        for (int i = 0; i < lines.size(); i++) {
            html.append("      ").append(lines.get(i));
            if (i < lines.size() - 1) {
                html.append("<br>\n");
            }
        }
        
        html.append("\n    </td>\n");
        html.append("  </tr>\n");
        html.append("</table>\n");
        
        lines.clear();
    }

    private void exportToPdf() {
        String draftText = previewArea.getText();
        String courtName = courtCase.getCourtName();
        if (courtName == null || courtName.isBlank()) {
            courtName = "Kilungu Law Courts";
        }

        String titleScope = templateCombo.getValue();
        if (titleScope == null) titleScope = "Ruling";

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n<html>\n<head>\n");
        html.append("<meta charset='UTF-8'>\n");
        html.append("<title>").append(titleScope).append(" - ").append(courtCase.getCaseNumber()).append("</title>\n");
        html.append("<style>\n");
        html.append("  body { font-family: 'Times New Roman', Times, Georgia, serif; color: #111; margin: 40px; line-height: 1.6; }\n");
        html.append("  .judiciary-header {\n");
        html.append("      display: flex;\n");
        html.append("      justify-content: space-between;\n");
        html.append("      align-items: center;\n");
        html.append("      margin-bottom: 5px;\n");
        html.append("      padding-bottom: 5px;\n");
        html.append("  }\n");
        html.append("  .logo-left {\n");
        html.append("      width: 75px;\n");
        html.append("      height: 75px;\n");
        html.append("      object-fit: contain;\n");
        html.append("  }\n");
        html.append("  .logo-right {\n");
        html.append("      width: 75px;\n");
        html.append("      height: 75px;\n");
        html.append("  }\n");
        html.append("  .header-center {\n");
        html.append("      text-align: center;\n");
        html.append("      flex: 1;\n");
        html.append("  }\n");
        html.append("  .republic-title {\n");
        html.append("      font-size: 11px;\n");
        html.append("      font-weight: bold;\n");
        html.append("      letter-spacing: 3px;\n");
        html.append("      color: #666;\n");
        html.append("      margin: 0;\n");
        html.append("      text-transform: uppercase;\n");
        html.append("  }\n");
        html.append("  .judiciary-title {\n");
        html.append("      font-family: 'Georgia', 'Times New Roman', serif;\n");
        html.append("      font-size: 26px;\n");
        html.append("      font-weight: bold;\n");
        html.append("      letter-spacing: 2px;\n");
        html.append("      color: #111;\n");
        html.append("      margin: 5px 0 0 0;\n");
        html.append("  }\n");
        html.append("  .judiciary-border {\n");
        html.append("      height: 6px;\n");
        html.append("      margin-bottom: 25px;\n");
        html.append("      display: flex;\n");
        html.append("      flex-direction: column;\n");
        html.append("  }\n");
        html.append("  .border-gold {\n");
        html.append("      height: 3px;\n");
        html.append("      background-color: #c9a227;\n");
        html.append("  }\n");
        html.append("  .border-green {\n");
        html.append("      height: 3px;\n");
        html.append("      background-color: #0a5c36;\n");
        html.append("  }\n");
        html.append("  .draft-body {\n");
        html.append("      white-space: pre-wrap;\n");
        html.append("      font-size: 12pt;\n");
        html.append("      line-height: 1.8;\n");
        html.append("      margin-top: 20px;\n");
        html.append("  }\n");
        html.append("  @media print {\n");
        html.append("    body { margin: 20px; }\n");
        html.append("    .no-print { display: none; }\n");
        html.append("  }\n");
        html.append("</style>\n</head>\n<body>\n");

        // Print helper bar
        html.append("<div class='no-print' style='background: #e8f4fd; border: 1px solid #b8d4e2; padding: 12px 20px; border-radius: 6px; margin-bottom: 25px; display: flex; justify-content: space-between; align-items: center;'>\n");
        html.append("  <span style='font-size: 13px; font-weight: bold; color: #1f6b8a;'>Print Preview Mode. Press Ctrl + P on your keyboard to print or save as PDF.</span>\n");
        html.append("  <button onclick='window.print()' style='background: #2eaadc; color: white; border: none; padding: 8px 16px; border-radius: 4px; font-weight: bold; cursor: pointer;'>Print / Export PDF</button>\n");
        html.append("</div>\n");

        // Official Branding Header
        html.append("<div class='judiciary-header'>\n");
        html.append("  <img src='https://upload.wikimedia.org/wikipedia/commons/8/84/Coat_of_arms_of_Kenya_%28Official%29.svg' class='logo-left' alt='Coat of Arms'>\n");
        html.append("  <div class='header-center'>\n");
        html.append("    <h2 class='republic-title'>Republic of Kenya</h2>\n");
        html.append("    <h1 class='judiciary-title'>THE JUDICIARY</h1>\n");
        html.append("  </div>\n");
        html.append("  <svg class='logo-right' viewBox='0 0 100 100'>\n");
        html.append("    <circle cx='50' cy='50' r='45' fill='none' stroke='#0a5c36' stroke-width='2.5'/>\n");
        html.append("    <path d='M50,20 L50,80 M28,38 L72,38 M35,38 L35,60 C35,66 42,66 42,60 L42,38 M58,38 L58,60 C58,66 65,66 65,60 L65,38 M44,80 L56,80' stroke='#0a5c36' stroke-width='3' fill='none'/>\n");
        html.append("    <path d='M50,20 L40,30 L60,30 Z' fill='#0a5c36'/>\n");
        html.append("  </svg>\n");
        html.append("</div>\n");
        html.append("<div class='judiciary-border'>\n");
        html.append("  <div class='border-gold'></div>\n");
        html.append("  <div class='border-green'></div>\n");
        html.append("</div>\n");

        // Body content
        html.append("<div class='draft-body'>");
        String escapedText = draftText.replace("&", "&amp;")
                                     .replace("<", "&lt;")
                                     .replace(">", "&gt;");
        html.append(escapedText);
        html.append("</div>\n");

        html.append("</body>\n</html>\n");

        try {
            Path tempDir = Path.of(System.getProperty("user.home"), ".courttrack", "temp");
            Files.createDirectories(tempDir);
            String cleanNum = courtCase.getCaseNumber() != null ? courtCase.getCaseNumber().replace("/", "_") : "unlisted";
            String filename = "ruling-preview-" + cleanNum + ".html";
            File tempFile = tempDir.resolve(filename).toFile();

            try (FileWriter writer = new FileWriter(tempFile)) {
                writer.write(html.toString());
            }

            openFile(tempFile);
            Toast.showSuccess("Opening print-ready ruling preview in browser...");
        } catch (IOException e) {
            LOGGER.severe("Failed to export HTML: " + e.getMessage());
            Toast.showError("Failed to export HTML preview.");
        }
    }

    private void openFile(File file) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("cmd", "/c", "start", "", file.getAbsolutePath()).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", file.getAbsolutePath()).start();
            } else {
                new ProcessBuilder("xdg-open", file.getAbsolutePath()).start();
            }
        } catch (IOException e) {
            try {
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().browse(file.toURI());
                }
            } catch (Exception ex) {
                LOGGER.severe("Failed to open file: " + ex.getMessage());
            }
        }
    }
}
