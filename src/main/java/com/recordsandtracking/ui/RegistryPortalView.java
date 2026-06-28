package com.recordsandtracking.ui;

import com.recordsandtracking.dao.CaseDao;
import com.recordsandtracking.dao.CaseInvoiceDao;
import com.recordsandtracking.dao.PersonDao;
import com.recordsandtracking.model.CaseInvoice;
import com.recordsandtracking.model.CaseParticipant;
import com.recordsandtracking.model.CourtCase;
import com.recordsandtracking.model.Person;
import com.recordsandtracking.repository.CaseRepository;
import com.recordsandtracking.sync.ECitizenImportService;
import com.recordsandtracking.sync.ECitizenImportService.ECitizenCaseImport;
import com.recordsandtracking.sync.ECitizenImportService.ParticipantImport;
import com.recordsandtracking.sync.PaymentReconciliationService;
import com.recordsandtracking.util.DialogUtil;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class RegistryPortalView implements PaymentReconciliationService.ReconciliationListener {
    private final ScrollPane root;
    private final VBox scrollContent;
    private final ThemeManager tm = ThemeManager.getInstance();

    // eCitizen import fields
    private ComboBox<String> presetCombo;
    private TextField searchRefField;
    private Button pullBtn;
    private ProgressIndicator importProgress;
    private VBox previewContainer;
    private ECitizenCaseImport currentImportedCase;

    // Payments fields
    private TableView<CaseInvoice> invoiceTable;
    private ObservableList<CaseInvoice> invoiceList;
    private TextField filterField;

    // New layout fields
    private VBox reconciliationList;
    private Label pendingFeesLabel = new Label("—");

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final CaseInvoiceDao invoiceDao = new CaseInvoiceDao();
    private final CaseDao caseDao = new CaseDao();
    private final PersonDao personDao = new PersonDao();
    private final Consumer<CourtCase> onViewCaseDetail;

    public RegistryPortalView(Consumer<CourtCase> onViewCaseDetail) {
        this.onViewCaseDetail = onViewCaseDetail;
        scrollContent = new VBox(0);
        scrollContent.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        root = new ScrollPane(scrollContent);
        root.setFitToWidth(true);
        root.setFitToHeight(false);
        root.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        root.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        root.getStyleClass().add("edge-to-edge");

        buildUI();
        loadReconciliationList();
        PaymentReconciliationService.getInstance().addListener(this);
    }

    private void buildUI() {
        boolean dark = tm.isDark();
        String cardBorder = tm.cardBorder();
        String cardStyle = "-fx-background-color: transparent; -fx-border-color: " + cardBorder
                + "; -fx-border-radius: 10; -fx-background-radius: 10;";

        // ── Header ───────────────────────────────────────────────────────────
        Label pageTitle = new Label("Registry & eCitizen Portal");
        pageTitle.setFont(Font.font("Inter", FontWeight.BOLD, 36));
        Label pageSubtitle = new Label("Pull filings from eCitizen/Uadilifu, assess court fees, and reconcile M-Pesa transaction records in a unified interface.");
        pageSubtitle.getStyleClass().add("text-muted");
        pageSubtitle.setFont(Font.font("Inter", 13));
        pageSubtitle.setWrapText(true);
        VBox headerBox = new VBox(6, pageTitle, pageSubtitle);
        headerBox.setPadding(new Insets(32, 40, 24, 40));

        // ── LEFT COLUMN ───────────────────────────────────────────────────────

        // Case Import card
        FontIcon cloudIcon = new FontIcon(Feather.DOWNLOAD_CLOUD);
        cloudIcon.setIconSize(16);
        cloudIcon.getStyleClass().add("text-muted");
        Label importTitle = new Label("Case Import");
        importTitle.setFont(Font.font("Inter", FontWeight.BOLD, 15));
        HBox importHeader = new HBox(10, cloudIcon, importTitle);
        importHeader.setAlignment(Pos.CENTER_LEFT);

        Label presetsLbl = new Label("eCitizen Presets");
        presetsLbl.setFont(Font.font("Inter", 11));
        presetsLbl.getStyleClass().add("text-muted");
        Label refLbl = new Label("Reference No.");
        refLbl.setFont(Font.font("Inter", 11));
        refLbl.getStyleClass().add("text-muted");
        HBox colHeaders = new HBox(12, presetsLbl, refLbl);
        HBox.setHgrow(presetsLbl, Priority.ALWAYS);
        HBox.setHgrow(refLbl, Priority.ALWAYS);

        presetCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Commercial Division (High Court) - EC-2026-8902",
            "James Waweru Estate (Succession) - EC-2026-4412",
            "Republic vs Bernard Kiprop (Criminal/Uadilifu) - UAD-2026-1052"
        ));
        presetCombo.setPromptText("Select eCitizen Presets");
        presetCombo.setMaxWidth(Double.MAX_VALUE);
        presetCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            if (newVal.contains("EC-2026-8902")) searchRefField.setText("EC-2026-8902");
            else if (newVal.contains("EC-2026-4412")) searchRefField.setText("EC-2026-4412");
            else if (newVal.contains("UAD-2026-1052")) searchRefField.setText("UAD-2026-1052");
        });
        HBox.setHgrow(presetCombo, Priority.ALWAYS);

        searchRefField = new TextField();
        searchRefField.setPromptText("e.g. EC-2024-8902");
        searchRefField.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(searchRefField, Priority.ALWAYS);

        HBox fieldsRow = new HBox(12, presetCombo, searchRefField);
        fieldsRow.setAlignment(Pos.CENTER_LEFT);

        FontIcon shieldIcon = new FontIcon(Feather.SHIELD);
        shieldIcon.setIconSize(12);
        shieldIcon.getStyleClass().add("text-muted");
        Label secureLabel = new Label("Verified secure connection to ODPP/eCitizen gateway");
        secureLabel.setFont(Font.font("Inter", 11));
        secureLabel.getStyleClass().add("text-muted");
        secureLabel.setStyle("-fx-font-style: italic;");
        HBox secureRow = new HBox(8, shieldIcon, secureLabel);
        secureRow.setAlignment(Pos.CENTER_LEFT);

        importProgress = new ProgressIndicator();
        importProgress.setPrefSize(20, 20);
        importProgress.setVisible(false);
        importProgress.setManaged(false);

        String pullBtnBg = dark ? "#e0e0e0" : "#1a1a1a";
        String pullBtnFg = dark ? "#1a1a1a" : "white";
        FontIcon refreshIcon = new FontIcon(Feather.REFRESH_CW);
        refreshIcon.setIconSize(13);
        refreshIcon.setIconColor(Color.web(pullBtnFg));
        pullBtn = new Button("Pull Data Structure");
        pullBtn.setGraphic(refreshIcon);
        pullBtn.setFont(Font.font("Inter", FontWeight.BOLD, 13));
        pullBtn.setStyle("-fx-background-color: " + pullBtnBg + "; -fx-text-fill: " + pullBtnFg
                + "; -fx-padding: 10 20; -fx-background-radius: 6; -fx-cursor: hand;");
        pullBtn.setOnAction(e -> handleECitizenPull());

        Region actionSpacer = new Region();
        HBox.setHgrow(actionSpacer, Priority.ALWAYS);
        HBox actionRow = new HBox(secureRow, actionSpacer, importProgress, pullBtn);
        actionRow.setAlignment(Pos.CENTER_LEFT);
        actionRow.setSpacing(10);

        Region spacer1 = new Region(); spacer1.setPrefHeight(16);
        Region spacer2 = new Region(); spacer2.setPrefHeight(12);

        VBox importCard = new VBox(importHeader, spacer1, colHeaders, fieldsRow, spacer2, new Separator(), actionRow);
        importCard.setPadding(new Insets(24));
        importCard.setStyle(cardStyle);
        importCard.setSpacing(8);

        // Preview container (results appear here after pull)
        previewContainer = new VBox(0);
        VBox.setVgrow(previewContainer, Priority.ALWAYS);

        // Stat cards row
        HBox statRow = buildStatRow(cardBorder);

        VBox leftCol = new VBox(16, importCard, statRow, previewContainer);
        HBox.setHgrow(leftCol, Priority.ALWAYS);

        // ── RIGHT COLUMN (Reconciliation) ─────────────────────────────────────
        FontIcon cardIcon = new FontIcon(Feather.CREDIT_CARD);
        cardIcon.setIconSize(15);
        cardIcon.getStyleClass().add("text-muted");
        Label reconcTitle = new Label("Reconciliation");
        reconcTitle.setFont(Font.font("Inter", FontWeight.BOLD, 15));
        Label liveBadge = new Label("Live");
        liveBadge.setFont(Font.font("Inter", 10));
        liveBadge.setStyle("-fx-background-color: " + tm.accentBlue()
                + "; -fx-text-fill: white; -fx-background-radius: 10; -fx-padding: 2 10;");
        Region reconcSpacer = new Region();
        HBox.setHgrow(reconcSpacer, Priority.ALWAYS);
        HBox reconcHeader = new HBox(8, cardIcon, reconcTitle, reconcSpacer, liveBadge);
        reconcHeader.setAlignment(Pos.CENTER_LEFT);

        Region reconcGap = new Region(); reconcGap.setPrefHeight(16);

        Label colId = new Label("ID / Case");
        colId.setFont(Font.font("Inter", 11));
        colId.getStyleClass().add("text-muted");
        Label colStatus = new Label("Status");
        colStatus.setFont(Font.font("Inter", 11));
        colStatus.getStyleClass().add("text-muted");
        Region colSpacer = new Region();
        HBox.setHgrow(colSpacer, Priority.ALWAYS);
        HBox colHeaderRow = new HBox(colId, colSpacer, colStatus);

        Separator reconcSep1 = new Separator();
        VBox.setMargin(reconcSep1, new Insets(8, 0, 0, 0));

        reconciliationList = new VBox(0);

        Separator reconcSep2 = new Separator();
        VBox.setMargin(reconcSep2, new Insets(0, 0, 8, 0));

        Label viewAllLink = new Label("View All Recent Activities →");
        viewAllLink.setFont(Font.font("Inter", 12));
        viewAllLink.setStyle("-fx-text-fill: " + tm.accentBlue() + "; -fx-cursor: hand;");
        viewAllLink.setOnMouseClicked(e -> showAllActivitiesDialog());
        HBox viewAllRow = new HBox(viewAllLink);
        viewAllRow.setAlignment(Pos.CENTER_RIGHT);

        VBox rightCol = new VBox(reconcHeader, reconcGap, colHeaderRow, reconcSep1,
                reconciliationList, reconcSep2, viewAllRow);
        rightCol.setPadding(new Insets(20));
        rightCol.setPrefWidth(300);
        rightCol.setMinWidth(280);
        rightCol.setMaxWidth(320);
        rightCol.setStyle(cardStyle);

        HBox twoColRow = new HBox(16, leftCol, rightCol);
        twoColRow.setPadding(new Insets(0, 40, 20, 40));
        twoColRow.setAlignment(Pos.TOP_LEFT);

        // ── Integration Health card ───────────────────────────────────────────
        Label healthTitle = new Label("Integration Health");
        healthTitle.setFont(Font.font("Inter", FontWeight.BOLD, 18));
        healthTitle.setTextFill(Color.WHITE);

        Label healthDesc = new Label("Real-time status of the eCitizen API gateway and judicial database connection.");
        healthDesc.setFont(Font.font("Inter", 13));
        healthDesc.setStyle("-fx-text-fill: rgba(255,255,255,0.6);");
        healthDesc.setWrapText(true);

        Region healthSpacer = new Region(); healthSpacer.setPrefHeight(20);

        Circle apiDot = new Circle(4, Color.web("#3b82f6"));
        Label apiLabel = new Label("API: ACTIVE");
        apiLabel.setFont(Font.font("Inter", FontWeight.BOLD, 11));
        apiLabel.setTextFill(Color.WHITE);
        HBox apiStatus = new HBox(6, apiDot, apiLabel);
        apiStatus.setAlignment(Pos.CENTER_LEFT);

        Circle latencyDot = new Circle(4, Color.web("#6b7280"));
        Label latencyLabel = new Label("LATENCY: 42MS");
        latencyLabel.setFont(Font.font("Inter", 11));
        latencyLabel.setStyle("-fx-text-fill: rgba(255,255,255,0.5);");
        HBox latencyStatus = new HBox(6, latencyDot, latencyLabel);
        latencyStatus.setAlignment(Pos.CENTER_LEFT);

        HBox statusRow = new HBox(24, apiStatus, latencyStatus);
        statusRow.setAlignment(Pos.CENTER_LEFT);

        VBox healthCard = new VBox(healthTitle, healthDesc, healthSpacer, statusRow);
        healthCard.setPadding(new Insets(32));
        healthCard.setMinHeight(160);
        healthCard.setStyle("-fx-background-color: linear-gradient(to bottom right, #1a1a2e, #16213e);"
                + "-fx-background-radius: 10; -fx-border-radius: 10; -fx-border-color: " + cardBorder + ";");
        VBox.setMargin(healthCard, new Insets(0, 40, 32, 40));

        scrollContent.getChildren().addAll(headerBox, twoColRow, healthCard);
    }

    private HBox buildStatRow(String cardBorder) {
        String cardStyle = "-fx-background-color: transparent; -fx-border-color: " + cardBorder
                + "; -fx-border-radius: 8; -fx-background-radius: 8;";

        HBox card1 = statCard(Feather.CLOCK,         "AVG. PULL TIME",  new Label("1.4 seconds"), cardStyle);
        HBox card2 = statCard(Feather.CHECK_CIRCLE,   "TODAY'S SYNCS",   new Label("—"),           cardStyle);
        HBox card3 = statCard(Feather.ALERT_CIRCLE,   "PENDING FEES",    pendingFeesLabel,         cardStyle);

        HBox row = new HBox(12, card1, card2, card3);
        HBox.setHgrow(card1, Priority.ALWAYS);
        HBox.setHgrow(card2, Priority.ALWAYS);
        HBox.setHgrow(card3, Priority.ALWAYS);
        return row;
    }

    private HBox statCard(Feather icon, String labelText, Label valueLabel, String cardStyle) {
        boolean dark = tm.isDark();
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(16);
        fi.getStyleClass().add("text-muted");
        StackPane iconBox = new StackPane(fi);
        iconBox.setPrefSize(36, 36);
        iconBox.setMaxSize(36, 36);
        iconBox.setStyle("-fx-background-color: " + (dark ? "#ffffff12" : "#0000000a")
                + "; -fx-background-radius: 8;");

        Label lbl = new Label(labelText);
        lbl.setFont(Font.font("Inter", 10));
        lbl.getStyleClass().add("text-muted");
        valueLabel.setFont(Font.font("Inter", FontWeight.BOLD, 20));
        VBox info = new VBox(2, lbl, valueLabel);
        info.setAlignment(Pos.CENTER_LEFT);

        HBox card = new HBox(12, iconBox, info);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(16));
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle(cardStyle);
        return card;
    }

    private void loadReconciliationList() {
        if (reconciliationList == null) return;
        new Thread(() -> {
            List<CaseInvoice> recent = invoiceDao.findAll().stream()
                .sorted((a, b) -> {
                    if (b.getCreatedAt() != null && a.getCreatedAt() != null)
                        return b.getCreatedAt().compareTo(a.getCreatedAt());
                    return 0;
                })
                .limit(5).collect(Collectors.toList());
            long pending = invoiceDao.findAll().stream()
                .filter(i -> "Unpaid".equalsIgnoreCase(i.getStatus())).count();
            Platform.runLater(() -> {
                pendingFeesLabel.setText(pending + " records");
                reconciliationList.getChildren().clear();
                for (CaseInvoice inv : recent) {
                    reconciliationList.getChildren().add(buildReconciliationRow(inv));
                }
            });
        }).start();
    }

    private HBox buildReconciliationRow(CaseInvoice inv) {
        String id = inv.getInvoiceNumber() != null ? inv.getInvoiceNumber() : "—";
        double amt = inv.getAmount();
        String amtStr = "Ksh " + String.format("%,.0f", amt) + " • M-Pesa";

        Label idLabel = new Label(id);
        idLabel.setFont(Font.font("Inter", FontWeight.BOLD, 12));
        Label amtLabel = new Label(amtStr);
        amtLabel.setFont(Font.font("Inter", 10));
        amtLabel.getStyleClass().add("text-muted");
        VBox left = new VBox(2, idLabel, amtLabel);
        left.setAlignment(Pos.CENTER_LEFT);

        String status = inv.getStatus() != null ? inv.getStatus() : "—";
        Label badge = new Label(status);
        badge.setFont(Font.font("Inter", FontWeight.BOLD, 10));
        String badgeStyle;
        if ("Paid".equalsIgnoreCase(status) || "Cleared".equalsIgnoreCase(status)) {
            badgeStyle = "-fx-background-color: " + tm.accentBlue() + "; -fx-text-fill: white;";
        } else if ("Unpaid".equalsIgnoreCase(status) || "Unreconciled".equalsIgnoreCase(status)) {
            badgeStyle = "-fx-background-color: #ef4444; -fx-text-fill: white;";
        } else {
            badgeStyle = "-fx-background-color: " + tm.sidebarMuted() + "33; -fx-text-fill: " + tm.sidebarMuted() + ";";
        }
        badge.setStyle(badgeStyle + " -fx-background-radius: 10; -fx-padding: 2 10;");

        Region rowSpacer = new Region();
        HBox.setHgrow(rowSpacer, Priority.ALWAYS);
        HBox row = new HBox(left, rowSpacer, badge);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(10, 0, 10, 0));
        return row;
    }

    private void showAllActivitiesDialog() {
        invoiceList = FXCollections.observableArrayList();
        invoiceTable = createInvoiceTableView();

        filterField = new TextField();
        filterField.setPromptText("Filter invoices...");
        filterField.setPrefWidth(260);

        Button assessBtn = new Button("Assess Fee");
        FontIcon plusIcon = new FontIcon(Feather.PLUS_CIRCLE);
        plusIcon.setIconSize(13);
        assessBtn.setGraphic(plusIcon);
        assessBtn.setStyle("-fx-background-color: " + tm.accentGreen()
                + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 14; -fx-background-radius: 6; -fx-cursor: hand;");
        assessBtn.setOnAction(e -> handleAssessFeeDialog());

        Button successionBtn = new Button("Succession Preset");
        successionBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + tm.accentBlue()
                + "; -fx-border-color: " + tm.accentBlue()
                + "; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 8 14; -fx-cursor: hand;");
        successionBtn.setOnAction(e -> handleSuccessionPresetDialog());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(12, filterField, spacer, successionBtn, assessBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(0, 0, 12, 0));

        FilteredList<CaseInvoice> filteredList = new FilteredList<>(invoiceList, p -> true);
        filterField.textProperty().addListener((obs, o, n) -> filteredList.setPredicate(inv -> {
            if (n == null || n.isBlank()) return true;
            String f = n.toLowerCase();
            return (inv.getInvoiceNumber() != null && inv.getInvoiceNumber().toLowerCase().contains(f))
                    || (inv.getPayerName() != null && inv.getPayerName().toLowerCase().contains(f))
                    || (inv.getStatus() != null && inv.getStatus().toLowerCase().contains(f));
        }));
        SortedList<CaseInvoice> sortedList = new SortedList<>(filteredList);
        sortedList.comparatorProperty().bind(invoiceTable.comparatorProperty());
        invoiceTable.setItems(sortedList);
        VBox.setVgrow(invoiceTable, Priority.ALWAYS);

        VBox content = new VBox(toolbar, invoiceTable);
        content.setPrefSize(860, 500);

        DialogHelper.show(null, "All Activities", "Fee invoices and payment reconciliation records", content, 900, 580);
        loadInvoiceData();
    }

    public void refresh() {
        loadReconciliationList();
    }

    @Override
    public void onReconciled(CaseInvoice invoice) {
        Platform.runLater(this::loadReconciliationList);
    }

    // ================================================================
    // ECITIZEN / UADILIFU IMPORT (logic unchanged)
    // ================================================================

    private void showEmptyPreviewState(String text) {
        previewContainer.getChildren().clear();
        VBox box = new VBox(12);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(40, 40, 40, 40));
        box.setStyle("-fx-border-color: " + tm.sidebarSep()
                + "; -fx-border-style: dashed; -fx-border-radius: 8; -fx-border-width: 1.5;");

        FontIcon infoIcon = new FontIcon(Feather.INFO);
        infoIcon.setIconSize(28);
        infoIcon.setIconColor(Color.web(tm.sidebarMuted()));

        Label label = new Label(text);
        label.setFont(Font.font("Inter", 13));
        label.setStyle("-fx-text-fill: " + tm.sidebarMuted() + ";");
        label.setWrapText(true);
        label.setMaxWidth(380);
        label.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        box.getChildren().addAll(infoIcon, label);
        previewContainer.getChildren().add(box);
    }

    private void handleECitizenPull() {
        String ref = searchRefField.getText();
        if (ref == null || ref.isBlank()) {
            Toast.showError("Please enter a valid eCitizen Reference Number.");
            return;
        }

        pullBtn.setDisable(true);
        importProgress.setVisible(true);
        importProgress.setManaged(true);
        showEmptyPreviewState("Connecting to eCitizen API and pulling data structure...");

        new Thread(() -> {
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            ECitizenCaseImport retrieved = ECitizenImportService.pullFromECitizen(ref);
            Platform.runLater(() -> {
                pullBtn.setDisable(false);
                importProgress.setVisible(false);
                importProgress.setManaged(false);
                if (retrieved == null) {
                    Toast.showError("Reference not found. Try 'EC-2026-8902', 'EC-2026-4412', or 'UAD-2026-1052'.");
                    showEmptyPreviewState("FAILED: Application reference '" + ref + "' not found.");
                } else {
                    currentImportedCase = retrieved;
                    renderCasePreview(retrieved);
                    Toast.showSuccess("Filing data retrieved successfully!");
                }
            });
        }).start();
    }

    private void renderCasePreview(ECitizenCaseImport c) {
        previewContainer.getChildren().clear();

        boolean dark = tm.isDark();
        String cardBg = tm.cardBg();
        String border = tm.cardBorder();
        String valueColor = dark ? "#ffffffdf" : "#333333";

        Label cardTitle = new Label("INTAKE PREVIEW: " + c.getCaseNumber());
        cardTitle.setFont(Font.font("Inter", FontWeight.BOLD, 14));
        cardTitle.setTextFill(Color.web(tm.accentBlue()));

        GridPane summaryGrid = new GridPane();
        summaryGrid.setHgap(20);
        summaryGrid.setVgap(8);
        summaryGrid.setPadding(new Insets(10, 0, 10, 0));
        ColumnConstraints col1 = new ColumnConstraints(130);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setHgrow(Priority.ALWAYS);
        summaryGrid.getColumnConstraints().addAll(col1, col2);

        int r = 0;
        addSummaryRow(summaryGrid, r++, "Case Title", c.getCaseTitle(), valueColor);
        addSummaryRow(summaryGrid, r++, "Category / Type", c.getCaseCategory() + " — " + c.getCaseType(), valueColor);
        addSummaryRow(summaryGrid, r++, "Filing Gateway", "eCitizen Portal Sync (Ref: " + c.getReferenceNumber() + ")", valueColor);
        if (c.getProsecutionCounsel() != null)
            addSummaryRow(summaryGrid, r++, "Prosecuting Counsel", c.getProsecutionCounsel(), valueColor);
        addSummaryRow(summaryGrid, r++, "Presiding Officer", c.getJudgeName() != null ? c.getJudgeName() : "To Be Assigned", valueColor);
        addSummaryRow(summaryGrid, r++, "Summary of Claim", c.getDescription(), valueColor);
        addSummaryRow(summaryGrid, r++, "Filing Fee Assessed",
                "KES " + String.format("%,.2f", c.getAssessedFee()) + " (" + c.getFeeDescription() + ")",
                tm.accentOrange());

        VBox headerCard = new VBox(8, cardTitle, summaryGrid);
        headerCard.setPadding(new Insets(16, 20, 16, 20));
        headerCard.setStyle("-fx-background-color: " + cardBg + "; -fx-border-color: " + border
                + "; -fx-border-radius: 8; -fx-background-radius: 8;");

        HBox columns = new HBox(16);
        VBox partiesCard = new VBox(10);
        HBox.setHgrow(partiesCard, Priority.ALWAYS);
        partiesCard.setPadding(new Insets(16));
        partiesCard.setStyle("-fx-background-color: " + cardBg + "; -fx-border-color: " + border
                + "; -fx-border-radius: 8; -fx-background-radius: 8;");
        Label partiesHeader = new Label("Parties & Participants");
        partiesHeader.setFont(Font.font("Inter", FontWeight.BOLD, 13));
        partiesCard.getChildren().add(partiesHeader);

        VBox advocatesCard = new VBox(10);
        HBox.setHgrow(advocatesCard, Priority.ALWAYS);
        advocatesCard.setPadding(new Insets(16));
        advocatesCard.setStyle("-fx-background-color: " + cardBg + "; -fx-border-color: " + border
                + "; -fx-border-radius: 8; -fx-background-radius: 8;");
        Label advocatesHeader = new Label("LSK Advocates & Representation");
        advocatesHeader.setFont(Font.font("Inter", FontWeight.BOLD, 13));
        advocatesCard.getChildren().add(advocatesHeader);

        for (ParticipantImport p : c.getParticipants()) {
            if (p.getRoleType().toLowerCase().contains("advocate")) {
                VBox advBox = new VBox(4);
                advBox.setPadding(new Insets(8, 12, 8, 12));
                advBox.setStyle("-fx-background-color: " + tm.cardHoverBg() + "; -fx-background-radius: 6; -fx-border-color: " + tm.sidebarSep() + "; -fx-border-radius: 6;");
                Label advName = new Label("Adv. " + p.getFirstName() + " " + p.getLastName());
                advName.setFont(Font.font("Inter", FontWeight.BOLD, 12));
                Label advCredentials = new Label(p.getNationalId());
                advCredentials.setFont(Font.font("Inter", FontWeight.BOLD, 9));
                advCredentials.setStyle("-fx-background-color: " + tm.badgeOpenBg() + "; -fx-text-fill: " + tm.badgeOpenText() + "; -fx-background-radius: 4; -fx-padding: 2 6;");
                HBox nameRow = new HBox(8, advName, advCredentials);
                nameRow.setAlignment(Pos.CENTER_LEFT);
                Label advFirm = new Label("Firm: Kamau, Kuria & Co. Advocates");
                if (p.getFirstName().contains("Jane")) advFirm.setText("Firm: Jane Mwangi & Partners");
                if (p.getFirstName().contains("David")) advFirm.setText("Firm: David Ochieng & Associates");
                advFirm.setFont(Font.font("Inter", 11));
                advFirm.getStyleClass().add("text-muted");
                Label advContact = new Label("Phone: " + p.getPhone() + " | Email: " + p.getEmail());
                advContact.setFont(Font.font("Inter", 10));
                advContact.getStyleClass().add("text-muted");
                advBox.getChildren().addAll(nameRow, advFirm, advContact);
                advocatesCard.getChildren().add(advBox);
            } else {
                HBox pRow = new HBox(8);
                pRow.setAlignment(Pos.CENTER_LEFT);
                pRow.setPadding(new Insets(6, 10, 6, 10));
                pRow.setStyle("-fx-background-color: " + (dark ? "#ffffff05" : "#fbfbfa") + "; -fx-background-radius: 6;");
                FontIcon pIcon = new FontIcon(p.getRoleType().contains("Accused") ? Feather.ALERT_CIRCLE : Feather.USER);
                pIcon.setIconSize(14);
                pIcon.setIconColor(Color.web(tm.accentBlue()));
                VBox pInfo = new VBox(2);
                Label pName = new Label(p.getFirstName() + " " + p.getLastName());
                pName.setFont(Font.font("Inter", FontWeight.SEMI_BOLD, 12));
                Label pMeta = new Label(p.getRoleType() + " | ID: " + p.getNationalId());
                pMeta.setFont(Font.font("Inter", 10));
                pMeta.getStyleClass().add("text-muted");
                pInfo.getChildren().addAll(pName, pMeta);
                pRow.getChildren().addAll(pIcon, pInfo);
                partiesCard.getChildren().add(pRow);
            }
        }
        columns.getChildren().addAll(partiesCard, advocatesCard);

        FontIcon fileIcon = new FontIcon(Feather.FILE_PLUS);
        fileIcon.setIconSize(16);
        Button registerBtn = new Button("Register & File Case in System");
        registerBtn.setGraphic(fileIcon);
        registerBtn.setFont(Font.font("Inter", FontWeight.BOLD, 13));
        registerBtn.setStyle("-fx-background-color: " + tm.accentGreen()
                + "; -fx-text-fill: white; -fx-padding: 12 24; -fx-background-radius: 6; -fx-cursor: hand;");
        registerBtn.setOnAction(e -> handleCaseImportSave(c));

        HBox actionRow = new HBox(registerBtn);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        VBox.setMargin(headerCard, new Insets(12, 0, 0, 0));
        previewContainer.getChildren().addAll(headerCard, columns, actionRow);
    }

    private void addSummaryRow(GridPane grid, int row, String label, String value, String colorHex) {
        Label keyLabel = new Label(label);
        keyLabel.setFont(Font.font("Inter", 12));
        keyLabel.getStyleClass().add("text-muted");
        Label valLabel = new Label(value);
        valLabel.setFont(Font.font("Inter", 13));
        valLabel.setWrapText(true);
        valLabel.setStyle("-fx-text-fill: " + colorHex + ";");
        grid.add(keyLabel, 0, row);
        grid.add(valLabel, 1, row);
    }

    private void handleCaseImportSave(ECitizenCaseImport c) {
        pullBtn.setDisable(true);
        showEmptyPreviewState("Registering case file, mapping parties, and assessment logs in database...");

        new Thread(() -> {
            try { Thread.sleep(1800); } catch (InterruptedException ignored) {}

            CourtCase courtCase = new CourtCase();
            courtCase.setCaseNumber(c.getCaseNumber());
            courtCase.setCaseTitle(c.getCaseTitle());
            courtCase.setCaseCategory(c.getCaseCategory());
            courtCase.setCaseType(c.getCaseType());
            courtCase.setPriority(c.getPriority());
            courtCase.setDescription(c.getDescription());
            courtCase.setProsecutionCounsel(c.getProsecutionCounsel());
            courtCase.setJudgeName(c.getJudgeName());
            courtCase.setLocationOfOffence(c.getLocationOfOffence());
            courtCase.setEvidenceSummary(c.getEvidenceSummary());
            courtCase.setHearingDates(c.getHearingDates());
            courtCase.setCourtAssistant(c.getCourtAssistant());
            courtCase.setFilingDate(LocalDateTime.now().toLocalDate());

            for (ParticipantImport p : c.getParticipants()) {
                if ("Accused".equalsIgnoreCase(p.getRoleType()))
                    courtCase.setAccusedName(p.getFirstName() + " " + p.getLastName());
                else if ("Complainant".equalsIgnoreCase(p.getRoleType()))
                    courtCase.setComplainantName(p.getFirstName() + " " + p.getLastName());
            }

            CaseRepository.getInstance().save(courtCase, null, null);

            for (ParticipantImport p : c.getParticipants()) {
                Person person = new Person();
                person.setFirstName(p.getFirstName());
                person.setLastName(p.getLastName());
                person.setNationalId(p.getNationalId());
                person.setPhoneNumber(p.getPhone());
                person.setEmail(p.getEmail());
                personDao.insert(person);
                CaseParticipant link = new CaseParticipant();
                link.setCaseId(courtCase.getCaseId());
                link.setPersonId(person.getPersonId());
                link.setRoleType(p.getRoleType());
                caseDao.addParticipant(link);
            }

            CaseInvoice inv = new CaseInvoice();
            inv.setCaseId(courtCase.getCaseId());
            inv.setInvoiceNumber("INV-2026-" + (1000 + random.nextInt(9000)));
            inv.setAmount(c.getAssessedFee());
            inv.setDescription(c.getFeeDescription());
            String payer = c.getParticipants().get(0).getFirstName() + " " + c.getParticipants().get(0).getLastName();
            String phone = c.getParticipants().get(0).getPhone();
            inv.setPayerName(payer);
            inv.setPayerPhone(phone);
            invoiceDao.insert(inv);

            Platform.runLater(() -> {
                Toast.showSuccess("Case " + courtCase.getCaseNumber() + " successfully registered!");
                previewContainer.getChildren().clear();
                searchRefField.clear();
                presetCombo.setValue(null);
                pullBtn.setDisable(false);
                loadReconciliationList();
            });
        }).start();
    }

    private final java.util.Random random = new java.util.Random();

    // ================================================================
    // PAYMENTS & RECONCILIATION (logic unchanged)
    // ================================================================

    @SuppressWarnings("unchecked")
    private TableView<CaseInvoice> createInvoiceTableView() {
        TableView<CaseInvoice> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<CaseInvoice, String> numCol = new TableColumn<>("INVOICE NO");
        numCol.setPrefWidth(120);
        numCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getInvoiceNumber()));
        numCol.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); } else {
                    setText(item); setFont(Font.font("Inter", FontWeight.BOLD, 12));
                }
            }
        });

        TableColumn<CaseInvoice, String> payerCol = new TableColumn<>("PAYER NAME");
        payerCol.setPrefWidth(180);
        payerCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getPayerName()));

        TableColumn<CaseInvoice, Double> amountCol = new TableColumn<>("AMOUNT (KES)");
        amountCol.setPrefWidth(120);
        amountCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleObjectProperty<>(cd.getValue().getAmount()));
        amountCol.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); } else {
                    setText(String.format("%,.2f", item)); setFont(Font.font("Inter", FontWeight.BOLD, 12));
                }
            }
        });

        TableColumn<CaseInvoice, String> descCol = new TableColumn<>("DESCRIPTION");
        descCol.setPrefWidth(220);
        descCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getDescription()));

        TableColumn<CaseInvoice, String> statusCol = new TableColumn<>("STATUS");
        statusCol.setPrefWidth(110);
        statusCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getStatus()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            { badge.setFont(Font.font("Inter", FontWeight.BOLD, 10)); badge.setPadding(new Insets(2, 6, 2, 6)); }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); } else {
                    badge.setText(item.toUpperCase());
                    boolean paid = "Paid".equalsIgnoreCase(item);
                    badge.setStyle("-fx-background-color: " + (paid ? tm.badgeOpenBg() : tm.badgeTrafficBg())
                            + "; -fx-text-fill: " + (paid ? tm.badgeOpenText() : tm.badgeTrafficText())
                            + "; -fx-background-radius: 4;");
                    setGraphic(badge);
                }
            }
        });

        TableColumn<CaseInvoice, CaseInvoice> actCol = new TableColumn<>("ACTIONS");
        actCol.setPrefWidth(160);
        actCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleObjectProperty<>(cd.getValue()));
        actCol.setCellFactory(col -> new TableCell<>() {
            private final Button actBtn = new Button();
            { actBtn.setFont(Font.font("Inter", 11)); actBtn.setPadding(new Insets(4, 10, 4, 10)); }
            @Override protected void updateItem(CaseInvoice inv, boolean empty) {
                super.updateItem(inv, empty);
                if (empty || inv == null) { setGraphic(null); } else {
                    boolean unpaid = "Unpaid".equalsIgnoreCase(inv.getStatus());
                    if (unpaid) {
                        actBtn.setText("Simulate STK");
                        actBtn.setStyle("-fx-background-color: " + tm.accentOrange()
                                + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
                        actBtn.setOnAction(e -> triggerStkSimulation(inv));
                    } else {
                        actBtn.setText("View Receipt");
                        actBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + tm.sidebarText()
                                + "; -fx-border-color: " + tm.sidebarSep()
                                + "; -fx-border-radius: 4; -fx-cursor: hand;");
                        actBtn.setOnAction(e -> openElectronicReceipt(inv));
                    }
                    setGraphic(actBtn);
                }
            }
        });

        tv.getColumns().addAll(numCol, payerCol, amountCol, descCol, statusCol, actCol);
        tv.setPlaceholder(new Label("No invoices registered."));
        return tv;
    }

    private void loadInvoiceData() {
        if (invoiceList == null) return;
        new Thread(() -> {
            List<CaseInvoice> invoices = invoiceDao.findAll();
            Platform.runLater(() -> invoiceList.setAll(invoices));
        }).start();
    }

    private void handleAssessFeeDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Assess Court Fee");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Create a new payment assessment invoice for a case.");
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(400);

        ComboBox<CourtCase> caseSelect = new ComboBox<>();
        caseSelect.setPromptText("Select Case");
        caseSelect.setMaxWidth(Double.MAX_VALUE);
        new Thread(() -> {
            List<CourtCase> cases = caseDao.findAll();
            Platform.runLater(() -> caseSelect.setItems(FXCollections.observableArrayList(cases)));
        }).start();
        caseSelect.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(CourtCase item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getCaseNumber() + " - " + item.getCaseTitle());
            }
        });
        caseSelect.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(CourtCase item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getCaseNumber());
            }
        });

        TextField descField = new TextField(); descField.setPromptText("Filing Fee, Certification, Mention Fee, etc.");
        TextField amountField = new TextField(); amountField.setPromptText("Amount in KES (e.g. 1500)");
        TextField payerNameField = new TextField(); payerNameField.setPromptText("Payer Full Name");
        TextField payerPhoneField = new TextField(); payerPhoneField.setPromptText("Payer Phone Number");

        caseSelect.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null)
                payerNameField.setText(newV.getComplainantName() != null ? newV.getComplainantName() : newV.getCaseTitle().split("vs")[0].trim());
        });

        box.getChildren().addAll(
            new Label("Link Case:"), caseSelect,
            new Label("Fee Description:"), descField,
            new Label("Amount (KES):"), amountField,
            new Label("Payer Name:"), payerNameField,
            new Label("Payer Phone (M-Pesa):"), payerPhoneField
        );

        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.setText("Generate Invoice");
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            try {
                double val = Double.parseDouble(amountField.getText());
                if (val <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                Toast.showError("Please enter a valid amount greater than 0.");
                e.consume();
            }
        });

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                CourtCase selCase = caseSelect.getValue();
                CaseInvoice inv = new CaseInvoice();
                inv.setCaseId(selCase != null ? selCase.getCaseId() : null);
                inv.setInvoiceNumber("INV-2026-" + (1000 + random.nextInt(9000)));
                inv.setAmount(Double.parseDouble(amountField.getText()));
                inv.setDescription(descField.getText());
                inv.setPayerName(payerNameField.getText().isBlank() ? "Registry Counter Payer" : payerNameField.getText());
                inv.setPayerPhone(payerPhoneField.getText().isBlank() ? "+254712345678" : payerPhoneField.getText());
                new Thread(() -> {
                    invoiceDao.insert(inv);
                    Platform.runLater(() -> {
                        Toast.showSuccess("Invoice " + inv.getInvoiceNumber() + " generated.");
                        loadInvoiceData();
                        loadReconciliationList();
                    });
                }).start();
            }
        });
    }

    private void handleSuccessionPresetDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Succession Fee Schedule Preset");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Auto-generate standard succession fee stages for a case.");
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(400);

        ComboBox<CourtCase> caseSelect = new ComboBox<>();
        caseSelect.setPromptText("Select Succession Case");
        caseSelect.setMaxWidth(Double.MAX_VALUE);
        new Thread(() -> {
            List<CourtCase> cases = caseDao.findAll().stream()
                .filter(c -> "Succession".equalsIgnoreCase(c.getCaseCategory()))
                .collect(Collectors.toList());
            if (cases.isEmpty()) cases = caseDao.findAll();
            final List<CourtCase> finalCases = cases;
            Platform.runLater(() -> caseSelect.setItems(FXCollections.observableArrayList(finalCases)));
        }).start();
        caseSelect.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(CourtCase item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getCaseNumber() + " - " + item.getCaseTitle());
            }
        });
        caseSelect.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(CourtCase item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getCaseNumber());
            }
        });

        TextField payerNameField = new TextField(); payerNameField.setPromptText("Payer Full Name");
        TextField payerPhoneField = new TextField(); payerPhoneField.setPromptText("Payer Phone Number");
        caseSelect.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null)
                payerNameField.setText(newV.getComplainantName() != null ? newV.getComplainantName() : newV.getCaseTitle().split("vs")[0].trim());
        });

        box.getChildren().addAll(new Label("Link Case:"), caseSelect,
            new Label("Payer Name:"), payerNameField, new Label("Payer Phone:"), payerPhoneField);

        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.setText("Generate Schedule");
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            if (caseSelect.getValue() == null) { Toast.showError("Please select a case."); e.consume(); }
        });

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                CourtCase selCase = caseSelect.getValue();
                String payer = payerNameField.getText().isBlank() ? "Registry Counter Payer" : payerNameField.getText();
                String phone = payerPhoneField.getText().isBlank() ? "+254712345678" : payerPhoneField.getText();
                String[] stages = {"Petition Filing Fee", "Advertisement Fee", "Grant Fee", "Confirmation Fee", "Miscellaneous"};
                double[] amounts = {2000.0, 3000.0, 1500.0, 2500.0, 500.0};
                new Thread(() -> {
                    for (int i = 0; i < stages.length; i++) {
                        CaseInvoice inv = new CaseInvoice();
                        inv.setCaseId(selCase.getCaseId());
                        inv.setInvoiceNumber("INV-2026-" + (1000 + random.nextInt(9000)));
                        inv.setAmount(amounts[i]);
                        inv.setDescription(stages[i]);
                        inv.setPayerName(payer);
                        inv.setPayerPhone(phone);
                        invoiceDao.insert(inv);
                    }
                    Platform.runLater(() -> {
                        Toast.showSuccess("Succession fee schedule generated for " + selCase.getCaseNumber());
                        loadInvoiceData();
                        loadReconciliationList();
                    });
                }).start();
            }
        });
    }

    private void triggerStkSimulation(CaseInvoice inv) {
        Dialog<Void> spinDialog = new Dialog<>();
        spinDialog.setTitle("M-Pesa STK Push Gateway");
        spinDialog.setHeaderText(null);
        spinDialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(spinDialog);

        ButtonType closeType = new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE);
        spinDialog.getDialogPane().getButtonTypes().add(closeType);
        javafx.scene.Node closeBtn = spinDialog.getDialogPane().lookupButton(closeType);
        if (closeBtn != null) { closeBtn.setVisible(false); closeBtn.setManaged(false); }

        VBox box = new VBox(16);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(24));
        box.setPrefWidth(380);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(40, 40);
        Label title = new Label("STK Push Authorization Initiated");
        title.setFont(Font.font("Inter", FontWeight.BOLD, 15));
        Label statusLbl = new Label("Connecting to Safaricom Daraja API...");
        statusLbl.setFont(Font.font("Inter", 12));
        statusLbl.getStyleClass().add("text-muted");
        box.getChildren().addAll(spinner, title, statusLbl);
        spinDialog.getDialogPane().setContent(box);

        Runnable onStart = () -> {
            statusLbl.setText("Sending STK Push to " + inv.getPayerPhone() + "...");
            new Thread(() -> {
                try { Thread.sleep(1200); } catch (InterruptedException ignored) {}
                Platform.runLater(() -> statusLbl.setText("STK Push delivered. Awaiting customer PIN..."));
            }).start();
        };
        Runnable onComplete = () -> Platform.runLater(() -> {
            spinDialog.close();
            loadReconciliationList();
        });

        PaymentReconciliationService.getInstance().simulateStkPush(inv, onStart, onComplete);
        spinDialog.showAndWait();
    }

    private void openElectronicReceipt(CaseInvoice inv) {
        Dialog<Void> receiptDialog = new Dialog<>();
        receiptDialog.setTitle("Judiciary Electronic Receipt");
        receiptDialog.setHeaderText(null);
        receiptDialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(receiptDialog);

        ButtonType closeType = new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE);
        receiptDialog.getDialogPane().getButtonTypes().addAll(closeType);

        VBox contentBox = new VBox(12);
        contentBox.setPadding(new Insets(24));
        contentBox.setPrefWidth(420);
        contentBox.setStyle("-fx-background-color: " + (tm.isDark() ? "#1a1a1a" : "#fbfbfb") + ";");

        Region goldBar = new Region(); goldBar.setPrefHeight(3); goldBar.setStyle("-fx-background-color: #c9a227;");
        Region greenBar = new Region(); greenBar.setPrefHeight(3); greenBar.setStyle("-fx-background-color: #0a5c36;");
        VBox borders = new VBox(goldBar, greenBar);

        Label repTitle = new Label("REPUBLIC OF KENYA");
        repTitle.setFont(Font.font("Inter", FontWeight.BOLD, 11));
        repTitle.setStyle("-fx-text-fill: #666; -fx-letter-spacing: 2px;");
        Label judTitle = new Label("THE JUDICIARY");
        judTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        VBox branding = new VBox(2, repTitle, judTitle);
        branding.setAlignment(Pos.CENTER);
        branding.setPadding(new Insets(10, 0, 10, 0));

        Label receiptHeader = new Label("ELECTRONIC RECEIPT");
        receiptHeader.setFont(Font.font("Inter", FontWeight.BOLD, 14));
        receiptHeader.setPadding(new Insets(6, 12, 6, 12));
        receiptHeader.setStyle("-fx-background-color: " + tm.badgeOpenBg() + "; -fx-text-fill: " + tm.badgeOpenText() + "; -fx-background-radius: 4;");
        HBox rHeaderRow = new HBox(receiptHeader); rHeaderRow.setAlignment(Pos.CENTER);

        GridPane detailsGrid = new GridPane();
        detailsGrid.setHgap(16); detailsGrid.setVgap(10);
        detailsGrid.setPadding(new Insets(16, 12, 16, 12));
        ColumnConstraints colC1 = new ColumnConstraints(120);
        ColumnConstraints colC2 = new ColumnConstraints(); colC2.setHgrow(Priority.ALWAYS);
        detailsGrid.getColumnConstraints().addAll(colC1, colC2);

        int rowIdx = 0;
        addReceiptRow(detailsGrid, rowIdx++, "Receipt Number", inv.getReceiptNumber());
        addReceiptRow(detailsGrid, rowIdx++, "Payment Date", inv.getUpdatedAt() != null ? inv.getUpdatedAt().format(DATE_FMT) : "—");
        addReceiptRow(detailsGrid, rowIdx++, "Invoice Ref", inv.getInvoiceNumber());
        addReceiptRow(detailsGrid, rowIdx++, "Fee Description", inv.getDescription());
        addReceiptRow(detailsGrid, rowIdx++, "Payer Name", inv.getPayerName());
        addReceiptRow(detailsGrid, rowIdx++, "Payment Method", "M-PESA STK Push");
        addReceiptRow(detailsGrid, rowIdx++, "M-Pesa Ref No.", inv.getMpesaReceiptNumber());
        addReceiptRow(detailsGrid, rowIdx++, "Total Paid", "KES " + String.format("%,.2f", inv.getAmount()));

        Label lastValLabel = (Label) detailsGrid.getChildren().get(detailsGrid.getChildren().size() - 1);
        lastValLabel.setFont(Font.font("Inter", FontWeight.BOLD, 14));
        lastValLabel.setTextFill(Color.web(tm.accentGreen()));

        Separator sep = new Separator();
        Label footerMsg = new Label("This is an official system-generated electronic receipt.\nFor enquiries email: payments@judiciary.go.ke");
        footerMsg.setFont(Font.font("Inter", 10));
        footerMsg.getStyleClass().add("text-muted");
        footerMsg.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        HBox footerRow = new HBox(footerMsg); footerRow.setAlignment(Pos.CENTER);

        Button printBtn = new Button("Print Receipt");
        FontIcon printIcon = new FontIcon(Feather.PRINTER); printIcon.setIconSize(13);
        printBtn.setGraphic(printIcon);
        printBtn.setStyle("-fx-background-color: " + tm.accentBlue() + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 4; -fx-cursor: hand;");
        printBtn.setOnAction(e -> { Toast.showSuccess("Receipt sent to printer."); receiptDialog.close(); });
        HBox printRow = new HBox(printBtn); printRow.setAlignment(Pos.CENTER); printRow.setPadding(new Insets(10, 0, 0, 0));

        contentBox.getChildren().addAll(borders, branding, rHeaderRow, detailsGrid, sep, footerRow, printRow);
        receiptDialog.getDialogPane().setContent(contentBox);
        receiptDialog.showAndWait();
    }

    private void addReceiptRow(GridPane grid, int row, String label, String value) {
        Label keyLabel = new Label(label);
        keyLabel.setFont(Font.font("Inter", 12));
        keyLabel.getStyleClass().add("text-muted");
        Label valLabel = new Label(value != null ? value : "—");
        valLabel.setFont(Font.font("Inter", 12));
        valLabel.setWrapText(true);
        grid.add(keyLabel, 0, row);
        grid.add(valLabel, 1, row);
    }

    public Parent getRoot() { return root; }
}
