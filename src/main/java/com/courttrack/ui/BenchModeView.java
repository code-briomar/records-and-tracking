package com.courttrack.ui;

import com.courttrack.dao.CaseDao;
import com.courttrack.model.CaseDocument;
import com.courttrack.model.CourtCase;
import com.courttrack.repository.CaseRepository;
import com.courttrack.util.DialogUtil;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class BenchModeView {
    private final BorderPane root;
    private final CaseDao caseDao = new CaseDao();
    private final CaseRepository caseRepo = CaseRepository.getInstance();
    private final ThemeManager tm = ThemeManager.getInstance();
    private final Consumer<CourtCase> onViewStandardDetail;
    private final Runnable onExit;

    // Cases Lists
    private final ObservableList<CourtCase> allCases = FXCollections.observableArrayList();
    private final ObservableList<CourtCase> filteredCases = FXCollections.observableArrayList();
    private CourtCase selectedCase;

    // Documents Lists
    private final ObservableList<CaseDocument> pleadings = FXCollections.observableArrayList();
    private final ObservableList<CaseDocument> orders = FXCollections.observableArrayList();

    // Toggleable Navigator Drawer
    private VBox navigatorDrawer;
    private boolean isNavigatorExpanded = false;
    private Button toggleNavigatorBtn;

    // Left Panel UI (Active Case Sheet)
    private Label caseNumLabel;
    private Label caseTitleLabel;
    private Label caseStatusLabel;
    private Label casePartiesLabel;
    private Label caseChargeLabel;
    
    // Live Decisions UI
    private ComboBox<String> statusSelect;
    private TextArea minuteNotesArea;
    
    // Document Selectors (ComboBoxes integrated into Title Bars)
    private ComboBox<CaseDocument> pleadingSelector;
    private ComboBox<CaseDocument> orderSelector;
    
    // Document Readers UI
    private VBox pleadingReader;
    private VBox orderReader;
    private Label pleadingReaderTitle;
    private Label pleadingReaderMeta;
    private Label orderReaderTitle;
    private Label orderReaderMeta;
    
    // Selectable/Copy-pasteable TextAreas styled like paper
    private TextArea pleadingReaderArea;
    private TextArea orderReaderArea;

    private CaseDocument activePleadingDoc;
    private CaseDocument activeOrderDoc;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    public BenchModeView(Consumer<CourtCase> onViewStandardDetail, Runnable onExit) {
        this.onViewStandardDetail = onViewStandardDetail;
        this.onExit = onExit;
        this.root = new BorderPane();
        
        buildUI();
        loadAllCases();
    }

    public Parent getRoot() {
        return root;
    }

    public void refresh() {
        loadAllCases();
    }

    public void setSelectedCase(CourtCase courtCase) {
        this.selectedCase = courtCase;
        if (courtCase != null) {
            selectCase(courtCase);
        }
    }

    private void buildUI() {
        // --- Top Bar ---
        HBox topBar = new HBox(16);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(12, 24, 12, 24));
        topBar.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: transparent transparent %s transparent;
            -fx-border-width: 0 0 1 0;
        """, tm.sidebarBg(), tm.sidebarSep()));

        // Toggle Drawer Button
        toggleNavigatorBtn = new Button();
        FontIcon listIcon = new FontIcon(Feather.LIST);
        listIcon.setIconSize(16);
        listIcon.setIconColor(Color.web(tm.sidebarMuted()));
        toggleNavigatorBtn.setGraphic(listIcon);
        toggleNavigatorBtn.setStyle("""
            -fx-background-color: transparent;
            -fx-cursor: hand;
            -fx-padding: 6;
        """);
        toggleNavigatorBtn.setTooltip(new Tooltip("Toggle Cause List / Search"));
        toggleNavigatorBtn.setOnAction(e -> toggleNavigatorDrawer());

        FontIcon shieldIcon = new FontIcon(Feather.SHIELD);
        shieldIcon.setIconSize(18);
        shieldIcon.setIconColor(Color.web(tm.accentPurple()));

        Label titleLabel = new Label("Bench Mode Dashboard");
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 15));
        titleLabel.setTextFill(Color.web(tm.sidebarText()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button exitBtn = new Button("Exit Bench Mode");
        FontIcon exitIcon = new FontIcon(Feather.X);
        exitIcon.setIconSize(14);
        exitIcon.setIconColor(Color.web(tm.accentRed()));
        exitBtn.setGraphic(exitIcon);
        exitBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-text-fill: %s;
            -fx-cursor: hand;
        """, tm.sidebarSep(), tm.sidebarText()));
        exitBtn.setOnAction(e -> onExit.run());

        topBar.getChildren().addAll(toggleNavigatorBtn, shieldIcon, titleLabel, spacer, exitBtn);
        root.setTop(topBar);

        // --- Center HBox (Navigator Drawer + 3-Column SplitPane) ---
        HBox centerWrapper = new HBox(0);
        VBox.setVgrow(centerWrapper, Priority.ALWAYS);

        // 1. Collapsible Navigator Drawer
        navigatorDrawer = buildNavigatorDrawer();
        navigatorDrawer.setVisible(isNavigatorExpanded);
        navigatorDrawer.setManaged(isNavigatorExpanded);

        // 2. Three-Column Workspace SplitPane
        SplitPane workSplit = new SplitPane();
        workSplit.setDividerPositions(0.32, 0.66);
        HBox.setHgrow(workSplit, Priority.ALWAYS);

        // Column 1: Case Details & Bench Minutes
        VBox caseSheet = buildCaseSheet();
        caseSheet.setMinWidth(300);

        // Column 2: Pleadings Viewer (Dropdown Title + Sheet)
        VBox pleadingsPane = buildPleadingsPane();
        pleadingsPane.setMinWidth(320);

        // Column 3: Orders Viewer (Dropdown Title + Sheet)
        VBox ordersPane = buildOrdersPane();
        ordersPane.setMinWidth(320);

        workSplit.getItems().addAll(caseSheet, pleadingsPane, ordersPane);
        
        centerWrapper.getChildren().addAll(navigatorDrawer, workSplit);
        root.setCenter(centerWrapper);
        
        // Setup Drag & Drop Handlers on the Reader Sheets
        setupDragAndDrop(pleadingReader, "Pleading");
        setupDragAndDrop(orderReader, "Order");
        
        applyThemeStyles();
        
        // Listen to theme change
        tm.darkModeProperty().addListener((obs, oldVal, newVal) -> applyThemeStyles());
    }

    private void applyThemeStyles() {
        String bg = tm.isDark() ? "#141414" : "#f5f5f5";
        root.setStyle("-fx-background-color: " + bg + ";");
        
        // Default reader styles (Georgia paper look)
        applyDefaultReaderStyle(pleadingReader, pleadingReaderArea);
        applyDefaultReaderStyle(orderReader, orderReaderArea);
    }

    private void applyDefaultReaderStyle(VBox readerNode, TextArea area) {
        String paperBg = tm.isDark() ? "#1d1d1a" : "#fdfcf7";
        String paperBorder = tm.isDark() ? "#3c3a35" : "#e5e2d5";
        String paperText = tm.isDark() ? "#d6cebe" : "#3c3a36";
        
        readerNode.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: %s;
            -fx-border-width: 1;
            -fx-border-style: solid;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 20;
        """, paperBg, paperBorder));
        
        if (area != null) {
            area.setStyle(String.format("""
                -fx-background-color: transparent;
                -fx-background-insets: 0;
                -fx-background: transparent;
                -fx-control-inner-background: %s;
                -fx-text-fill: %s;
                -fx-font-family: 'Georgia', 'Times New Roman', serif;
                -fx-font-size: 13.5px;
                -fx-line-spacing: 1.4em;
                -fx-border-width: 0;
                -fx-border-color: transparent;
                -fx-focus-color: transparent;
                -fx-faint-focus-color: transparent;
            """, paperBg, paperText));
        }
        
        if (readerNode == pleadingReader) {
            pleadingReaderTitle.setTextFill(Color.web(tm.isDark() ? "#ffffff" : "#000000"));
        } else {
            orderReaderTitle.setTextFill(Color.web(tm.isDark() ? "#ffffff" : "#000000"));
        }
    }

    private void toggleNavigatorDrawer() {
        isNavigatorExpanded = !isNavigatorExpanded;
        navigatorDrawer.setVisible(isNavigatorExpanded);
        navigatorDrawer.setManaged(isNavigatorExpanded);
        
        // Highlight active toggle state
        if (isNavigatorExpanded) {
            toggleNavigatorBtn.setStyle(String.format("-fx-background-color: %s; -fx-background-radius: 4; -fx-padding: 6;", tm.sidebarActive()));
        } else {
            toggleNavigatorBtn.setStyle("-fx-background-color: transparent; -fx-padding: 6;");
        }
    }

    private VBox buildNavigatorDrawer() {
        VBox drawer = new VBox(10);
        drawer.setPadding(new Insets(14));
        drawer.setPrefWidth(240);
        drawer.setMinWidth(240);
        drawer.setMaxWidth(240);
        drawer.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: transparent %s transparent transparent;
            -fx-border-width: 0 1 0 0;
        """, tm.sidebarBg(), tm.sidebarSep()));

        Label title = new Label("Cause List / Search");
        title.setFont(Font.font("System", FontWeight.BOLD, 12));
        title.setTextFill(Color.web(tm.sidebarText()));

        TextField search = new TextField();
        search.setPromptText("Search case file...");
        search.textProperty().addListener((obs, oldVal, newVal) -> filterCases(newVal));

        ListView<CourtCase> lv = new ListView<>(filteredCases);
        VBox.setVgrow(lv, Priority.ALWAYS);
        lv.setCellFactory(c -> new ListCell<>() {
            @Override
            protected void updateItem(CourtCase item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    VBox cellBox = new VBox(2);
                    Label num = new Label(item.getCaseNumber());
                    num.setFont(Font.font("System", FontWeight.BOLD, 11));
                    
                    String partyText = item.getAccusedName() != null ? item.getAccusedName() : "No Party";
                    if (partyText.length() > 24) partyText = partyText.substring(0, 22) + "...";
                    Label party = new Label(partyText);
                    party.setFont(Font.font("System", 10));
                    party.getStyleClass().add("text-muted");
                    
                    cellBox.getChildren().addAll(num, party);
                    setGraphic(cellBox);
                }
            }
        });
        
        lv.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                selectCase(newVal);
            }
        });
        
        drawer.getChildren().addAll(title, search, lv);
        return drawer;
    }

    private VBox buildCaseSheet() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(16));
        box.setStyle(String.format("-fx-background-color: %s;", tm.isDark() ? "#191919" : "#fafafa"));

        // Case Ledger Card
        VBox infoCard = new VBox(8);
        infoCard.setPadding(new Insets(14));
        infoCard.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
        """, tm.isDark() ? "#222222" : "#ffffff", tm.isDark() ? "#2d2d2d" : "#e0e0e0"));

        Label labelCaseFile = new Label("CASE FILE LEDGER");
        labelCaseFile.setFont(Font.font("System", FontWeight.BOLD, 10));
        labelCaseFile.setTextFill(Color.web(tm.accentBlue()));

        caseNumLabel = new Label("Select a case file");
        caseNumLabel.setFont(Font.font("System", FontWeight.BOLD, 18));
        caseNumLabel.setWrapText(true);

        caseTitleLabel = new Label("Load a case from the Cause List.");
        caseTitleLabel.setFont(Font.font("System", 12));
        caseTitleLabel.setWrapText(true);
        caseTitleLabel.getStyleClass().add("text-muted");

        caseStatusLabel = new Label();
        caseStatusLabel.setFont(Font.font("System", FontWeight.BOLD, 11));

        casePartiesLabel = new Label();
        casePartiesLabel.setFont(Font.font("System", 12));
        casePartiesLabel.setWrapText(true);

        caseChargeLabel = new Label();
        caseChargeLabel.setFont(Font.font("System", 11));
        caseChargeLabel.setWrapText(true);

        Hyperlink stdLink = new Hyperlink("View Full Case File");
        stdLink.setFont(Font.font("System", 11));
        stdLink.setOnAction(e -> {
            if (selectedCase != null && onViewStandardDetail != null) {
                onViewStandardDetail.accept(selectedCase);
            }
        });

        infoCard.getChildren().addAll(labelCaseFile, caseNumLabel, caseTitleLabel, caseStatusLabel, casePartiesLabel, caseChargeLabel, stdLink);

        // Bench Minutes Form
        VBox notesCard = new VBox(10);
        VBox.setVgrow(notesCard, Priority.ALWAYS);
        notesCard.setPadding(new Insets(14));
        notesCard.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
        """, tm.isDark() ? "#222222" : "#ffffff", tm.isDark() ? "#2d2d2d" : "#e0e0e0"));

        Label notesTitle = new Label("COURT MINUTES & OUTCOMES");
        notesTitle.setFont(Font.font("System", FontWeight.BOLD, 10));
        notesTitle.setTextFill(Color.web(tm.accentOrange()));

        Label statusLbl = new Label("Hearing Outcome / Stage:");
        statusLbl.setFont(Font.font("System", 11));
        statusSelect = new ComboBox<>(FXCollections.observableArrayList(
                "Registered", "Mention", "Hearing", "Ruling", "Appeal", "Closed"
        ));
        statusSelect.setMaxWidth(Double.MAX_VALUE);

        Label notesLbl = new Label("Bench Minutes Notes:");
        notesLbl.setFont(Font.font("System", 11));
        
        minuteNotesArea = new TextArea();
        minuteNotesArea.setPromptText("Type notes from today's hearing proceedings...");
        minuteNotesArea.setWrapText(true);
        VBox.setVgrow(minuteNotesArea, Priority.ALWAYS);

        Button recordBtn = new Button("Record Outcome");
        recordBtn.getStyleClass().add("accent");
        recordBtn.setMaxWidth(Double.MAX_VALUE);
        recordBtn.setOnAction(e -> logBenchTransition());

        notesCard.getChildren().addAll(notesTitle, statusLbl, statusSelect, notesLbl, minuteNotesArea, recordBtn);

        box.getChildren().addAll(infoCard, notesCard);
        return box;
    }

    private VBox buildPleadingsPane() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(16));

        // Selector Title Bar
        HBox selectorRow = new HBox(4);
        selectorRow.setAlignment(Pos.CENTER_LEFT);
        
        pleadingSelector = new ComboBox<>();
        pleadingSelector.setPromptText("No pleadings");
        pleadingSelector.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(pleadingSelector, Priority.ALWAYS);
        pleadingSelector.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(CaseDocument item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.getName().toLowerCase().endsWith(".pdf") ? "📕 " + item.getName() : "📄 " + item.getName());
                }
            }
        });
        pleadingSelector.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(CaseDocument item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText("Select Pleading");
                } else {
                    setText(item.getName().toLowerCase().endsWith(".pdf") ? "📕 " + item.getName() : "📄 " + item.getName());
                }
            }
        });
        pleadingSelector.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                loadPleadingContent(newVal);
            }
        });

        // Write Pleading Button
        Button addPleadingBtn = new Button();
        FontIcon plusIcon = new FontIcon(Feather.PLUS);
        plusIcon.setIconSize(13);
        plusIcon.setIconColor(Color.web(tm.accentBlue()));
        addPleadingBtn.setGraphic(plusIcon);
        addPleadingBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;");
        addPleadingBtn.setTooltip(new Tooltip("Write/Draft Pleading"));
        addPleadingBtn.setOnAction(e -> openAddDocumentDialog("Pleading"));

        // Upload PDF Button
        Button uploadPdfBtn = new Button();
        FontIcon clipIcon = new FontIcon(Feather.PAPERCLIP);
        clipIcon.setIconSize(13);
        clipIcon.setIconColor(Color.web(tm.accentBlue()));
        uploadPdfBtn.setGraphic(clipIcon);
        uploadPdfBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;");
        uploadPdfBtn.setTooltip(new Tooltip("Pick & Upload PDF Pleading"));
        uploadPdfBtn.setOnAction(e -> openPdfFileChooser("Pleading"));

        selectorRow.getChildren().addAll(pleadingSelector, addPleadingBtn, uploadPdfBtn);

        // Reader Sheet
        pleadingReader = new VBox(10);
        VBox.setVgrow(pleadingReader, Priority.ALWAYS);

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        pleadingReaderTitle = new Label("No Document Selected");
        pleadingReaderTitle.setFont(Font.font("System", FontWeight.BOLD, 14));
        pleadingReaderTitle.setWrapText(true);
        HBox.setHgrow(pleadingReaderTitle, Priority.ALWAYS);

        Button copyPleadingBtn = new Button();
        FontIcon copyIcon = new FontIcon(Feather.COPY);
        copyIcon.setIconSize(13);
        copyIcon.setIconColor(Color.web(tm.accentBlue()));
        copyPleadingBtn.setGraphic(copyIcon);
        copyPleadingBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4;");
        copyPleadingBtn.setTooltip(new Tooltip("Copy text to clipboard"));
        copyPleadingBtn.setOnAction(e -> copyTextAreaToClipboard(pleadingReaderArea, "Pleading"));

        titleRow.getChildren().addAll(pleadingReaderTitle, copyPleadingBtn);

        pleadingReaderMeta = new Label();
        pleadingReaderMeta.setFont(Font.font("System", 10));
        pleadingReaderMeta.getStyleClass().add("text-muted");

        Separator sep = new Separator();

        // Read-only selectable copy-pasteable TextArea
        pleadingReaderArea = new TextArea("Select a pleading from the dropdown or Drag-and-Drop a PDF file here.");
        pleadingReaderArea.setEditable(false);
        pleadingReaderArea.setWrapText(true);
        VBox.setVgrow(pleadingReaderArea, Priority.ALWAYS);

        pleadingReader.getChildren().addAll(titleRow, pleadingReaderMeta, sep, pleadingReaderArea);

        box.getChildren().addAll(selectorRow, pleadingReader);
        return box;
    }

    private VBox buildOrdersPane() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(16));

        // Selector Title Bar
        HBox selectorRow = new HBox(4);
        selectorRow.setAlignment(Pos.CENTER_LEFT);

        orderSelector = new ComboBox<>();
        orderSelector.setPromptText("No orders");
        orderSelector.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(orderSelector, Priority.ALWAYS);
        orderSelector.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(CaseDocument item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.getName().toLowerCase().endsWith(".pdf") ? "📕 " + item.getName() : "⚖️ " + item.getName());
                }
            }
        });
        orderSelector.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(CaseDocument item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText("Select Order");
                } else {
                    setText(item.getName().toLowerCase().endsWith(".pdf") ? "📕 " + item.getName() : "⚖️ " + item.getName());
                }
            }
        });
        orderSelector.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                loadOrderContent(newVal);
            }
        });

        // Write/Draft Order Button
        Button addOrderBtn = new Button();
        FontIcon plusIcon = new FontIcon(Feather.PLUS);
        plusIcon.setIconSize(13);
        plusIcon.setIconColor(Color.web(tm.accentOrange()));
        addOrderBtn.setGraphic(plusIcon);
        addOrderBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;");
        addOrderBtn.setTooltip(new Tooltip("Draft Order / Ruling"));
        addOrderBtn.setOnAction(e -> openAddDocumentDialog("Order"));

        // Upload PDF Button
        Button uploadPdfBtn = new Button();
        FontIcon clipIcon = new FontIcon(Feather.PAPERCLIP);
        clipIcon.setIconSize(13);
        clipIcon.setIconColor(Color.web(tm.accentOrange()));
        uploadPdfBtn.setGraphic(clipIcon);
        uploadPdfBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;");
        uploadPdfBtn.setTooltip(new Tooltip("Pick & Upload PDF Order"));
        uploadPdfBtn.setOnAction(e -> openPdfFileChooser("Order"));

        selectorRow.getChildren().addAll(orderSelector, addOrderBtn, uploadPdfBtn);

        // Reader Sheet
        orderReader = new VBox(10);
        VBox.setVgrow(orderReader, Priority.ALWAYS);

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        orderReaderTitle = new Label("No Document Selected");
        orderReaderTitle.setFont(Font.font("System", FontWeight.BOLD, 14));
        orderReaderTitle.setWrapText(true);
        HBox.setHgrow(orderReaderTitle, Priority.ALWAYS);

        Button copyOrderBtn = new Button();
        FontIcon copyIcon = new FontIcon(Feather.COPY);
        copyIcon.setIconSize(13);
        copyIcon.setIconColor(Color.web(tm.accentOrange()));
        copyOrderBtn.setGraphic(copyIcon);
        copyOrderBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4;");
        copyOrderBtn.setTooltip(new Tooltip("Copy text to clipboard"));
        copyOrderBtn.setOnAction(e -> copyTextAreaToClipboard(orderReaderArea, "Order"));

        titleRow.getChildren().addAll(orderReaderTitle, copyOrderBtn);

        orderReaderMeta = new Label();
        orderReaderMeta.setFont(Font.font("System", 10));
        orderReaderMeta.getStyleClass().add("text-muted");

        Separator sep = new Separator();

        // Read-only selectable copy-pasteable TextArea
        orderReaderArea = new TextArea("Select an order from the dropdown or Drag-and-Drop a PDF file here.");
        orderReaderArea.setEditable(false);
        orderReaderArea.setWrapText(true);
        VBox.setVgrow(orderReaderArea, Priority.ALWAYS);

        orderReader.getChildren().addAll(titleRow, orderReaderMeta, sep, orderReaderArea);

        box.getChildren().addAll(selectorRow, orderReader);
        return box;
    }

    private void loadAllCases() {
        caseRepo.getAll(cases -> Platform.runLater(() -> {
            allCases.setAll(cases);
            filterCases(null);
            
            if (selectedCase != null) {
                CourtCase current = cases.stream()
                        .filter(c -> c.getCaseId().equals(selectedCase.getCaseId()))
                        .findFirst()
                        .orElse(null);
                if (current != null) {
                    selectCase(current);
                    return;
                }
            }
            
            if (!filteredCases.isEmpty()) {
                selectCase(filteredCases.get(0));
            }
        }));
    }

    private void filterCases(String query) {
        if (query == null || query.isBlank()) {
            filteredCases.setAll(allCases);
        } else {
            String lower = query.toLowerCase();
            List<CourtCase> filtered = allCases.stream()
                    .filter(c -> c.getCaseNumber().toLowerCase().contains(lower) 
                              || (c.getCaseTitle() != null && c.getCaseTitle().toLowerCase().contains(lower)))
                    .collect(Collectors.toList());
            filteredCases.setAll(filtered);
        }
    }

    private void selectCase(CourtCase c) {
        this.selectedCase = c;
        Platform.runLater(() -> {
            caseNumLabel.setText(c.getCaseNumber());
            caseTitleLabel.setText(c.getCaseTitle() != null ? c.getCaseTitle() : "No Title");
            
            String status = com.courttrack.util.WorkflowPredefs.mapStatus(c.getCaseStatus());
            caseStatusLabel.setText(status.toUpperCase());
            boolean isOpen = !"Closed".equalsIgnoreCase(status);
            caseStatusLabel.setStyle(String.format("-fx-text-fill: %s;", isOpen ? tm.accentGreen() : tm.accentRed()));
            
            String parties = String.format("Complainant: %s\nAccused: %s", 
                    or(c.getComplainantName()), or(c.getAccusedName()));
            casePartiesLabel.setText(parties);
            
            caseChargeLabel.setText("Charges: " + or(c.getChargeParticulars()));
            
            statusSelect.setValue(status);
            minuteNotesArea.clear();
            
            loadCaseDocuments(c.getCaseId());
        });
    }

    private void loadCaseDocuments(String caseId) {
        new Thread(() -> {
            List<CaseDocument> docs = caseDao.getDocuments(caseId);
            if (docs.isEmpty()) {
                // Auto seed mock documents for realistic court look
                seedMockDocuments(caseId);
                docs = caseDao.getDocuments(caseId);
            }
            
            List<CaseDocument> pleadingsList = new ArrayList<>();
            List<CaseDocument> ordersList = new ArrayList<>();
            
            for (CaseDocument d : docs) {
                String name = d.getName().toLowerCase();
                if (name.contains("order") || name.contains("ruling") || name.contains("warrant") || name.contains("directions")) {
                    ordersList.add(d);
                } else {
                    pleadingsList.add(d);
                }
            }
            
            final List<CaseDocument> finalPleadings = pleadingsList;
            final List<CaseDocument> finalOrders = ordersList;
            
            Platform.runLater(() -> {
                pleadings.setAll(finalPleadings);
                orders.setAll(finalOrders);
                
                pleadingSelector.setItems(pleadings);
                orderSelector.setItems(orders);
                
                if (!pleadings.isEmpty()) {
                    pleadingSelector.getSelectionModel().select(0);
                } else {
                    clearPleadingReader();
                }
                
                if (!orders.isEmpty()) {
                    orderSelector.getSelectionModel().select(0);
                } else {
                    clearOrderReader();
                }
            });
        }).start();
    }

    private void loadPleadingContent(CaseDocument doc) {
        String name = doc.getName().toLowerCase();
        boolean isPdf = name.endsWith(".pdf") || "application/pdf".equalsIgnoreCase(doc.getMimeType());
        
        pleadingReaderTitle.setText(doc.getName());
        String dateStr = doc.getUploadDate() != null ? doc.getUploadDate().format(DATE_FMT) : "Unknown Date";
        
        activePleadingDoc = doc;
        
        if (isPdf) {
            pleadingReaderMeta.setText("Extracting PDF text...");
            pleadingReaderArea.setText("Extracting text from PDF, please wait...");
            
            new Thread(() -> {
                try (PDDocument pdfDoc = PDDocument.load(new File(doc.getLocalPath()))) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    String extractedText = stripper.getText(pdfDoc);
                    
                    Platform.runLater(() -> {
                        pleadingReaderMeta.setText(String.format("Filed on %s | PDF Document (Selectable Text)", dateStr));
                        pleadingReaderArea.setText(extractedText);
                        pleadingReaderArea.setScrollTop(0);
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    Platform.runLater(() -> {
                        pleadingReaderMeta.setText("Error loading PDF");
                        pleadingReaderArea.setText("Failed to extract text from PDF: " + e.getMessage());
                    });
                }
            }).start();
        } else {
            new Thread(() -> {
                String text = readDocumentFile(doc);
                Platform.runLater(() -> {
                    pleadingReaderMeta.setText(String.format("Filed on %s | Size: %.1f KB", dateStr, doc.getFileSize() / 1024.0));
                    pleadingReaderArea.setText(text);
                    pleadingReaderArea.setScrollTop(0);
                });
            }).start();
        }
    }

    private void loadOrderContent(CaseDocument doc) {
        String name = doc.getName().toLowerCase();
        boolean isPdf = name.endsWith(".pdf") || "application/pdf".equalsIgnoreCase(doc.getMimeType());
        
        orderReaderTitle.setText(doc.getName());
        String dateStr = doc.getUploadDate() != null ? doc.getUploadDate().format(DATE_FMT) : "Unknown Date";
        
        activeOrderDoc = doc;
        
        if (isPdf) {
            orderReaderMeta.setText("Extracting PDF text...");
            orderReaderArea.setText("Extracting text from PDF, please wait...");
            
            new Thread(() -> {
                try (PDDocument pdfDoc = PDDocument.load(new File(doc.getLocalPath()))) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    String extractedText = stripper.getText(pdfDoc);
                    
                    Platform.runLater(() -> {
                        orderReaderMeta.setText(String.format("Issued on %s | PDF Document (Selectable Text)", dateStr));
                        orderReaderArea.setText(extractedText);
                        orderReaderArea.setScrollTop(0);
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    Platform.runLater(() -> {
                        orderReaderMeta.setText("Error loading PDF");
                        orderReaderArea.setText("Failed to extract text from PDF: " + e.getMessage());
                    });
                }
            }).start();
        } else {
            new Thread(() -> {
                String text = readDocumentFile(doc);
                Platform.runLater(() -> {
                    orderReaderMeta.setText(String.format("Issued on %s | Size: %.1f KB", dateStr, doc.getFileSize() / 1024.0));
                    orderReaderArea.setText(text);
                    orderReaderArea.setScrollTop(0);
                });
            }).start();
        }
    }

    private void clearPleadingReader() {
        pleadingReaderTitle.setText("No Pleading Selected");
        pleadingReaderMeta.setText("");
        pleadingReaderArea.setText("No pleadings are available for this case.");
        activePleadingDoc = null;
    }

    private void clearOrderReader() {
        orderReaderTitle.setText("No Order Selected");
        orderReaderMeta.setText("");
        orderReaderArea.setText("No past orders are available for this case.");
        activeOrderDoc = null;
    }

    private String readDocumentFile(CaseDocument doc) {
        if (doc.getLocalPath() == null || doc.getLocalPath().isBlank()) {
            return "Document has no file associated with it.";
        }
        
        Path path = Path.of(doc.getLocalPath());
        if (Files.exists(path)) {
            try {
                return Files.readString(path);
            } catch (IOException e) {
                return "Error reading document content: " + e.getMessage();
            }
        }
        return "Document file could not be found locally.\nPath: " + doc.getLocalPath();
    }

    private void logBenchTransition() {
        if (selectedCase == null) return;
        
        String newStatus = statusSelect.getValue();
        String notes = minuteNotesArea.getText();
        if (notes == null || notes.isBlank()) {
            notes = "Bench updates recorded at hearing.";
        }
        
        caseRepo.transitionStatus(selectedCase.getCaseId(), newStatus, notes, () -> {
            Platform.runLater(() -> {
                Toast.showSuccess("Recorded decision successfully!");
                minuteNotesArea.clear();
                caseRepo.getById(selectedCase.getCaseId(), refreshed -> {
                    if (refreshed != null) {
                        Platform.runLater(() -> selectCase(refreshed));
                    }
                });
            });
        });
    }

    private void openPdfFileChooser(String classification) {
        if (selectedCase == null) {
            Alert alert = new Alert(Alert.AlertType.WARNING, "Please select a case first.");
            DialogUtil.applyIcon(alert);
            alert.showAndWait();
            return;
        }

        javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
        fileChooser.setTitle("Upload PDF Document (" + classification + ")");
        fileChooser.getExtensionFilters().add(
                new javafx.stage.FileChooser.ExtensionFilter("PDF Files (*.pdf)", "*.pdf")
        );

        javafx.stage.Stage stage = (javafx.stage.Stage) root.getScene().getWindow();
        File file = fileChooser.showOpenDialog(stage);
        if (file != null) {
            importPdfFile(file, classification);
        }
    }

    private void importPdfFile(File file, String classification) {
        if (selectedCase == null) return;

        new Thread(() -> {
            try {
                String dataDir = com.courttrack.db.DatabaseManager.getDataDir();
                Path docDir = Path.of(dataDir, "documents");
                Files.createDirectories(docDir);

                String docId = UUID.randomUUID().toString();
                Path filePath = docDir.resolve(docId + ".pdf");
                
                Files.copy(file.toPath(), filePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

                CaseDocument doc = new CaseDocument(docId);
                doc.setCaseId(selectedCase.getCaseId());
                doc.setName(file.getName());
                doc.setMimeType("application/pdf");
                doc.setLocalPath(filePath.toString());
                doc.setFileSize(Files.size(filePath));
                doc.setUploadedBy("Hon. Judge");

                caseDao.insertDocument(doc);
                Platform.runLater(() -> {
                    Toast.showSuccess("PDF Imported Successfully!");
                    loadCaseDocuments(selectedCase.getCaseId());
                });
            } catch (IOException ex) {
                Platform.runLater(() -> {
                    Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to import PDF file: " + ex.getMessage());
                    DialogUtil.applyIcon(alert);
                    alert.showAndWait();
                });
            }
        }).start();
    }

    private void setupDragAndDrop(VBox readerNode, String classification) {
        readerNode.setOnDragOver(event -> {
            if (selectedCase == null) return;
            if (event.getGestureSource() != readerNode && event.getDragboard().hasFiles()) {
                boolean hasPdf = event.getDragboard().getFiles().stream()
                        .anyMatch(file -> file.getName().toLowerCase().endsWith(".pdf"));
                if (hasPdf) {
                    event.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
                    
                    // Show dashed highlighted border on drag over
                    String paperBg = tm.isDark() ? "#1d1d1a" : "#fdfcf7";
                    String borderAccent = classification.equals("Pleading") ? tm.accentBlue() : tm.accentOrange();
                    readerNode.setStyle(String.format("""
                        -fx-background-color: %s;
                        -fx-border-color: %s;
                        -fx-border-width: 2;
                        -fx-border-style: dashed;
                        -fx-border-radius: 6;
                        -fx-background-radius: 6;
                        -fx-padding: 20;
                    """, paperBg, borderAccent));
                }
            }
            event.consume();
        });

        readerNode.setOnDragExited(event -> {
            // Restore normal style on drag exit
            applyThemeStyles();
            event.consume();
        });

        readerNode.setOnDragDropped(event -> {
            var db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles() && selectedCase != null) {
                var pdfFiles = db.getFiles().stream()
                        .filter(file -> file.getName().toLowerCase().endsWith(".pdf"))
                        .toList();
                if (!pdfFiles.isEmpty()) {
                    importPdfFile(pdfFiles.get(0), classification);
                    success = true;
                }
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    private void openAddDocumentDialog(String defaultType) {
        if (selectedCase == null) {
            Alert alert = new Alert(Alert.AlertType.WARNING, "Please select a case first.");
            DialogUtil.applyIcon(alert);
            alert.showAndWait();
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Write Document / Order");
        dialog.setHeaderText("Add document to Case File: " + selectedCase.getCaseNumber());
        DialogUtil.applyIcon(dialog);

        VBox content = new VBox(12);
        content.setPadding(new Insets(16));
        content.setPrefWidth(550);

        Label titleLabel = new Label("Document Title *");
        TextField titleField = new TextField();
        titleField.setPromptText(defaultType.equals("Pleading") ? "e.g. Defendant Statement of Defense" : "e.g. Adjournment Order");

        Label typeLabel = new Label("Classification");
        ToggleGroup group = new ToggleGroup();
        RadioButton r1 = new RadioButton("Pleading (Center Pane)");
        r1.setToggleGroup(group);
        RadioButton r2 = new RadioButton("Order / Ruling (Right Pane)");
        r2.setToggleGroup(group);
        if (defaultType.equals("Pleading")) {
            r1.setSelected(true);
        } else {
            r2.setSelected(true);
        }

        HBox typeRow = new HBox(16, r1, r2);

        Label bodyLabel = new Label("Content Text (Georgia Serif Typography) *");
        TextArea bodyArea = new TextArea();
        bodyArea.setPromptText("Type document text content here...");
        bodyArea.setPrefRowCount(14);
        bodyArea.setFont(Font.font("Georgia", 13));
        bodyArea.setWrapText(true);

        content.getChildren().addAll(titleLabel, titleField, typeLabel, typeRow, bodyLabel, bodyArea);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Save to Case File");

        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            if (titleField.getText().isBlank() || bodyArea.getText().isBlank()) {
                Alert alert = new Alert(Alert.AlertType.WARNING, "Please fill in all required fields (*).");
                DialogUtil.applyIcon(alert);
                alert.showAndWait();
                e.consume();
            }
        });

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                String docName = titleField.getText();
                if (r2.isSelected()) {
                    String lower = docName.toLowerCase();
                    if (!lower.contains("order") && !lower.contains("ruling") && !lower.contains("directions")) {
                        docName = docName + " Order";
                    }
                }
                
                String docText = bodyArea.getText();
                final String finalName = docName;
                
                new Thread(() -> {
                    try {
                        String dataDir = com.courttrack.db.DatabaseManager.getDataDir();
                        Path docDir = Path.of(dataDir, "documents");
                        Files.createDirectories(docDir);

                        String docId = UUID.randomUUID().toString();
                        Path filePath = docDir.resolve(docId + ".txt");
                        
                        String styledText = String.format("""
                            IN THE REPUBLIC OF KENYA
                            IN THE MAGISTRATES COURT AT KILUNGU
                            CASE NO: %s
                            
                            %s
                            
                            %s
                            """, 
                            selectedCase.getCaseNumber(), 
                            finalName.toUpperCase(), 
                            docText
                        );
                        
                        Files.writeString(filePath, styledText);

                        CaseDocument doc = new CaseDocument(docId);
                        doc.setCaseId(selectedCase.getCaseId());
                        doc.setName(finalName);
                        doc.setMimeType("text/plain");
                        doc.setLocalPath(filePath.toString());
                        doc.setFileSize(Files.size(filePath));
                        doc.setUploadedBy("Hon. Judge");

                        caseDao.insertDocument(doc);
                        Platform.runLater(() -> {
                            Toast.showSuccess("Document added successfully!");
                            loadCaseDocuments(selectedCase.getCaseId());
                        });
                    } catch (IOException ex) {
                        Platform.runLater(() -> {
                            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to save document: " + ex.getMessage());
                            DialogUtil.applyIcon(alert);
                            alert.showAndWait();
                        });
                    }
                }).start();
            }
        });
    }

    private void seedMockDocuments(String caseId) {
        try {
            CourtCase c = caseDao.findById(caseId);
            if (c == null) return;

            String dataDir = com.courttrack.db.DatabaseManager.getDataDir();
            Path docDir = Path.of(dataDir, "documents");
            Files.createDirectories(docDir);

            // 1. Charge Sheet Pleading
            String csId = UUID.randomUUID().toString();
            Path csPath = docDir.resolve(csId + ".txt");
            String csText = String.format("""
                IN THE REPUBLIC OF KENYA
                IN THE MAGISTRATES COURT AT KILUNGU
                CRIMINAL/TRAFFIC CASE NO: %s
                
                CHARGE SHEET
                
                THE STATE vs. %s
                
                STATEMENT OF OFFENCE:
                Unlawful commission of %s contrary to Kenyan penal codes.
                
                PARTICULARS OF OFFENCE:
                The Accused Person, %s, on the filing date of %s, at the local station in Kilungu, did willfully and unlawfully commit the offence of %s.
                
                DATED AT KILUNGU THIS %s.
                
                ..................................
                PROSECUTION COUNSEL
                """, 
                c.getCaseNumber(), 
                or(c.getAccusedName()), 
                or(c.getCaseCategory()), 
                or(c.getAccusedName()),
                c.getFilingDate() != null ? c.getFilingDate().toString() : "today",
                or(c.getChargeParticulars()),
                c.getFilingDate() != null ? c.getFilingDate().format(DATE_FMT) : "today"
            );
            Files.writeString(csPath, csText);
            saveDocToDb(csId, caseId, "Formal Charge Sheet", csPath);

            // 2. Motion for Bail Pleading
            String bmId = UUID.randomUUID().toString();
            Path bmPath = docDir.resolve(bmId + ".txt");
            String bmText = String.format("""
                IN THE MAGISTRATES COURT AT KILUNGU
                CRIMINAL CASE NO: %s
                
                NOTICE OF MOTION FOR BAIL PENDING TRIAL
                
                APPLICATION UNDER ARTICLE 49(1)(h) OF THE CONSTITUTION OF KENYA
                
                TAKE NOTICE that this Court shall be moved on behalf of the Accused Person, %s, for orders that:
                1. The Accused be released on reasonable bond/bail terms pending the hearing and determination of this case.
                
                GROUNDS IN SUPPORT:
                1. The Accused is presumed innocent until proven guilty.
                2. The Accused has a fixed residence and is not a flight risk.
                3. The Accused undertakes to attend all mentions and hearings.
                
                FILED BY:
                DEFENSE ADVOCATES FOR %s
                """, 
                c.getCaseNumber(), 
                or(c.getAccusedName()),
                or(c.getAccusedName())
            );
            Files.writeString(bmPath, bmText);
            saveDocToDb(bmId, caseId, "Notice of Motion for Bail", bmPath);

            // 3. Bail Ruling Order
            String brId = UUID.randomUUID().toString();
            Path brPath = docDir.resolve(brId + ".txt");
            String brText = String.format("""
                IN THE REPUBLIC OF KENYA
                IN THE MAGISTRATES COURT AT KILUNGU
                CASE NO: %s
                
                COURT BAIL RULING & TERMS
                
                UPON hearing the Application for bail pending trial filed by Counsel for the Accused %s, and the Prosecution opposing the same;
                
                AND UPON finding that the right to bail is constitutional unless compelling reasons exist;
                
                IT IS HEREBY ORDERED THAT:
                1. The Accused Person %s be admitted to bail of KES 50,000 cash, or bond of KES 100,000 with one contact surety.
                2. The Accused shall attend all court summons.
                
                ISSUED AT KILUNGU BY:
                HON. PRESIDING MAGISTRATE
                """, 
                c.getCaseNumber(), 
                or(c.getAccusedName()),
                or(c.getAccusedName())
            );
            Files.writeString(brPath, brText);
            saveDocToDb(brId, caseId, "Bail Ruling Order", brPath);

            // 4. Scheduling Directions Order
            String sdId = UUID.randomUUID().toString();
            Path sdPath = docDir.resolve(sdId + ".txt");
            String sdText = String.format("""
                IN THE LAW COURTS AT KILUNGU
                CASE NO: %s
                
                DIRECTIONS ON TRIAL SCHEDULING
                
                CORAM: HON. PRESIDING MAGISTRATE
                
                Upon agreement between Prosecution counsel %s and the Defense advocates:
                
                IT IS HEREBY ORDERED BY CONSENT:
                1. The Prosecution shall supply all witness statements and physical evidence inventories to the Defense within fourteen (14) days from today.
                2. Mentions for pre-trial compliance checklist check will be set on %s.
                3. The main hearing of the case shall proceed on a priority basis.
                
                BY ORDER OF THE COURT.
                """, 
                c.getCaseNumber(), 
                or(c.getProsecutionCounsel()),
                c.getHearingDates() != null && !c.getHearingDates().isBlank() ? c.getHearingDates() : "next mention date"
            );
            Files.writeString(sdPath, sdText);
            saveDocToDb(sdId, caseId, "Trial Scheduling Directions Order", sdPath);

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void saveDocToDb(String docId, String caseId, String name, Path path) throws IOException {
        CaseDocument doc = new CaseDocument(docId);
        doc.setCaseId(caseId);
        doc.setName(name);
        doc.setMimeType("text/plain");
        doc.setLocalPath(path.toString());
        doc.setFileSize(Files.size(path));
        doc.setUploadedBy("System Auto-Seed");
        caseDao.insertDocument(doc);
    }

    private void copyTextAreaToClipboard(TextArea area, String documentType) {
        String text = area.getText();
        if (text == null || text.isBlank() 
                || text.equals("Select a pleading from the dropdown or Drag-and-Drop a PDF file here.")
                || text.equals("No pleadings are available for this case.")
                || text.equals("Select an order from the dropdown or Drag-and-Drop a PDF file here.")
                || text.equals("No past orders are available for this case.")) {
            Toast.showError("No content to copy!");
            return;
        }
        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        clipboard.setContent(content);
        Toast.showSuccess(documentType + " copied to clipboard!");
    }

    private String or(String s) {
        return (s != null && !s.isBlank()) ? s : "\u2014";
    }
}
