package com.recordsandtracking.ui;

import com.recordsandtracking.dao.CaseDao;
import com.recordsandtracking.model.CaseDocument;
import com.recordsandtracking.model.CourtCase;
import com.recordsandtracking.repository.CaseRepository;
import com.recordsandtracking.util.DialogUtil;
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
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.recordsandtracking.dao.AnnotationDao;
import com.recordsandtracking.model.CaseAnnotation;

public class BenchModeView {
    private static final java.util.logging.Logger LOGGER = java.util.logging.Logger.getLogger(BenchModeView.class.getName());
    private final BorderPane root;
    private final CaseDao caseDao = new CaseDao();
    private final CaseRepository caseRepo = CaseRepository.getInstance();
    private final ThemeManager tm = ThemeManager.getInstance();
    private final Consumer<CourtCase> onViewStandardDetail;
    private final Runnable onExit;
    private final AnnotationDao annotationDao = new AnnotationDao();
    private static final Map<String, String> documentTextCache = new ConcurrentHashMap<>();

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

    // PDF visual rendering panes
    private VBox pleadingReaderBody;
    private VBox orderReaderBody;
    private ScrollPane pleadingPdfScroll;
    private ScrollPane orderPdfScroll;
    private VBox pleadingPdfPages;
    private VBox orderPdfPages;

    private CaseDocument activePleadingDoc;
    private CaseDocument activeOrderDoc;

    // UI Elements for Annotations & Compare Mode
    private Button compareBtn;
    private SplitPane pleadingSplitPane;
    private SplitPane orderSplitPane;
    private VBox pleadingAnnotationsSidebar;
    private VBox orderAnnotationsSidebar;
    private VBox pleadingAnnotationsContainer;
    private VBox orderAnnotationsContainer;
    private Button togglePleadingAnnotationsBtn;
    private Button toggleOrderAnnotationsBtn;
    private boolean isComparingResponse = false;
    private CaseDocument savedOrderDoc = null;
    private Button backToOrdersBtn;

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

        HBox proceedingsRow = new HBox(8);
        proceedingsRow.setAlignment(Pos.CENTER_LEFT);
        
        Button openInWordBtn = new Button("Open in Word");
        FontIcon wordIcon = new FontIcon(Feather.FILE_TEXT);
        wordIcon.setIconSize(13);
        wordIcon.setIconColor(Color.web(tm.accentBlue()));
        openInWordBtn.setGraphic(wordIcon);
        openInWordBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-cursor: hand;
            -fx-font-weight: bold;
            -fx-font-size: 11px;
        """, tm.accentBlue(), tm.accentBlue()));
        openInWordBtn.setOnAction(e -> {
            if (selectedCase != null) {
                com.recordsandtracking.util.ProceedingsTemplateService.generateAndOpen(selectedCase, java.time.LocalDate.now(), selectedCase.getJudgeName());
            } else {
                Toast.showError("Please select a case file first.");
            }
        });
        
        Button openFolderBtn = new Button("Open Folder");
        FontIcon folderIcon = new FontIcon(Feather.FOLDER);
        folderIcon.setIconSize(13);
        folderIcon.setIconColor(Color.web(tm.sidebarText()));
        openFolderBtn.setGraphic(folderIcon);
        openFolderBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-cursor: hand;
            -fx-font-size: 11px;
        """, tm.sidebarText(), tm.sidebarSep()));
        openFolderBtn.setOnAction(e -> {
            try {
                File dir = com.recordsandtracking.util.ProceedingsTemplateService.getProceedingsDirectory();
                String os = System.getProperty("os.name").toLowerCase();
                if (os.contains("win")) {
                    new ProcessBuilder("cmd", "/c", "start", "", dir.getAbsolutePath()).start();
                } else if (os.contains("mac")) {
                    new ProcessBuilder("open", dir.getAbsolutePath()).start();
                } else {
                    new ProcessBuilder("xdg-open", dir.getAbsolutePath()).start();
                }
            } catch (Exception ex) {
                LOGGER.severe("Failed to open proceedings folder: " + ex.getMessage());
            }
        });
        proceedingsRow.getChildren().addAll(openInWordBtn, openFolderBtn);

        Button recordBtn = new Button("Record Outcome");
        recordBtn.getStyleClass().add("accent");
        recordBtn.setMaxWidth(Double.MAX_VALUE);
        recordBtn.setOnAction(e -> logBenchTransition());

        notesCard.getChildren().addAll(notesTitle, statusLbl, statusSelect, notesLbl, minuteNotesArea, proceedingsRow, recordBtn);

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

        compareBtn = new Button();
        FontIcon compareIcon = new FontIcon(Feather.GIT_PULL_REQUEST);
        compareIcon.setIconSize(13);
        compareIcon.setIconColor(Color.web(tm.accentPurple()));
        compareBtn.setGraphic(compareIcon);
        compareBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;");
        compareBtn.setTooltip(new Tooltip("Compare side-by-side with response"));
        compareBtn.setDisable(true);
        compareBtn.setOnAction(e -> {
            if (isComparingResponse) {
                stopComparisonMode();
            } else {
                startComparisonMode();
            }
        });

        selectorRow.getChildren().addAll(pleadingSelector, compareBtn, addPleadingBtn, uploadPdfBtn);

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

        togglePleadingAnnotationsBtn = new Button();
        FontIcon bookIcon = new FontIcon(Feather.BOOK_OPEN);
        bookIcon.setIconSize(13);
        bookIcon.setIconColor(Color.web(tm.accentBlue()));
        togglePleadingAnnotationsBtn.setGraphic(bookIcon);
        togglePleadingAnnotationsBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4;");
        togglePleadingAnnotationsBtn.setTooltip(new Tooltip("Toggle annotations panel"));
        togglePleadingAnnotationsBtn.setOnAction(e -> toggleAnnotations(pleadingSplitPane, pleadingAnnotationsSidebar, togglePleadingAnnotationsBtn));

        titleRow.getChildren().addAll(pleadingReaderTitle, copyPleadingBtn, togglePleadingAnnotationsBtn);

        pleadingReaderMeta = new Label();
        pleadingReaderMeta.setFont(Font.font("System", 10));
        pleadingReaderMeta.getStyleClass().add("text-muted");

        Separator sep = new Separator();

        // Read-only selectable copy-pasteable TextArea
        pleadingReaderArea = new TextArea("Select a pleading from the dropdown or Drag-and-Drop a PDF file here.");
        pleadingReaderArea.setEditable(false);
        pleadingReaderArea.setWrapText(true);
        setupTextAreaContextMenu(pleadingReaderArea, "Pleading");
        VBox.setVgrow(pleadingReaderArea, Priority.ALWAYS);

        // Setup SplitPane with sidebar
        pleadingAnnotationsContainer = new VBox(8);
        pleadingAnnotationsContainer.setFillWidth(true);
        pleadingAnnotationsSidebar = buildAnnotationsSidebar("Pleading", pleadingReaderArea, pleadingAnnotationsContainer);
        
        pleadingPdfPages = new VBox(12);
        pleadingPdfPages.setAlignment(Pos.TOP_CENTER);
        pleadingPdfPages.setPadding(new Insets(16));
        pleadingPdfScroll = new ScrollPane(pleadingPdfPages);
        pleadingPdfScroll.setFitToWidth(true);
        pleadingPdfScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(pleadingPdfScroll, Priority.ALWAYS);
        pleadingPdfScroll.setVisible(false);
        pleadingPdfScroll.setManaged(false);

        pleadingReaderBody = new VBox(pleadingReaderArea, pleadingPdfScroll);
        VBox.setVgrow(pleadingReaderArea, Priority.ALWAYS);
        VBox.setVgrow(pleadingReaderBody, Priority.ALWAYS);

        pleadingSplitPane = new SplitPane(pleadingReaderBody);
        VBox.setVgrow(pleadingSplitPane, Priority.ALWAYS);

        pleadingReader.getChildren().addAll(titleRow, pleadingReaderMeta, sep, pleadingSplitPane);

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

        backToOrdersBtn = new Button("Back to Orders");
        backToOrdersBtn.getStyleClass().add("accent");
        backToOrdersBtn.setStyle("-fx-font-size: 11px; -fx-padding: 4 8;");
        backToOrdersBtn.setVisible(false);
        backToOrdersBtn.setManaged(false);
        backToOrdersBtn.setOnAction(e -> stopComparisonMode());

        Button copyOrderBtn = new Button();
        FontIcon copyIcon = new FontIcon(Feather.COPY);
        copyIcon.setIconSize(13);
        copyIcon.setIconColor(Color.web(tm.accentOrange()));
        copyOrderBtn.setGraphic(copyIcon);
        copyOrderBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4;");
        copyOrderBtn.setTooltip(new Tooltip("Copy text to clipboard"));
        copyOrderBtn.setOnAction(e -> copyTextAreaToClipboard(orderReaderArea, "Order"));

        toggleOrderAnnotationsBtn = new Button();
        FontIcon bookIcon = new FontIcon(Feather.BOOK_OPEN);
        bookIcon.setIconSize(13);
        bookIcon.setIconColor(Color.web(tm.accentOrange()));
        toggleOrderAnnotationsBtn.setGraphic(bookIcon);
        toggleOrderAnnotationsBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4;");
        toggleOrderAnnotationsBtn.setTooltip(new Tooltip("Toggle annotations panel"));
        toggleOrderAnnotationsBtn.setOnAction(e -> toggleAnnotations(orderSplitPane, orderAnnotationsSidebar, toggleOrderAnnotationsBtn));

        titleRow.getChildren().addAll(orderReaderTitle, backToOrdersBtn, copyOrderBtn, toggleOrderAnnotationsBtn);

        orderReaderMeta = new Label();
        orderReaderMeta.setFont(Font.font("System", 10));
        orderReaderMeta.getStyleClass().add("text-muted");

        Separator sep = new Separator();

        // Read-only selectable copy-pasteable TextArea
        orderReaderArea = new TextArea("Select an order from the dropdown or Drag-and-Drop a PDF file here.");
        orderReaderArea.setEditable(false);
        orderReaderArea.setWrapText(true);
        setupTextAreaContextMenu(orderReaderArea, "Order");
        VBox.setVgrow(orderReaderArea, Priority.ALWAYS);

        // Setup SplitPane with sidebar
        orderAnnotationsContainer = new VBox(8);
        orderAnnotationsContainer.setFillWidth(true);
        orderAnnotationsSidebar = buildAnnotationsSidebar("Order", orderReaderArea, orderAnnotationsContainer);

        orderPdfPages = new VBox(12);
        orderPdfPages.setAlignment(Pos.TOP_CENTER);
        orderPdfPages.setPadding(new Insets(16));
        orderPdfScroll = new ScrollPane(orderPdfPages);
        orderPdfScroll.setFitToWidth(true);
        orderPdfScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(orderPdfScroll, Priority.ALWAYS);
        orderPdfScroll.setVisible(false);
        orderPdfScroll.setManaged(false);

        orderReaderBody = new VBox(orderReaderArea, orderPdfScroll);
        VBox.setVgrow(orderReaderArea, Priority.ALWAYS);
        VBox.setVgrow(orderReaderBody, Priority.ALWAYS);

        orderSplitPane = new SplitPane(orderReaderBody);
        VBox.setVgrow(orderSplitPane, Priority.ALWAYS);

        orderReader.getChildren().addAll(titleRow, orderReaderMeta, sep, orderSplitPane);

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
            
            String status = com.recordsandtracking.util.WorkflowPredefs.mapStatus(c.getCaseStatus());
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
            
            // Pre-extract/pre-cache documents in the background
            for (CaseDocument d : docs) {
                if (!documentTextCache.containsKey(d.getDocumentId())) {
                    new Thread(() -> {
                        try {
                            String text = "";
                            boolean isPdf = d.getName().toLowerCase().endsWith(".pdf") || "application/pdf".equalsIgnoreCase(d.getMimeType());
                            if (isPdf) {
                                if (d.getLocalPath() != null && !d.getLocalPath().isBlank()) {
                                    try (PDDocument pdfDoc = PDDocument.load(new File(d.getLocalPath()))) {
                                        PDFTextStripper stripper = new PDFTextStripper();
                                        text = stripper.getText(pdfDoc);
                                        documentTextCache.put(d.getDocumentId(), text);
                                    }
                                }
                            } else {
                                text = readDocumentFile(d);
                                documentTextCache.put(d.getDocumentId(), text);
                            }
                        } catch (Exception e) {
                            // Ignored in background pre-caching
                        }
                    }).start();
                }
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
        
        if (documentTextCache.containsKey(doc.getDocumentId())) {
            if (isPdf) {
                renderPdfAsync(doc, pleadingPdfPages, pleadingPdfScroll, pleadingReaderArea, pleadingReaderMeta, dateStr);
                updateCompareButtonState();
                return;
            }
            String text = documentTextCache.get(doc.getDocumentId());
            pleadingPdfScroll.setVisible(false);
            pleadingPdfScroll.setManaged(false);
            pleadingReaderArea.setVisible(true);
            pleadingReaderArea.setManaged(true);
            pleadingReaderMeta.setText(String.format("Filed on %s | Text Document (Cached - Zero Lag)", dateStr));
            pleadingReaderArea.setText(text);
            pleadingReaderArea.setScrollTop(0);
            loadAnnotationsForDocument(doc.getDocumentId(), pleadingReaderArea, pleadingAnnotationsContainer);
            updateCompareButtonState();
            return;
        }

        if (isPdf) {
            renderPdfAsync(doc, pleadingPdfPages, pleadingPdfScroll, pleadingReaderArea, pleadingReaderMeta, dateStr);
            updateCompareButtonState();
        } else {
            pleadingPdfScroll.setVisible(false);
            pleadingPdfScroll.setManaged(false);
            pleadingReaderArea.setVisible(true);
            pleadingReaderArea.setManaged(true);
            new Thread(() -> {
                String text = readDocumentFile(doc);
                documentTextCache.put(doc.getDocumentId(), text);
                Platform.runLater(() -> {
                    pleadingReaderMeta.setText(String.format("Filed on %s | Size: %.1f KB", dateStr, doc.getFileSize() / 1024.0));
                    pleadingReaderArea.setText(text);
                    pleadingReaderArea.setScrollTop(0);
                    loadAnnotationsForDocument(doc.getDocumentId(), pleadingReaderArea, pleadingAnnotationsContainer);
                    updateCompareButtonState();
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
        
        if (documentTextCache.containsKey(doc.getDocumentId())) {
            if (isPdf) {
                renderPdfAsync(doc, orderPdfPages, orderPdfScroll, orderReaderArea, orderReaderMeta, dateStr);
                return;
            }
            String text = documentTextCache.get(doc.getDocumentId());
            orderPdfScroll.setVisible(false);
            orderPdfScroll.setManaged(false);
            orderReaderArea.setVisible(true);
            orderReaderArea.setManaged(true);
            orderReaderMeta.setText(String.format("Issued on %s | Text Document (Cached - Zero Lag)", dateStr));
            orderReaderArea.setText(text);
            orderReaderArea.setScrollTop(0);
            loadAnnotationsForDocument(doc.getDocumentId(), orderReaderArea, orderAnnotationsContainer);
            return;
        }

        if (isPdf) {
            renderPdfAsync(doc, orderPdfPages, orderPdfScroll, orderReaderArea, orderReaderMeta, dateStr);
        } else {
            orderPdfScroll.setVisible(false);
            orderPdfScroll.setManaged(false);
            orderReaderArea.setVisible(true);
            orderReaderArea.setManaged(true);
            new Thread(() -> {
                String text = readDocumentFile(doc);
                documentTextCache.put(doc.getDocumentId(), text);
                Platform.runLater(() -> {
                    orderReaderMeta.setText(String.format("Issued on %s | Size: %.1f KB", dateStr, doc.getFileSize() / 1024.0));
                    orderReaderArea.setText(text);
                    orderReaderArea.setScrollTop(0);
                    loadAnnotationsForDocument(doc.getDocumentId(), orderReaderArea, orderAnnotationsContainer);
                });
            }).start();
        }
    }

    private void clearPleadingReader() {
        pleadingReaderTitle.setText("No Pleading Selected");
        pleadingReaderMeta.setText("");
        pleadingReaderArea.setText("No pleadings are available for this case.");
        activePleadingDoc = null;
        if (pleadingPdfScroll != null) { pleadingPdfScroll.setVisible(false); pleadingPdfScroll.setManaged(false); }
        if (pleadingReaderArea != null) { pleadingReaderArea.setVisible(true); pleadingReaderArea.setManaged(true); }
    }

    private void clearOrderReader() {
        orderReaderTitle.setText("No Order Selected");
        orderReaderMeta.setText("");
        orderReaderArea.setText("No past orders are available for this case.");
        activeOrderDoc = null;
        if (orderPdfScroll != null) { orderPdfScroll.setVisible(false); orderPdfScroll.setManaged(false); }
        if (orderReaderArea != null) { orderReaderArea.setVisible(true); orderReaderArea.setManaged(true); }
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
            Toast.showError("Please select a case first.");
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
                String dataDir = com.recordsandtracking.db.DatabaseManager.getDataDir();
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
                    Toast.showError("Failed to import PDF file: " + ex.getMessage());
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
            Toast.showError("Please select a case first.");
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Write Document / Order");
        DialogHelper.style(dialog);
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
                Toast.showError("Please fill in all required fields (*).");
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
                        String dataDir = com.recordsandtracking.db.DatabaseManager.getDataDir();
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
                            Toast.showError("Failed to save document: " + ex.getMessage());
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

            String dataDir = com.recordsandtracking.db.DatabaseManager.getDataDir();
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

            // 5. Plaintiff's Supporting Affidavit
            String paId = UUID.randomUUID().toString();
            Path paPath = docDir.resolve(paId + ".txt");
            String paText = String.format("""
                IN THE MAGISTRATES COURT AT KILUNGU
                CRIMINAL CASE NO: %s
                
                PLAINTIFF'S SUPPORTING AFFIDAVIT
                
                I, %s, the Complainant herein, do make oath and state as follows:
                1. I am a citizen of Kenya residing in Kilungu and the Complainant in this matter.
                2. On the material date, I was at my place of business when the Accused, %s, approached me and committed the offence.
                3. The actions of the Accused were willful, malicious, and caused significant loss and distress.
                4. I pray that this Honorable Court finds the Accused guilty and grants appropriate remedies.
                5. What is stated herein is true to the best of my knowledge, information, and belief.
                
                SWORN AT KILUNGU BY THE DEPONENT.
                """,
                c.getCaseNumber(),
                or(c.getComplainantName()),
                or(c.getAccusedName())
            );
            Files.writeString(paPath, paText);
            saveDocToDb(paId, caseId, "Plaintiff's Supporting Affidavit", paPath);

            // 6. Defendant's Replying Affidavit
            String daId = UUID.randomUUID().toString();
            Path daPath = docDir.resolve(daId + ".txt");
            String daText = String.format("""
                IN THE MAGISTRATES COURT AT KILUNGU
                CRIMINAL CASE NO: %s
                
                DEFENDANT'S REPLYING AFFIDAVIT
                
                I, %s, the Accused herein, do make oath and state as follows:
                1. I am the Accused Person in this matter and fully competent to swear this Affidavit.
                2. I deny each and every allegation of fact made in the Plaintiff's Supporting Affidavit.
                3. On the material date, I was not in Kilungu and have a verifiable alibi to support this.
                4. The Complainant's allegations are fabricated, malicious, and motivated by business rivalry.
                5. I pray that this Honorable Court dismisses the charges with costs.
                6. What is stated herein is true to the best of my knowledge.
                
                SWORN AT KILUNGU BY THE DEPONENT.
                """,
                c.getCaseNumber(),
                or(c.getAccusedName())
            );
            Files.writeString(daPath, daText);
            saveDocToDb(daId, caseId, "Defendant's Replying Affidavit", daPath);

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

    private void toggleAnnotations(SplitPane split, VBox sidebar, Button toggleBtn) {
        boolean show = !split.getItems().contains(sidebar);
        if (show) {
            split.getItems().add(sidebar);
            split.setDividerPositions(0.68);
            toggleBtn.setStyle("-fx-background-color: " + tm.sidebarActive() + "; -fx-background-radius: 4; -fx-padding: 4;");
            
            // Proactively load annotations when expanding sidebar
            if (sidebar == pleadingAnnotationsSidebar && activePleadingDoc != null) {
                loadAnnotationsForDocument(activePleadingDoc.getDocumentId(), pleadingReaderArea, pleadingAnnotationsContainer);
            } else if (sidebar == orderAnnotationsSidebar && activeOrderDoc != null) {
                loadAnnotationsForDocument(activeOrderDoc.getDocumentId(), orderReaderArea, orderAnnotationsContainer);
            }
        } else {
            split.getItems().remove(sidebar);
            toggleBtn.setStyle("-fx-background-color: transparent; -fx-padding: 4;");
        }
    }

    private VBox buildAnnotationsSidebar(String classification, TextArea area, VBox container) {
        VBox sidebar = new VBox(10);
        sidebar.setPrefWidth(220);
        sidebar.setMinWidth(220);
        sidebar.setMaxWidth(300);
        sidebar.setPadding(new Insets(10));
        
        String borderCol = tm.sidebarSep();
        sidebar.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: transparent transparent transparent %s;
            -fx-border-width: 0 0 0 1;
        """, tm.sidebarBg(), borderCol));
        
        Label title = new Label("DIGITAL STICKY NOTES");
        title.setFont(Font.font("System", FontWeight.BOLD, 10));
        title.setTextFill(Color.web(classification.equals("Pleading") ? tm.accentBlue() : tm.accentOrange()));
        
        Button addAnnBtn = new Button("Add Sticky Note", new FontIcon(Feather.PLUS));
        addAnnBtn.getStyleClass().addAll("small", "accent");
        addAnnBtn.setMaxWidth(Double.MAX_VALUE);
        addAnnBtn.setOnAction(e -> {
            String docId = classification.equals("Pleading") ? 
                (activePleadingDoc != null ? activePleadingDoc.getDocumentId() : null) :
                (activeOrderDoc != null ? activeOrderDoc.getDocumentId() : null);
            openAddAnnotationDialog(docId, area, container);
        });
        
        ScrollPane scroll = new ScrollPane(container);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        
        sidebar.getChildren().addAll(title, addAnnBtn, scroll);
        return sidebar;
    }

    private VBox createAnnotationCard(CaseAnnotation ann, TextArea area, VBox container) {
        VBox card = new VBox(6);
        card.setPadding(new Insets(10));
        card.setCursor(javafx.scene.Cursor.HAND);
        
        String cardBg;
        String borderCol;
        String textCol;
        
        boolean isDark = tm.isDark();
        String c = ann.getColor().toLowerCase();
        
        if (c.contains("green")) {
            cardBg = isDark ? "#122a1b" : "#f1faf2";
            borderCol = isDark ? "#2d7e48" : "#34a853";
            textCol = isDark ? "#a3e2bb" : "#1b5e20";
        } else if (c.contains("pink")) {
            cardBg = isDark ? "#351528" : "#fbf2f6";
            borderCol = isDark ? "#a23c72" : "#e91e63";
            textCol = isDark ? "#f3bad6" : "#880e4f";
        } else if (c.contains("blue")) {
            cardBg = isDark ? "#14253a" : "#f2f7fc";
            borderCol = isDark ? "#3b78c2" : "#2196f3";
            textCol = isDark ? "#b2d4f8" : "#0d47a1";
        } else { // Yellow / Default
            cardBg = isDark ? "#2c2813" : "#fefdf2";
            borderCol = isDark ? "#8f7a22" : "#fbc02d";
            textCol = isDark ? "#ebd78c" : "#f57f17";
        }
        
        card.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: transparent transparent transparent %s;
            -fx-border-width: 0 0 0 4;
            -fx-background-radius: 4;
            -fx-border-radius: 0 4 4 0;
            -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.05), 2, 0, 0, 1);
        """, cardBg, borderCol));
        
        HBox header = new HBox(4);
        header.setAlignment(Pos.CENTER_LEFT);
        
        Label badge = new Label(ann.getLegalPoint().toUpperCase());
        badge.setFont(Font.font("System", FontWeight.BOLD, 9));
        badge.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-text-fill: #ffffff;
            -fx-padding: 2 6;
            -fx-background-radius: 3;
        """, borderCol));
        
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        
        Button editBtn = new Button();
        FontIcon editIcon = new FontIcon(Feather.EDIT_2);
        editIcon.setIconSize(10);
        editIcon.setIconColor(Color.web(tm.sidebarMuted()));
        editBtn.setGraphic(editIcon);
        editBtn.setStyle("-fx-background-color: transparent; -fx-padding: 2; -fx-cursor: hand;");
        editBtn.setTooltip(new Tooltip("Edit note"));
        editBtn.setOnAction(e -> {
            e.consume();
            openEditAnnotationDialog(ann, area, container);
        });
        
        Button delBtn = new Button();
        FontIcon delIcon = new FontIcon(Feather.TRASH_2);
        delIcon.setIconSize(10);
        delIcon.setIconColor(Color.web(tm.accentRed()));
        delBtn.setGraphic(delIcon);
        delBtn.setStyle("-fx-background-color: transparent; -fx-padding: 2; -fx-cursor: hand;");
        delBtn.setTooltip(new Tooltip("Delete annotation"));
        delBtn.setOnAction(e -> {
            e.consume();
            annotationDao.deleteAnnotation(ann.getAnnotationId());
            loadAnnotationsForDocument(ann.getDocumentId(), area, container);
        });
        
        header.getChildren().addAll(badge, spacer, editBtn, delBtn);
        
        String quoteText = ann.getHighlightedText();
        if (quoteText.length() > 80) quoteText = quoteText.substring(0, 78) + "...";
        Label quoteLbl = new Label("\"" + quoteText + "\"");
        quoteLbl.setFont(Font.font("System", 11));
        quoteLbl.setStyle("-fx-font-style: italic;");
        quoteLbl.setTextFill(Color.web(isDark ? "#b0b0b0" : "#666666"));
        quoteLbl.setWrapText(true);
        
        Label noteLbl = new Label(ann.getNoteText());
        noteLbl.setFont(Font.font("System", 12));
        noteLbl.setTextFill(Color.web(isDark ? "#e0e0e0" : "#333333"));
        noteLbl.setWrapText(true);
        
        card.getChildren().addAll(header, quoteLbl, noteLbl);
        
        card.setOnMouseClicked(e -> {
            area.requestFocus();
            area.selectRange(ann.getStartChar(), ann.getEndChar());
        });
        
        return card;
    }

    private void openAddAnnotationDialog(String documentId, TextArea area, VBox container) {
        if (documentId == null) {
            Toast.showError("No active document loaded.");
            return;
        }
        
        IndexRange range = area.getSelection();
        if (range.getLength() == 0) {
            Toast.showError("Please highlight some text in the reader first.");
            return;
        }
        
        String snippet = area.getSelectedText();
        
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Add Smart Sticky Note");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Tag legal points & add judicial sticky notes");
        DialogUtil.applyIcon(dialog);
        
        VBox layout = new VBox(10);
        layout.setPadding(new Insets(14));
        layout.setPrefWidth(450);
        
        Label snippetLabel = new Label("Highlighted Text:");
        snippetLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        Label snippetText = new Label("\"" + (snippet.length() > 150 ? snippet.substring(0, 147) + "..." : snippet) + "\"");
        snippetText.setStyle("-fx-font-style: italic; -fx-background-color: " + (tm.isDark() ? "#2b2b2b" : "#f5f5f5") + "; -fx-padding: 8; -fx-background-radius: 4;");
        snippetText.setWrapText(true);
        snippetText.setMaxWidth(Double.MAX_VALUE);
        
        Label pointLabel = new Label("Legal Point Classification:");
        pointLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        ComboBox<String> pointCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Fact Dispute", "Evidence Admissibility", "Precedent/Case Law", 
            "Statutory Provision", "Constitutional Right", "Procedural Defect", "Other"
        ));
        pointCombo.setValue("Fact Dispute");
        pointCombo.setMaxWidth(Double.MAX_VALUE);
        
        Label colorLabel = new Label("Sticky Note Color:");
        colorLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        ComboBox<String> colorCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Yellow", "Green", "Pink", "Blue"
        ));
        colorCombo.setValue("Yellow");
        colorCombo.setMaxWidth(Double.MAX_VALUE);
        
        Label noteLabel = new Label("Judges Sticky Note / Remarks:");
        noteLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        TextArea noteArea = new TextArea();
        noteArea.setPromptText("Enter your sticky note or legal commentary on this point...");
        noteArea.setPrefRowCount(4);
        noteArea.setWrapText(true);
        
        layout.getChildren().addAll(snippetLabel, snippetText, pointLabel, pointCombo, colorCombo == null ? new Label() : colorLabel, colorCombo, noteLabel, noteArea);
        dialog.getDialogPane().setContent(layout);
        
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Save Note");
        
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            if (noteArea.getText().isBlank()) {
                Toast.showError("Please enter some note content.");
                ev.consume();
            }
        });
        
        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                CaseAnnotation ann = new CaseAnnotation();
                ann.setDocumentId(documentId);
                ann.setStartChar(range.getStart());
                ann.setEndChar(range.getEnd());
                ann.setHighlightedText(snippet);
                ann.setNoteText(noteArea.getText());
                ann.setColor(colorCombo.getValue());
                ann.setLegalPoint(pointCombo.getValue());
                
                annotationDao.insertAnnotation(ann);
                loadAnnotationsForDocument(documentId, area, container);
                
                // Automatically open sidebar if not already showing
                SplitPane split = (container == pleadingAnnotationsContainer) ? pleadingSplitPane : orderSplitPane;
                VBox sidebar = (container == pleadingAnnotationsContainer) ? pleadingAnnotationsSidebar : orderAnnotationsSidebar;
                Button toggle = (container == pleadingAnnotationsContainer) ? togglePleadingAnnotationsBtn : toggleOrderAnnotationsBtn;
                if (!split.getItems().contains(sidebar)) {
                    toggleAnnotations(split, sidebar, toggle);
                }
            }
        });
    }

    private void openEditAnnotationDialog(CaseAnnotation ann, TextArea area, VBox container) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Edit Sticky Note");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Modify your judicial sticky note");
        DialogUtil.applyIcon(dialog);
        
        VBox layout = new VBox(10);
        layout.setPadding(new Insets(14));
        layout.setPrefWidth(450);
        
        Label snippetLabel = new Label("Highlighted Text:");
        snippetLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        String snippet = ann.getHighlightedText();
        Label snippetText = new Label("\"" + (snippet.length() > 150 ? snippet.substring(0, 147) + "..." : snippet) + "\"");
        snippetText.setStyle("-fx-font-style: italic; -fx-background-color: " + (tm.isDark() ? "#2b2b2b" : "#f5f5f5") + "; -fx-padding: 8; -fx-background-radius: 4;");
        snippetText.setWrapText(true);
        snippetText.setMaxWidth(Double.MAX_VALUE);
        
        Label pointLabel = new Label("Legal Point Classification:");
        pointLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        ComboBox<String> pointCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Fact Dispute", "Evidence Admissibility", "Precedent/Case Law", 
            "Statutory Provision", "Constitutional Right", "Procedural Defect", "Other"
        ));
        pointCombo.setValue(ann.getLegalPoint());
        pointCombo.setMaxWidth(Double.MAX_VALUE);
        
        Label colorLabel = new Label("Sticky Note Color:");
        colorLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        ComboBox<String> colorCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Yellow", "Green", "Pink", "Blue"
        ));
        colorCombo.setValue(ann.getColor());
        colorCombo.setMaxWidth(Double.MAX_VALUE);
        
        Label noteLabel = new Label("Judges Sticky Note / Remarks:");
        noteLabel.setFont(Font.font("System", FontWeight.BOLD, 11));
        
        TextArea noteArea = new TextArea(ann.getNoteText());
        noteArea.setPrefRowCount(4);
        noteArea.setWrapText(true);
        
        layout.getChildren().addAll(snippetLabel, snippetText, pointLabel, pointCombo, colorLabel, colorCombo, noteLabel, noteArea);
        dialog.getDialogPane().setContent(layout);
        
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Save Changes");
        
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            if (noteArea.getText().isBlank()) {
                Toast.showError("Please enter some note content.");
                ev.consume();
            }
        });
        
        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                ann.setNoteText(noteArea.getText());
                ann.setColor(colorCombo.getValue());
                ann.setLegalPoint(pointCombo.getValue());
                
                annotationDao.updateAnnotation(ann);
                loadAnnotationsForDocument(ann.getDocumentId(), area, container);
            }
        });
    }

    private void setupTextAreaContextMenu(TextArea area, String classification) {
        ContextMenu menu = new ContextMenu();
        
        MenuItem addNoteItem = new MenuItem("Add Sticky Note...");
        FontIcon noteIcon = new FontIcon(Feather.EDIT_3);
        noteIcon.setIconSize(13);
        addNoteItem.setGraphic(noteIcon);
        addNoteItem.setOnAction(e -> {
            if (classification.equals("Pleading")) {
                if (activePleadingDoc != null) {
                    openAddAnnotationDialog(activePleadingDoc.getDocumentId(), area, pleadingAnnotationsContainer);
                }
            } else {
                if (activeOrderDoc != null) {
                    openAddAnnotationDialog(activeOrderDoc.getDocumentId(), area, orderAnnotationsContainer);
                }
            }
        });
        
        Menu highlightMenu = new Menu("Highlight Selection");
        FontIcon brushIcon = new FontIcon(Feather.TYPE);
        brushIcon.setIconSize(13);
        highlightMenu.setGraphic(brushIcon);
        
        MenuItem hiYellow = new MenuItem("Yellow Highlight");
        hiYellow.setOnAction(e -> addQuickHighlight(area, classification, "Yellow"));
        MenuItem hiGreen = new MenuItem("Green Highlight");
        hiGreen.setOnAction(e -> addQuickHighlight(area, classification, "Green"));
        MenuItem hiPink = new MenuItem("Pink Highlight");
        hiPink.setOnAction(e -> addQuickHighlight(area, classification, "Pink"));
        MenuItem hiBlue = new MenuItem("Blue Highlight");
        hiBlue.setOnAction(e -> addQuickHighlight(area, classification, "Blue"));
        
        highlightMenu.getItems().addAll(hiYellow, hiGreen, hiPink, hiBlue);
        
        menu.getItems().addAll(addNoteItem, highlightMenu);
        
        area.setContextMenu(menu);
    }
    
    private void addQuickHighlight(TextArea area, String classification, String color) {
        IndexRange range = area.getSelection();
        if (range.getLength() == 0) {
            Toast.showError("Please highlight some text first!");
            return;
        }
        String docId = classification.equals("Pleading") ? 
            (activePleadingDoc != null ? activePleadingDoc.getDocumentId() : null) :
            (activeOrderDoc != null ? activeOrderDoc.getDocumentId() : null);
            
        if (docId == null) return;
        
        CaseAnnotation ann = new CaseAnnotation();
        ann.setDocumentId(docId);
        ann.setStartChar(range.getStart());
        ann.setEndChar(range.getEnd());
        ann.setHighlightedText(area.getSelectedText());
        ann.setNoteText("Quick Highlight");
        ann.setColor(color);
        ann.setLegalPoint("Other");
        
        annotationDao.insertAnnotation(ann);
        
        VBox container = classification.equals("Pleading") ? pleadingAnnotationsContainer : orderAnnotationsContainer;
        loadAnnotationsForDocument(docId, area, container);
        
        // Auto show sidebar if hidden
        SplitPane split = (classification.equals("Pleading")) ? pleadingSplitPane : orderSplitPane;
        VBox sidebar = (classification.equals("Pleading")) ? pleadingAnnotationsSidebar : orderAnnotationsSidebar;
        Button toggle = (classification.equals("Pleading")) ? togglePleadingAnnotationsBtn : toggleOrderAnnotationsBtn;
        if (!split.getItems().contains(sidebar)) {
            toggleAnnotations(split, sidebar, toggle);
        }
    }

    private void loadAnnotationsForDocument(String documentId, TextArea area, VBox container) {
        if (documentId == null) return;
        List<CaseAnnotation> list = annotationDao.getAnnotationsForDocument(documentId);
        Platform.runLater(() -> {
            container.getChildren().clear();
            if (list.isEmpty()) {
                Label placeholder = new Label("No annotations on this document.");
                placeholder.getStyleClass().add("text-muted");
                placeholder.setStyle("-fx-font-style: italic; -fx-padding: 10;");
                container.getChildren().add(placeholder);
                return;
            }
            
            for (CaseAnnotation ann : list) {
                VBox card = createAnnotationCard(ann, area, container);
                container.getChildren().add(card);
            }
        });
    }

    private void updateCompareButtonState() {
        if (compareBtn == null) return;
        
        Platform.runLater(() -> {
            CaseDocument activeDoc = activePleadingDoc;
            if (activeDoc == null) {
                compareBtn.setDisable(true);
                return;
            }
            
            CaseDocument match = findMatchingResponse(activeDoc);
            compareBtn.setDisable(match == null);
        });
    }

    private CaseDocument findMatchingResponse(CaseDocument activeDoc) {
        String activeName = activeDoc.getName().toLowerCase();
        boolean isPlaintiff = activeName.contains("plaintiff") || activeName.contains("complainant") 
                           || activeName.contains("petition") || activeName.contains("plaint") || activeName.contains("affidavit");
        boolean isDefendant = activeName.contains("defendant") || activeName.contains("accused") 
                           || activeName.contains("response") || activeName.contains("reply") || activeName.contains("defense");
        
        if (!isPlaintiff && !isDefendant) return null;
        
        for (CaseDocument d : pleadings) {
            if (d.getDocumentId().equals(activeDoc.getDocumentId())) continue;
            String name = d.getName().toLowerCase();
            
            if (isPlaintiff) {
                boolean dMatch = name.contains("defendant") || name.contains("accused") 
                              || name.contains("response") || name.contains("reply") || name.contains("defense");
                if (dMatch) {
                    if (activeName.contains("affidavit") && name.contains("affidavit")) {
                        return d;
                    }
                    if (activeName.contains("plaint") && (name.contains("defense") || name.contains("reply"))) {
                        return d;
                    }
                    return d;
                }
            } else {
                boolean pMatch = name.contains("plaintiff") || name.contains("complainant") 
                              || name.contains("petition") || name.contains("plaint") || name.contains("affidavit");
                if (pMatch) {
                    if (activeName.contains("affidavit") && name.contains("affidavit")) {
                        return d;
                    }
                    return d;
                }
            }
        }
        return null;
    }

    private void startComparisonMode() {
        CaseDocument activeDoc = activePleadingDoc;
        if (activeDoc == null) return;
        
        CaseDocument match = findMatchingResponse(activeDoc);
        if (match == null) return;
        
        isComparingResponse = true;
        savedOrderDoc = activeOrderDoc;
        
        Platform.runLater(() -> {
            loadOrderContent(match);
            
            orderReaderTitle.setText("COMPARING RESPONSE: " + match.getName());
            orderReaderMeta.setText("Loaded side-by-side with " + activeDoc.getName() + " | Click 'Back to Orders' to restore.");
            
            orderSelector.setDisable(true);
            backToOrdersBtn.setVisible(true);
            backToOrdersBtn.setManaged(true);
            
            compareBtn.setStyle("-fx-background-color: " + tm.sidebarActive() + "; -fx-cursor: hand; -fx-padding: 6;");
            
            Toast.showSuccess("Loaded comparison side-by-side!");
        });
    }

    private void stopComparisonMode() {
        if (!isComparingResponse) return;
        isComparingResponse = false;
        
        Platform.runLater(() -> {
            orderSelector.setDisable(false);
            backToOrdersBtn.setVisible(false);
            backToOrdersBtn.setManaged(false);
            compareBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;");
            
            if (savedOrderDoc != null) {
                loadOrderContent(savedOrderDoc);
            } else {
                clearOrderReader();
            }
            savedOrderDoc = null;
            Toast.showSuccess("Restored past orders view.");
        });
    }

    private void renderPdfAsync(CaseDocument doc, VBox pagesContainer, ScrollPane pdfScroll, TextArea textArea, Label metaLabel, String dateStr) {
        metaLabel.setText("Rendering PDF pages...");
        pagesContainer.getChildren().clear();
        Label loadingLbl = new Label("Rendering PDF pages, please wait...");
        loadingLbl.getStyleClass().add("text-muted");
        pagesContainer.getChildren().add(loadingLbl);

        textArea.setVisible(false);
        textArea.setManaged(false);
        pdfScroll.setVisible(true);
        pdfScroll.setManaged(true);

        new Thread(() -> {
            try {
                if (doc.getLocalPath() == null || doc.getLocalPath().isBlank()) {
                    Platform.runLater(() -> {
                        pagesContainer.getChildren().clear();
                        Label err = new Label("No file path associated with this document.");
                        err.getStyleClass().add("text-muted");
                        pagesContainer.getChildren().add(err);
                        metaLabel.setText(String.format("Filed on %s | PDF Document", dateStr));
                    });
                    return;
                }

                List<Image> pageImages = new ArrayList<>();
                try (PDDocument pdfDoc = PDDocument.load(new File(doc.getLocalPath()))) {
                    PDFRenderer renderer = new PDFRenderer(pdfDoc);
                    int numPages = pdfDoc.getNumberOfPages();
                    for (int i = 0; i < numPages; i++) {
                        BufferedImage bImg = renderer.renderImageWithDPI(i, 144);
                        File tmp = File.createTempFile("bench_pdf_p" + i + "_", ".png");
                        tmp.deleteOnExit();
                        ImageIO.write(bImg, "PNG", tmp);
                        pageImages.add(new Image(tmp.toURI().toString()));
                    }
                }

                final int count = pageImages.size();
                Platform.runLater(() -> {
                    pagesContainer.getChildren().clear();
                    for (Image img : pageImages) {
                        ImageView iv = new ImageView(img);
                        iv.setPreserveRatio(true);
                        iv.fitWidthProperty().bind(pdfScroll.widthProperty().subtract(32));
                        iv.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 8, 0, 0, 2);");
                        pagesContainer.getChildren().add(iv);
                    }
                    metaLabel.setText(String.format("Filed on %s | PDF Document — %d page(s)", dateStr, count));
                });
            } catch (Exception e) {
                LOGGER.warning("PDF render failed: " + e.getMessage());
                Platform.runLater(() -> {
                    pagesContainer.getChildren().clear();
                    Label err = new Label("Failed to render PDF: " + e.getMessage());
                    err.setWrapText(true);
                    err.getStyleClass().add("text-muted");
                    pagesContainer.getChildren().add(err);
                    metaLabel.setText("Error rendering PDF");
                });
            }
        }).start();
    }
}
