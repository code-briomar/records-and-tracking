package com.courttrack.ui;

import com.courttrack.dao.CaseDao;
import com.courttrack.dao.CaseInvoiceDao;
import com.courttrack.dao.PersonDao;
import com.courttrack.model.CaseInvoice;
import com.courttrack.model.CaseParticipant;
import com.courttrack.model.CourtCase;
import com.courttrack.model.Person;
import com.courttrack.repository.CaseRepository;
import com.courttrack.sync.ECitizenImportService;
import com.courttrack.sync.ECitizenImportService.ECitizenCaseImport;
import com.courttrack.sync.ECitizenImportService.ParticipantImport;
import com.courttrack.sync.PaymentReconciliationService;
import com.courttrack.util.DialogUtil;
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

public class RegistryPortalView implements PaymentReconciliationService.ReconciliationListener {
    private final VBox root;
    private final StackPane tabContentArea;
    private final Button ecitizenTabBtn;
    private final Button paymentsTabBtn;
    private final ThemeManager tm = ThemeManager.getInstance();

    // eCitizen Import Tab elements
    private ComboBox<String> presetCombo;
    private TextField searchRefField;
    private Button pullBtn;
    private ProgressIndicator importProgress;
    private VBox previewContainer;
    private ECitizenCaseImport currentImportedCase;

    // Payments Tab elements
    private TableView<CaseInvoice> invoiceTable;
    private ObservableList<CaseInvoice> invoiceList;
    private TextField filterField;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final CaseInvoiceDao invoiceDao = new CaseInvoiceDao();
    private final CaseDao caseDao = new CaseDao();
    private final PersonDao personDao = new PersonDao();
    private final Consumer<CourtCase> onViewCaseDetail;

    public RegistryPortalView(Consumer<CourtCase> onViewCaseDetail) {
        this.onViewCaseDetail = onViewCaseDetail;
        root = new VBox(0);
        root.setPadding(new Insets(24, 40, 24, 40));
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        tabContentArea = new StackPane();
        VBox.setVgrow(tabContentArea, Priority.ALWAYS);

        ecitizenTabBtn = new Button("eCitizen & Uadilifu Case Import");
        paymentsTabBtn = new Button("Fee Payments & Reconciliation");

        buildUI();
        showECitizenTab();

        // Register for real-time payment updates
        PaymentReconciliationService.getInstance().addListener(this);
    }

    private void buildUI() {
        // --- Header Section ---
        Label pageTitle = new Label("Registry & eCitizen Portal");
        pageTitle.setFont(Font.font("System", FontWeight.BOLD, 40));
        Label pageSubtitle = new Label("Pull filings from eCitizen/Uadilifu, assess fees, and reconcile M-Pesa payments.");
        pageSubtitle.getStyleClass().add("text-muted");
        pageSubtitle.setFont(Font.font("System", 14));
        VBox titleBox = new VBox(4, pageTitle, pageSubtitle);
        VBox.setMargin(titleBox, new Insets(0, 0, 20, 0));

        // --- Tab Bar ---
        HBox tabBar = new HBox(12);
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setPadding(new Insets(0, 0, 16, 0));

        ecitizenTabBtn.setOnAction(e -> showECitizenTab());
        paymentsTabBtn.setOnAction(e -> showPaymentsTab());

        tabBar.getChildren().addAll(ecitizenTabBtn, paymentsTabBtn);

        root.getChildren().addAll(titleBox, tabBar, tabContentArea);
    }

    private void updateTabButtonStyles(String activeTab) {
        String activeStyle = String.format(
            "-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;",
            tm.accentBlue()
        );
        String inactiveStyle = String.format(
            "-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;",
            tm.sidebarText(), tm.sidebarSep()
        );

        ecitizenTabBtn.setStyle("ecitizen".equals(activeTab) ? activeStyle : inactiveStyle);
        paymentsTabBtn.setStyle("payments".equals(activeTab) ? activeStyle : inactiveStyle);
    }

    public void refresh() {
        if (paymentsTabBtn.getStyle().contains(tm.accentBlue())) {
            loadInvoiceData();
        }
    }

    @Override
    public void onReconciled(CaseInvoice invoice) {
        // Run on JavaFX Thread to refresh UI if currently showing payments tab
        Platform.runLater(this::loadInvoiceData);
    }

    // ================================================================
    // ECITIZEN / UADILIFU IMPORT TAB
    // ================================================================

    private void showECitizenTab() {
        updateTabButtonStyles("ecitizen");
        tabContentArea.getChildren().clear();

        boolean dark = tm.isDark();
        String containerBg = dark ? "#ffffff08" : "#00000004";
        String borderColor = dark ? "#ffffff12" : "#00000012";

        // Search Controls Box
        presetCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Mombasa Maize (Civil dispute) - EC-2026-8902",
            "James Waweru Estate (Succession) - EC-2026-4412",
            "Republic vs Bernard Kiprop (Criminal/Uadilifu) - UAD-2026-1052"
        ));
        presetCombo.setPromptText("Select eCitizen Presets");
        presetCombo.setStyle("-fx-font-weight: bold; -fx-cursor: hand;");
        presetCombo.setPrefWidth(300);
        presetCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            if (newVal.contains("EC-2026-8902")) searchRefField.setText("EC-2026-8902");
            else if (newVal.contains("EC-2026-4412")) searchRefField.setText("EC-2026-4412");
            else if (newVal.contains("UAD-2026-1052")) searchRefField.setText("UAD-2026-1052");
        });

        searchRefField = new TextField();
        searchRefField.setPromptText("Enter eCitizen Reference No. (e.g. EC-2026-8902)");
        searchRefField.setPrefWidth(320);
        searchRefField.setStyle("-fx-background-radius: 6;");

        pullBtn = new Button("Pull Data Structure");
        FontIcon downloadIcon = new FontIcon(Feather.DOWNLOAD_CLOUD);
        downloadIcon.setIconSize(14);
        pullBtn.setGraphic(downloadIcon);
        pullBtn.getStyleClass().add("accent");
        pullBtn.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;", tm.accentBlue()));
        pullBtn.setOnAction(e -> handleECitizenPull());

        importProgress = new ProgressIndicator();
        importProgress.setPrefSize(20, 20);
        importProgress.setVisible(false);
        importProgress.setManaged(false);

        HBox controlsBox = new HBox(12, presetCombo, searchRefField, pullBtn, importProgress);
        controlsBox.setAlignment(Pos.CENTER_LEFT);
        controlsBox.setPadding(new Insets(12, 16, 12, 16));
        controlsBox.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;", containerBg, borderColor));

        previewContainer = new VBox(16);
        previewContainer.setPadding(new Insets(16, 0, 0, 0));
        VBox.setVgrow(previewContainer, Priority.ALWAYS);

        VBox layout = new VBox(12, controlsBox, previewContainer);
        VBox.setVgrow(layout, Priority.ALWAYS);

        tabContentArea.getChildren().add(layout);
        
        // Show initial hint in preview area
        showEmptyPreviewState("Enter an eCitizen application reference number above or select a preset to pull filing data from the ODPP/eCitizen gateway.");
    }

    private void showEmptyPreviewState(String text) {
        previewContainer.getChildren().clear();
        VBox box = new VBox(12);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(60, 40, 60, 40));
        box.setStyle(String.format("-fx-border-color: %s; -fx-border-style: dashed; -fx-border-radius: 8; -fx-border-width: 1.5;", tm.sidebarSep()));

        FontIcon infoIcon = new FontIcon(Feather.INFO);
        infoIcon.setIconSize(36);
        infoIcon.setIconColor(Color.web(tm.sidebarMuted()));

        Label label = new Label(text);
        label.setFont(Font.font("System", 13));
        label.setStyle("-fx-text-fill: " + tm.sidebarMuted() + ";");
        label.setWrapText(true);
        label.setMaxWidth(400);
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

        // Simulate network API delay
        new Thread(() -> {
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            
            ECitizenCaseImport retrieved = ECitizenImportService.pullFromECitizen(ref);
            
            Platform.runLater(() -> {
                pullBtn.setDisable(false);
                importProgress.setVisible(false);
                importProgress.setManaged(false);
                if (retrieved == null) {
                    Toast.showError("Application reference not found. Try 'EC-2026-8902', 'EC-2026-4412', or 'UAD-2026-1052'.");
                    showEmptyPreviewState(" FAILED: Application reference '" + ref + "' not found in external databases.");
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
        String cardBg = dark ? "#ffffff0a" : "#00000008";
        String border = dark ? "#ffffff18" : "#00000018";
        String valueColor = dark ? "#ffffffdf" : "#333333";

        // Case Summary Header Card
        Label cardTitle = new Label("INTAKE PREVIEW: " + c.getCaseNumber());
        cardTitle.setFont(Font.font("System", FontWeight.BOLD, 15));
        cardTitle.setTextFill(Color.web(tm.accentBlue()));

        GridPane summaryGrid = new GridPane();
        summaryGrid.setHgap(20);
        summaryGrid.setVgap(8);
        summaryGrid.setPadding(new Insets(10, 0, 10, 0));

        ColumnConstraints col1 = new ColumnConstraints(120);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setHgrow(Priority.ALWAYS);
        summaryGrid.getColumnConstraints().addAll(col1, col2);

        int r = 0;
        addSummaryRow(summaryGrid, r++, "Case Title", c.getCaseTitle(), valueColor);
        addSummaryRow(summaryGrid, r++, "Category / Type", c.getCaseCategory() + " — " + c.getCaseType(), valueColor);
        addSummaryRow(summaryGrid, r++, "Filing Gateway", "eCitizen Portal Sync (Ref: " + c.getReferenceNumber() + ")", valueColor);
        if (c.getProsecutionCounsel() != null) {
            addSummaryRow(summaryGrid, r++, "Prosecuting Counsel", c.getProsecutionCounsel(), valueColor);
        }
        addSummaryRow(summaryGrid, r++, "Presiding Officer", c.getJudgeName() != null ? c.getJudgeName() : "To Be Assigned", valueColor);
        addSummaryRow(summaryGrid, r++, "Summary of Claim", c.getDescription(), valueColor);
        addSummaryRow(summaryGrid, r++, "Filing Fee Assessed", "KES " + String.format("%,.2f", c.getAssessedFee()) + " (" + c.getFeeDescription() + ")", tm.accentOrange());

        VBox headerCard = new VBox(8, cardTitle, summaryGrid);
        headerCard.setPadding(new Insets(16, 20, 16, 20));
        headerCard.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;", cardBg, border));

        // Column layout for Parties & Advocates
        HBox columns = new HBox(16);
        VBox.setVgrow(columns, Priority.ALWAYS);

        // Left Side: Parties list
        VBox partiesCard = new VBox(10);
        HBox.setHgrow(partiesCard, Priority.ALWAYS);
        partiesCard.setPrefWidth(300);
        partiesCard.setPadding(new Insets(16));
        partiesCard.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;", cardBg, border));

        Label partiesHeader = new Label("Parties & Participants");
        partiesHeader.setFont(Font.font("System", FontWeight.BOLD, 14));
        partiesCard.getChildren().add(partiesHeader);

        // Right Side: Advocates list
        VBox advocatesCard = new VBox(10);
        HBox.setHgrow(advocatesCard, Priority.ALWAYS);
        advocatesCard.setPrefWidth(300);
        advocatesCard.setPadding(new Insets(16));
        advocatesCard.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;", cardBg, border));

        Label advocatesHeader = new Label("LSK Advocates & Representation");
        advocatesHeader.setFont(Font.font("System", FontWeight.BOLD, 14));
        advocatesCard.getChildren().add(advocatesHeader);

        for (ParticipantImport p : c.getParticipants()) {
            if (p.getRoleType().toLowerCase().contains("advocate")) {
                // Render Advocate Card with LSK Verified badge
                VBox advBox = new VBox(4);
                advBox.setPadding(new Insets(8, 12, 8, 12));
                advBox.setStyle(String.format("-fx-background-color: %s; -fx-background-radius: 6; -fx-border-color: %s; -fx-border-radius: 6;", dark ? "#ffffff08" : "#00000004", tm.sidebarSep()));

                Label advName = new Label("Adv. " + p.getFirstName() + " " + p.getLastName());
                advName.setFont(Font.font("System", FontWeight.BOLD, 13));

                Label advCredentials = new Label(p.getNationalId());
                advCredentials.setPadding(new Insets(2, 6, 2, 6));
                advCredentials.setFont(Font.font("System", FontWeight.BOLD, 9));
                advCredentials.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;", tm.badgeOpenBg(), tm.badgeOpenText()));

                HBox nameRow = new HBox(8, advName, advCredentials);
                nameRow.setAlignment(Pos.CENTER_LEFT);

                Label advFirm = new Label("Firm: Kamau, Kuria & Co. Advocates");
                if (p.getFirstName().contains("Jane")) advFirm.setText("Firm: Jane Mwangi & Partners");
                if (p.getFirstName().contains("David")) advFirm.setText("Firm: David Ochieng & Associates");
                advFirm.setFont(Font.font("System", 11));
                advFirm.getStyleClass().add("text-muted");

                Label advContact = new Label("Phone: " + p.getPhone() + " | Email: " + p.getEmail());
                advContact.setFont(Font.font("System", 10));
                advContact.getStyleClass().add("text-muted");

                advBox.getChildren().addAll(nameRow, advFirm, advContact);
                advocatesCard.getChildren().add(advBox);
            } else {
                // Render standard party details
                HBox pRow = new HBox(8);
                pRow.setAlignment(Pos.CENTER_LEFT);
                pRow.setPadding(new Insets(6, 10, 6, 10));
                pRow.setStyle(String.format("-fx-background-color: %s; -fx-background-radius: 6;", dark ? "#ffffff05" : "#00000003"));

                FontIcon pIcon = new FontIcon(p.getRoleType().contains("Accused") ? Feather.ALERT_CIRCLE : Feather.USER);
                pIcon.setIconSize(14);
                pIcon.setIconColor(Color.web(tm.accentBlue()));

                VBox pInfo = new VBox(2);
                Label pName = new Label(p.getFirstName() + " " + p.getLastName());
                pName.setFont(Font.font("System", FontWeight.SEMI_BOLD, 12));
                Label pMeta = new Label(p.getRoleType() + " | ID: " + p.getNationalId());
                pMeta.setFont(Font.font("System", 10));
                pMeta.getStyleClass().add("text-muted");
                pInfo.getChildren().addAll(pName, pMeta);

                pRow.getChildren().addAll(pIcon, pInfo);
                partiesCard.getChildren().add(pRow);
            }
        }

        columns.getChildren().addAll(partiesCard, advocatesCard);

        // Action Button: Save filings
        Button registerBtn = new Button("Register & File Case in System");
        registerBtn.getStyleClass().add("accent");
        FontIcon fileIcon = new FontIcon(Feather.FILE_PLUS);
        fileIcon.setIconSize(16);
        registerBtn.setGraphic(fileIcon);
        registerBtn.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 12 24; -fx-background-radius: 6; -fx-cursor: hand; -fx-font-size: 14px;", tm.accentGreen()));
        registerBtn.setOnAction(e -> handleCaseImportSave(c));

        HBox actionRow = new HBox(registerBtn);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        previewContainer.getChildren().addAll(headerCard, columns, actionRow);
    }

    private void addSummaryRow(GridPane grid, int row, String label, String value, String colorHex) {
        Label keyLabel = new Label(label);
        keyLabel.setFont(Font.font("System", 12));
        keyLabel.getStyleClass().add("text-muted");

        Label valLabel = new Label(value);
        valLabel.setFont(Font.font("System", 13));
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

            // 1. Create and insert Case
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
            
            // Accused/Plaintiff/Complainant Names
            for (ParticipantImport p : c.getParticipants()) {
                if ("Accused".equalsIgnoreCase(p.getRoleType())) {
                    courtCase.setAccusedName(p.getFirstName() + " " + p.getLastName());
                } else if ("Complainant".equalsIgnoreCase(p.getRoleType())) {
                    courtCase.setComplainantName(p.getFirstName() + " " + p.getLastName());
                }
            }

            // Save via repo (inserts + syncs)
            CaseRepository.getInstance().save(courtCase, null, null);

            // 2. Save participants & link them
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

            // 3. Auto-generate assessed court fee invoice
            CaseInvoice inv = new CaseInvoice();
            inv.setCaseId(courtCase.getCaseId());
            inv.setInvoiceNumber("INV-2026-" + (1000 + random.nextInt(9000)));
            inv.setAmount(c.getAssessedFee());
            inv.setDescription(c.getFeeDescription());
            
            // Set payer details based on Plaintiff or Accused
            String payer = c.getParticipants().get(0).getFirstName() + " " + c.getParticipants().get(0).getLastName();
            String phone = c.getParticipants().get(0).getPhone();
            inv.setPayerName(payer);
            inv.setPayerPhone(phone);
            invoiceDao.insert(inv);

            Platform.runLater(() -> {
                Toast.showSuccess("Case " + courtCase.getCaseNumber() + " successfully registered! Invoices created.");
                showECitizenTab(); // reset
                searchRefField.clear();
                presetCombo.setValue(null);
            });
        }).start();
    }

    private final java.util.Random random = new java.util.Random();

    // ================================================================
    // PAYMENTS & RECONCILIATION TAB
    // ================================================================

    private void showPaymentsTab() {
        updateTabButtonStyles("payments");
        tabContentArea.getChildren().clear();

        boolean dark = tm.isDark();
        String controlBg = dark ? "#ffffff08" : "#00000004";
        String controlBdr = dark ? "#ffffff12" : "#00000012";

        // Filter search field
        filterField = new TextField();
        filterField.setPromptText("Filter invoices by number, payer, or status...");
        filterField.setPrefWidth(300);
        filterField.setStyle("-fx-background-radius: 6;");

        // Action Buttons
        Button assessFeeBtn = new Button("Assess Court Fee");
        FontIcon plusIcon = new FontIcon(Feather.PLUS_CIRCLE);
        plusIcon.setIconSize(14);
        assessFeeBtn.setGraphic(plusIcon);
        assessFeeBtn.getStyleClass().add("accent");
        assessFeeBtn.setStyle(String.format(
            "-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;",
            tm.accentGreen()
        ));
        assessFeeBtn.setOnAction(e -> handleAssessFeeDialog());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox controlsRow = new HBox(12, filterField, spacer, assessFeeBtn);
        controlsRow.setAlignment(Pos.CENTER_LEFT);
        controlsRow.setPadding(new Insets(12, 16, 12, 16));
        controlsRow.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;", controlBg, controlBdr));
        VBox.setMargin(controlsRow, new Insets(0, 0, 16, 0));

        // Invoice TableView
        invoiceList = FXCollections.observableArrayList();
        invoiceTable = createInvoiceTableView();
        invoiceTable.setStyle("-fx-border-color: transparent;");
        VBox.setVgrow(invoiceTable, Priority.ALWAYS);

        // Filter and Sort wrapping
        FilteredList<CaseInvoice> filteredList = new FilteredList<>(invoiceList, p -> true);
        filterField.textProperty().addListener((obs, oldVal, newVal) -> {
            filteredList.setPredicate(inv -> {
                if (newVal == null || newVal.trim().isEmpty()) return true;
                String f = newVal.trim().toLowerCase();
                if (inv.getInvoiceNumber() != null && inv.getInvoiceNumber().toLowerCase().contains(f)) return true;
                if (inv.getPayerName() != null && inv.getPayerName().toLowerCase().contains(f)) return true;
                if (inv.getStatus() != null && inv.getStatus().toLowerCase().contains(f)) return true;
                if (inv.getDescription() != null && inv.getDescription().toLowerCase().contains(f)) return true;
                return false;
            });
        });

        SortedList<CaseInvoice> sortedList = new SortedList<>(filteredList);
        sortedList.comparatorProperty().bind(invoiceTable.comparatorProperty());
        invoiceTable.setItems(sortedList);

        VBox cardBody = new VBox(invoiceTable);
        cardBody.setPadding(new Insets(12, 16, 12, 16));
        VBox.setVgrow(cardBody, Priority.ALWAYS);

        String cardBg = dark ? "#ffffff0a" : "#00000008";
        String cardBorder = dark ? "#ffffff18" : "#00000018";
        VBox tableCard = new VBox(cardBody);
        tableCard.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;", cardBg, cardBorder));
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        // Set custom styling for TableView scrollbars
        Platform.runLater(() -> {
            String trackBg   = tm.isDark() ? "#1a1a1a" : "#e8e8e8";
            String thumbClr  = tm.isDark() ? "#3a3a3a" : "#b0b0b0";
            invoiceTable.lookupAll(".scroll-bar").forEach(n -> n.setStyle("-fx-background-color: transparent;"));
            invoiceTable.lookupAll(".track").forEach(n -> n.setStyle("-fx-background-color: " + trackBg + "; -fx-background-radius: 0;"));
            invoiceTable.lookupAll(".thumb").forEach(n -> n.setStyle("-fx-background-color: " + thumbClr + "; -fx-background-radius: 3;"));
        });

        VBox layout = new VBox(0, controlsRow, tableCard);
        VBox.setVgrow(layout, Priority.ALWAYS);
        tabContentArea.getChildren().add(layout);

        loadInvoiceData();
    }

    @SuppressWarnings("unchecked")
    private TableView<CaseInvoice> createInvoiceTableView() {
        TableView<CaseInvoice> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        // INVOICE NUMBER
        TableColumn<CaseInvoice, String> numCol = new TableColumn<>("INVOICE NO");
        numCol.setPrefWidth(120);
        numCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getInvoiceNumber()));
        numCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item);
                    setFont(Font.font("System", FontWeight.BOLD, 12));
                }
            }
        });

        // PAYER DETAILS
        TableColumn<CaseInvoice, String> payerCol = new TableColumn<>("PAYER NAME");
        payerCol.setPrefWidth(180);
        payerCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getPayerName()));

        // AMOUNT (KES)
        TableColumn<CaseInvoice, Double> amountCol = new TableColumn<>("AMOUNT (KES)");
        amountCol.setPrefWidth(120);
        amountCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleObjectProperty<>(cd.getValue().getAmount()));
        amountCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("%,.2f", item));
                    setFont(Font.font("System", FontWeight.BOLD, 12));
                }
            }
        });

        // DESCRIPTION
        TableColumn<CaseInvoice, String> descCol = new TableColumn<>("DESCRIPTION");
        descCol.setPrefWidth(220);
        descCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getDescription()));

        // STATUS
        TableColumn<CaseInvoice, String> statusCol = new TableColumn<>("STATUS");
        statusCol.setPrefWidth(110);
        statusCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getStatus()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            {
                badge.setFont(Font.font("System", FontWeight.BOLD, 10));
                badge.setPadding(new Insets(2, 6, 2, 6));
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    badge.setText(item.toUpperCase());
                    boolean paid = "Paid".equalsIgnoreCase(item);
                    badge.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                        paid ? tm.badgeOpenBg() : tm.badgeTrafficBg(),
                        paid ? tm.badgeOpenText() : tm.badgeTrafficText()));
                    setGraphic(badge);
                }
            }
        });

        // ACTIONS
        TableColumn<CaseInvoice, CaseInvoice> actCol = new TableColumn<>("ACTIONS");
        actCol.setPrefWidth(160);
        actCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleObjectProperty<>(cd.getValue()));
        actCol.setCellFactory(col -> new TableCell<>() {
            private final Button actBtn = new Button();
            {
                actBtn.setFont(Font.font("System", 11));
                actBtn.setPadding(new Insets(4, 10, 4, 10));
            }
            @Override
            protected void updateItem(CaseInvoice inv, boolean empty) {
                super.updateItem(inv, empty);
                if (empty || inv == null) {
                    setGraphic(null);
                } else {
                    boolean unpaid = "Unpaid".equalsIgnoreCase(inv.getStatus());
                    if (unpaid) {
                        actBtn.setText("Simulate STK");
                        actBtn.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;", tm.accentOrange()));
                        actBtn.setOnAction(e -> triggerStkSimulation(inv));
                    } else {
                        actBtn.setText("View Receipt");
                        actBtn.setStyle(String.format("-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 4; -fx-cursor: hand;", tm.sidebarText(), tm.sidebarSep()));
                        actBtn.setOnAction(e -> openElectronicReceipt(inv));
                    }
                    setGraphic(actBtn);
                }
            }
        });

        tv.getColumns().addAll(numCol, payerCol, amountCol, descCol, statusCol, actCol);
        tv.setPlaceholder(new Label("No invoices registered."));

        String altBg = tm.isDark() ? "#ffffff05" : "#00000005";
        tv.setRowFactory(tv2 -> new TableRow<CaseInvoice>() {{
            indexProperty().addListener((obs, ov, nv) ->
                setStyle(nv.intValue() % 2 != 0 ? "-fx-background-color: " + altBg + ";" : ""));
        }});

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

        // Cell factory to display Case Number + Title
        caseSelect.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(CourtCase item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.getCaseNumber() + " - " + item.getCaseTitle());
                }
            }
        });
        caseSelect.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(CourtCase item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.getCaseNumber());
                }
            }
        });

        TextField descField = new TextField();
        descField.setPromptText("Filing Fee, Certification, Mention Fee, etc.");
        
        TextField amountField = new TextField();
        amountField.setPromptText("Amount in KES (e.g. 1500)");

        TextField payerNameField = new TextField();
        payerNameField.setPromptText("Payer Full Name");

        TextField payerPhoneField = new TextField();
        payerPhoneField.setPromptText("Payer Phone Number (e.g. +254712345678)");

        // Prefill payer name when case selected
        caseSelect.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                payerNameField.setText(newV.getComplainantName() != null ? newV.getComplainantName() : newV.getCaseTitle().split("vs")[0].trim());
            }
        });

        box.getChildren().addAll(
            new Label("Link Case:"), caseSelect,
            new Label("Fee Description:"), descField,
            new Label("Amount (KES):"), amountField,
            new Label("Payer Name:"), payerNameField,
            new Label("Payer Phone (M-Pesa STK Target):"), payerPhoneField
        );

        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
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
                        Toast.showSuccess("Invoice " + inv.getInvoiceNumber() + " successfully generated.");
                        loadInvoiceData();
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

        // Add a hidden button type so JavaFX permits programmatic closing of the dialog.
        ButtonType closeType = new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE);
        spinDialog.getDialogPane().getButtonTypes().add(closeType);
        javafx.scene.Node closeBtn = spinDialog.getDialogPane().lookupButton(closeType);
        if (closeBtn != null) {
            closeBtn.setVisible(false);
            closeBtn.setManaged(false);
        }

        VBox box = new VBox(16);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(24));
        box.setPrefWidth(380);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(40, 40);

        Label title = new Label("STK Push Authorization Initiated");
        title.setFont(Font.font("System", FontWeight.BOLD, 15));

        Label statusLbl = new Label("Connecting to Safaricom Daraja API...");
        statusLbl.setFont(Font.font("System", 12));
        statusLbl.getStyleClass().add("text-muted");

        box.getChildren().addAll(spinner, title, statusLbl);
        spinDialog.getDialogPane().setContent(box);

        // STK push trigger hooks
        Runnable onStart = () -> {
            statusLbl.setText("Sending STK Push request to " + inv.getPayerPhone() + "...");
            new Thread(() -> {
                try { Thread.sleep(1200); } catch (InterruptedException ignored) {}
                Platform.runLater(() -> statusLbl.setText("STK Push delivered. Awaiting customer PIN on handset..."));
            }).start();
        };

        Runnable onComplete = () -> Platform.runLater(spinDialog::close);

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
        contentBox.setStyle(String.format("-fx-background-color: %s;", tm.isDark() ? "#1a1a1a" : "#fbfbfb"));

        // Official gold & green borders
        Region goldBar = new Region();
        goldBar.setPrefHeight(3);
        goldBar.setStyle("-fx-background-color: #c9a227;");
        Region greenBar = new Region();
        greenBar.setPrefHeight(3);
        greenBar.setStyle("-fx-background-color: #0a5c36;");
        VBox borders = new VBox(goldBar, greenBar);

        // Header
        Label repTitle = new Label("REPUBLIC OF KENYA");
        repTitle.setFont(Font.font("System", FontWeight.BOLD, 11));
        repTitle.setStyle("-fx-text-fill: #666; -fx-letter-spacing: 2px;");
        Label judTitle = new Label("THE JUDICIARY");
        judTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        VBox branding = new VBox(2, repTitle, judTitle);
        branding.setAlignment(Pos.CENTER);
        branding.setPadding(new Insets(10, 0, 10, 0));

        Label receiptHeader = new Label("ELECTRONIC RECEIPT");
        receiptHeader.setFont(Font.font("System", FontWeight.BOLD, 14));
        receiptHeader.setPadding(new Insets(6, 12, 6, 12));
        receiptHeader.setStyle("-fx-background-color: " + tm.badgeOpenBg() + "; -fx-text-fill: " + tm.badgeOpenText() + "; -fx-background-radius: 4;");
        
        HBox rHeaderRow = new HBox(receiptHeader);
        rHeaderRow.setAlignment(Pos.CENTER);

        // Grid Details
        GridPane detailsGrid = new GridPane();
        detailsGrid.setHgap(16);
        detailsGrid.setVgap(10);
        detailsGrid.setPadding(new Insets(16, 12, 16, 12));
        
        ColumnConstraints colC1 = new ColumnConstraints(120);
        ColumnConstraints colC2 = new ColumnConstraints();
        colC2.setHgrow(Priority.ALWAYS);
        detailsGrid.getColumnConstraints().addAll(colC1, colC2);

        int rowIdx = 0;
        addReceiptRow(detailsGrid, rowIdx++, "Receipt Number", inv.getReceiptNumber());
        addReceiptRow(detailsGrid, rowIdx++, "Payment Date", inv.getUpdatedAt().format(DATE_FMT));
        addReceiptRow(detailsGrid, rowIdx++, "Invoice Ref", inv.getInvoiceNumber());
        addReceiptRow(detailsGrid, rowIdx++, "Fee Description", inv.getDescription());
        addReceiptRow(detailsGrid, rowIdx++, "Payer Name", inv.getPayerName());
        addReceiptRow(detailsGrid, rowIdx++, "Payment Method", "M-PESA STK Push");
        addReceiptRow(detailsGrid, rowIdx++, "M-Pesa Ref No.", inv.getMpesaReceiptNumber());
        addReceiptRow(detailsGrid, rowIdx++, "Total Paid", "KES " + String.format("%,.2f", inv.getAmount()));

        // Make Total row Bold
        Label lastValLabel = (Label) detailsGrid.getChildren().get(detailsGrid.getChildren().size() - 1);
        lastValLabel.setFont(Font.font("System", FontWeight.BOLD, 14));
        lastValLabel.setTextFill(Color.web(tm.accentGreen()));

        Separator sep = new Separator();

        Label footerMsg = new Label("This is an official system-generated electronic receipt.\nFor enquiries email: payments@judiciary.go.ke");
        footerMsg.setFont(Font.font("System", 10));
        footerMsg.getStyleClass().add("text-muted");
        footerMsg.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        
        HBox footerRow = new HBox(footerMsg);
        footerRow.setAlignment(Pos.CENTER);

        Button printBtn = new Button("Print Receipt");
        FontIcon printIcon = new FontIcon(Feather.PRINTER);
        printIcon.setIconSize(13);
        printBtn.setGraphic(printIcon);
        printBtn.getStyleClass().add("accent");
        printBtn.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 4; -fx-cursor: hand;", tm.accentBlue()));
        printBtn.setOnAction(e -> {
            Toast.showSuccess("Receipt " + inv.getReceiptNumber() + " sent to printer spool successfully.");
            receiptDialog.close();
        });
        
        HBox printRow = new HBox(printBtn);
        printRow.setAlignment(Pos.CENTER);
        printRow.setPadding(new Insets(10, 0, 0, 0));

        contentBox.getChildren().addAll(borders, branding, rHeaderRow, detailsGrid, sep, footerRow, printRow);
        receiptDialog.getDialogPane().setContent(contentBox);
        receiptDialog.showAndWait();
    }

    private void addReceiptRow(GridPane grid, int row, String label, String value) {
        Label keyLabel = new Label(label);
        keyLabel.setFont(Font.font("System", 12));
        keyLabel.getStyleClass().add("text-muted");

        Label valLabel = new Label(value != null ? value : "—");
        valLabel.setFont(Font.font("System", 12));
        valLabel.setWrapText(true);

        grid.add(keyLabel, 0, row);
        grid.add(valLabel, 1, row);
    }

    public Parent getRoot() {
        return root;
    }
}
