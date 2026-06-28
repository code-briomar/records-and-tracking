package com.recordsandtracking.ui;

import com.recordsandtracking.dao.CaseDao;
import com.recordsandtracking.dao.PersonDao;
import com.recordsandtracking.model.CaseParticipant;
import com.recordsandtracking.model.CourtCase;
import com.recordsandtracking.model.Person;
import com.recordsandtracking.repository.CaseRepository;
import com.recordsandtracking.sync.SyncCoordinator;
import com.recordsandtracking.util.DialogUtil;
import com.recordsandtracking.util.WorkflowPredefs;
import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.stage.Modality;

public class CaseListView {
    private final VBox root;
    private final CaseRepository caseRepo = CaseRepository.getInstance();
    private final ThemeManager tm = ThemeManager.getInstance();
    private final Consumer<CourtCase> onViewDetail;
    private final Consumer<CourtCase> onEditCase;
    private TableView<CourtCase> table;
    private ObservableList<CourtCase> caseList;
    private Label placeholderLabel;
    private TextField searchField;
    private ComboBox<String> statusFilter;
    private ComboBox<String> categoryFilter;
    private Label totalActiveLabel;
    private Label filingTodayLabel;
    private Label adjournedLabel;
    private Label dangerFilesLabel;
    private Label overdueLabel;
    private Label showingLabel;
    private HBox paginationBox;
    private Button prevBtn, nextBtn;
    private VBox filterPanel;
    private boolean filterVisible = false;
    private String attentionMode = null;
    private final Map<String, Button> attentionChips = new LinkedHashMap<>();
    private final Map<String, Label> attentionCountLabels = new LinkedHashMap<>();
    private Label attentionBanner;
    private Map<String, java.time.LocalDateTime> stageChangedAt = Map.of();
    private int currentPage = 0;
    private final int pageSize = 10;
    private int totalCount = 0;
    private final Map<String, List<CourtCase>> pageCache = new LinkedHashMap<>(5, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<CourtCase>> eldest) {
            return size() > 5;
        }
    };

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("MMM d, yyyy");

    public CaseListView(Consumer<CourtCase> onViewDetail, Consumer<CourtCase> onEditCase) {
        this.onViewDetail = onViewDetail;
        this.onEditCase = onEditCase;
        root = new VBox(0);
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        buildUI();
        loadPage();
        loadStats();
    }

    public void refresh() {
        currentPage = 0;
        pageCache.clear();
        loadPage();
        loadStats();
    }

    private void loadStats() {
        caseRepo.countActive(count -> Platform.runLater(() ->
            totalActiveLabel.setText(String.format("%,d", count))));
        caseRepo.countFiledToday(count -> Platform.runLater(() ->
            filingTodayLabel.setText(String.format("%,d", count))));
        caseRepo.countByStatusAndCategory("ADJOURNED", "All", count -> Platform.runLater(() ->
            adjournedLabel.setText(String.format("%,d", count))));
        caseRepo.countDangerFiles(count -> Platform.runLater(() ->
            dangerFilesLabel.setText(String.format("%,d", count))));
        caseRepo.countAttention("OVERDUE", count -> Platform.runLater(() ->
            overdueLabel.setText(String.format("%,d", count))));
        for (String mode : attentionCountLabels.keySet()) {
            caseRepo.countAttention(mode, count -> Platform.runLater(() ->
                attentionCountLabels.get(mode).setText(String.format("%,d", count))));
        }
        caseRepo.getLastStageChangeTimes(map -> Platform.runLater(() -> {
            stageChangedAt = map;
            table.refresh();
        }));
    }

    private String buildCacheKey(int page) {
        String status   = statusFilter.getValue();
        String category = categoryFilter.getValue();
        String query    = searchField.getText();
        return status + "|" + category + "|" + (query != null ? query : "") + "|" +
               (attentionMode != null ? attentionMode : "") + "|" + page;
    }

    private void loadPage() {
        String status   = statusFilter.getValue();
        String category = categoryFilter.getValue();
        String query    = searchField.getText();
        String cacheKey = buildCacheKey(currentPage);
        int offset      = currentPage * pageSize;

        List<CourtCase> cached = pageCache.get(cacheKey);
        boolean attentionActive = attentionMode != null && (query == null || query.isEmpty());

        if (cached != null) {
            caseList.setAll(cached);
            updatePlaceholder(query != null && !query.isEmpty() ? "No matching cases found" : "No cases found");
            if (attentionActive) {
                caseRepo.countAttention(attentionMode, count -> Platform.runLater(() -> {
                    totalCount = count;
                    updatePaginationControls();
                }));
            } else {
                caseRepo.countByStatusAndCategory(status, category, count -> Platform.runLater(() -> {
                    totalCount = count;
                    updatePaginationControls();
                }));
            }
            preloadNextPage();
            return;
        }

        if (attentionActive) {
            caseRepo.getAttentionPaginated(attentionMode, offset, pageSize, cases -> {
                pageCache.put(cacheKey, cases);
                caseRepo.countAttention(attentionMode, count -> Platform.runLater(() -> {
                    caseList.setAll(cases);
                    totalCount = count;
                    updatePlaceholder(count == 0 ? "No cases need attention here — all clear" : null);
                    updatePaginationControls();
                }));
            });
            return;
        }

        if (query != null && !query.isEmpty()) {
            caseRepo.search(query, cases -> {
                int count = cases.size();
                List<CourtCase> paged = cases.stream().skip(offset).limit(pageSize).toList();
                pageCache.put(buildCacheKey(currentPage), paged);
                Platform.runLater(() -> {
                    caseList.setAll(paged);
                    totalCount = count;
                    updatePlaceholder(count == 0 ? "No matching cases found" : null);
                    updatePaginationControls();
                });
                preloadNextPage();
            });
        } else {
            caseRepo.getAllPaginated(status, category, offset, pageSize, cases -> {
                pageCache.put(buildCacheKey(currentPage), cases);
                caseRepo.countByStatusAndCategory(status, category, count -> {
                    Platform.runLater(() -> {
                        caseList.setAll(cases);
                        totalCount = count;
                        updatePlaceholder(count == 0 ? "No cases found" : null);
                        updatePaginationControls();
                    });
                    preloadNextPage();
                });
            });
        }
    }

    private void updatePlaceholder(String message) {
        if (placeholderLabel != null) {
            if (message == null) {
                table.setPlaceholder(null);
            } else {
                placeholderLabel.setText(message);
                table.setPlaceholder(placeholderLabel);
            }
        }
    }

    private void preloadNextPage() {
        if (attentionMode != null) return;
        String nextKey = buildCacheKey(currentPage + 1);
        if (pageCache.containsKey(nextKey)) return;
        String status   = statusFilter.getValue();
        String category = categoryFilter.getValue();
        String query    = searchField.getText();
        int nextOffset  = (currentPage + 1) * pageSize;

        if (query != null && !query.isEmpty()) {
            caseRepo.search(query, cases -> {
                if (cases.size() > nextOffset)
                    pageCache.put(nextKey, cases.stream().skip(nextOffset).limit(pageSize).toList());
            });
        } else {
            caseRepo.getAllPaginated(status, category, nextOffset, pageSize, cases -> {
                if (!cases.isEmpty()) pageCache.put(nextKey, cases);
            });
        }
    }

    private void updatePaginationControls() {
        int totalPages = (int) Math.ceil((double) totalCount / pageSize);
        int offset = currentPage * pageSize;
        int from   = totalCount == 0 ? 0 : offset + 1;
        int to     = Math.min(offset + pageSize, totalCount);
        showingLabel.setText(String.format("Showing %d–%d of %,d entries", from, to, totalCount));
        rebuildPaginationButtons(Math.max(1, totalPages));
    }

    private void rebuildPaginationButtons(int totalPages) {
        prevBtn.setDisable(currentPage == 0);
        nextBtn.setDisable(currentPage >= totalPages - 1 || totalCount == 0);
    }

    // ── UI Construction ──────────────────────────────────────────────────────

    private void buildUI() {
        boolean dark = tm.isDark();
        String cardBorder = tm.cardBorder();
        String cardStyle  = "-fx-background-color: transparent; -fx-border-color: " + cardBorder +
                            "; -fx-border-radius: 8; -fx-background-radius: 8;";

        // Initialize hidden filter/search fields (needed by data logic)
        totalActiveLabel = new Label("—");
        filingTodayLabel = new Label("—");
        adjournedLabel   = new Label("—");
        dangerFilesLabel = new Label("—");
        overdueLabel     = new Label("—");

        searchField = new TextField();
        searchField.textProperty().addListener((obs, o, n) -> { pageCache.clear(); currentPage = 0; loadPage(); });

        statusFilter = new ComboBox<>(FXCollections.observableArrayList(
            "All", "Danger Files", "Registered", "Mention", "Hearing", "Ruling", "Appeal", "Closed"));
        statusFilter.setValue("All");
        statusFilter.setOnAction(e -> { pageCache.clear(); currentPage = 0; loadPage(); });

        categoryFilter = new ComboBox<>(FXCollections.observableArrayList(
            "All", "Civil", "Criminal", "Succession", "Children", "Traffic", "Other"));
        categoryFilter.setValue("All");
        categoryFilter.setOnAction(e -> { pageCache.clear(); currentPage = 0; loadPage(); });

        // Initialize attention infra (populates attentionCountLabels for loadStats loop)
        attentionBanner = new Label();
        attentionBanner.setVisible(false);
        attentionBanner.setManaged(false);
        makeAttentionChip("OVERDUE",    Feather.ALERT_CIRCLE,   "Overdue deadlines", tm.accentRed());
        makeAttentionChip("NO_HEARING", Feather.CALENDAR,       "No hearing date",   tm.accentOrange());
        makeAttentionChip("STALE",      Feather.MOON,           "Stale 30d+",        tm.accentBlue());
        makeAttentionChip("DANGER",     Feather.ALERT_TRIANGLE, "Danger files",      tm.accentRed());

        // Hidden filter panel (toggled by Filter button)
        Label catLabel = new Label("CATEGORY");
        catLabel.setFont(Font.font("Inter", FontWeight.BOLD, 10));
        catLabel.getStyleClass().add("text-muted");
        Label statusLabel = new Label("STATUS");
        statusLabel.setFont(Font.font("Inter", FontWeight.BOLD, 10));
        statusLabel.getStyleClass().add("text-muted");
        filterPanel = new VBox(new HBox(14,
            new VBox(4, catLabel, categoryFilter),
            new VBox(4, statusLabel, statusFilter)));
        filterPanel.setPadding(new Insets(0, 40, 12, 40));
        filterPanel.setVisible(false);
        filterPanel.setManaged(false);

        // ── Header row ───────────────────────────────────────────────────────
        Label pageTitle = new Label("Case Registry");
        pageTitle.setFont(Font.font("Inter", FontWeight.BOLD, 36));

        Label pageSubtitle = new Label("Manage active filings and registry records.");
        pageSubtitle.getStyleClass().add("text-muted");
        pageSubtitle.setFont(Font.font("Inter", 13));

        VBox titleBox = new VBox(4, pageTitle, pageSubtitle);

        HBox statStrip = buildStatStrip(cardBorder);
        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        HBox headerRow = new HBox(titleBox, headerSpacer, statStrip);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        headerRow.setPadding(new Insets(32, 40, 16, 40));

        // ── Controls row ─────────────────────────────────────────────────────
        Button filterBtn = ghostBtn(Feather.FILTER, "Filter", cardBorder, dark);
        Button sortBtn   = ghostBtn(Feather.LIST,   "Sort",   cardBorder, dark);
        filterBtn.setOnAction(e -> {
            filterVisible = !filterVisible;
            filterPanel.setVisible(filterVisible);
            filterPanel.setManaged(filterVisible);
            filterBtn.setStyle(filterVisible ? ghostBtnActiveStyle() : ghostBtnStyle(cardBorder, dark));
        });
        sortBtn.setOnAction(e -> Toast.showInfo("Sorted by filing date (newest first)."));

        Label viewArchived = new Label("View Archived");
        viewArchived.getStyleClass().add("text-muted");
        viewArchived.setFont(Font.font("Inter", 13));
        viewArchived.setStyle("-fx-cursor: hand;");
        viewArchived.setOnMouseEntered(e -> viewArchived.setStyle("-fx-cursor: hand; -fx-underline: true;"));
        viewArchived.setOnMouseExited(e -> viewArchived.setStyle("-fx-cursor: hand;"));
        viewArchived.setOnMouseClicked(e -> {
            statusFilter.setValue("Closed");
            pageCache.clear();
            currentPage = 0;
            loadPage();
        });

        // ── Inline search field ──────────────────────────────────────────────
        searchField.setPromptText("Search case number, party name, judge, or date…");
        searchField.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean d = tm.isDark();
            String bg = d ? "#2b2b2b" : "#f1f0ec";
            String fg = d ? "#ffffff" : "#37352f";
            String border = d ? "#3a3a3a" : "#d3d2ce";
            return String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-border-color: %s; " +
                "-fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 8 80 8 36; -fx-font-size: 13px;", bg, fg, border);
        }, tm.darkModeProperty()));
        searchField.setPrefWidth(360);

        FontIcon srchIcon = new FontIcon(Feather.SEARCH);
        srchIcon.setIconSize(14);
        srchIcon.iconColorProperty().bind(javafx.beans.binding.Bindings.createObjectBinding(
            () -> Color.web(tm.sidebarMuted()), tm.darkModeProperty()));

        FontIcon srchClearIcon = new FontIcon(Feather.X);
        srchClearIcon.setIconSize(13);
        srchClearIcon.iconColorProperty().bind(javafx.beans.binding.Bindings.createObjectBinding(
            () -> Color.web(tm.sidebarMuted()), tm.darkModeProperty()));
        Button srchClearBtn = new Button();
        srchClearBtn.setGraphic(srchClearIcon);
        srchClearBtn.setStyle("-fx-background-color: transparent; -fx-padding: 3; -fx-cursor: hand;");
        srchClearBtn.setVisible(false);
        Label ctrlKLabel = new Label("Ctrl + K");
        ctrlKLabel.setFont(Font.font("System Mono", FontWeight.NORMAL, 10));
        ctrlKLabel.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean isDark = tm.isDark();
            String bg = isDark ? "#3a3a3a" : "#e3e2de";
            String fg = isDark ? "#aaaaaa" : "#777777";
            return String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4; -fx-padding: 2 6 2 6;", bg, fg);
        }, tm.darkModeProperty()));

        srchClearBtn.setOnAction(e -> { searchField.clear(); searchField.requestFocus(); });
        searchField.textProperty().addListener((obs, o, n) -> {
            boolean hasText = n != null && !n.isEmpty();
            srchClearBtn.setVisible(hasText);
            ctrlKLabel.setVisible(!hasText);
        });

        StackPane searchContainer = new StackPane(searchField, srchIcon, ctrlKLabel, srchClearBtn);
        StackPane.setAlignment(srchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(srchIcon, new Insets(0, 0, 0, 12));
        StackPane.setAlignment(ctrlKLabel, Pos.CENTER_RIGHT);
        StackPane.setMargin(ctrlKLabel, new Insets(0, 10, 0, 0));
        StackPane.setAlignment(srchClearBtn, Pos.CENTER_RIGHT);
        StackPane.setMargin(srchClearBtn, new Insets(0, 8, 0, 0));

        HBox rightBtns = new HBox(8, viewArchived, filterBtn, sortBtn);
        rightBtns.setAlignment(Pos.CENTER_RIGHT);

        Region ctrlSpacer = new Region();
        HBox.setHgrow(ctrlSpacer, Priority.ALWAYS);
        HBox controlsRow = new HBox(12, searchContainer, ctrlSpacer, rightBtns);
        controlsRow.setAlignment(Pos.CENTER_LEFT);
        controlsRow.setPadding(new Insets(8, 40, 12, 40));

        // ── Table ────────────────────────────────────────────────────────────
        table = createTable();
        caseList = FXCollections.observableArrayList();
        table.setItems(caseList);
        placeholderLabel = new Label("Loading...");
        table.setPlaceholder(placeholderLabel);
        table.setStyle("-fx-border-color: transparent;");
        VBox.setVgrow(table, Priority.ALWAYS);

        // ── Footer ───────────────────────────────────────────────────────────
        showingLabel = new Label("Loading…");
        showingLabel.getStyleClass().add("text-muted");
        showingLabel.setFont(Font.font("Inter", 12));

        String footerBtnSt = "-fx-background-color: transparent; -fx-border-color: " + cardBorder +
            "; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 6 14; -fx-cursor: hand; -fx-font-size: 12;";
        prevBtn = new Button("Previous");
        prevBtn.setStyle(footerBtnSt);
        prevBtn.setOnAction(e -> { if (currentPage > 0) { currentPage--; loadPage(); } });
        nextBtn = new Button("Next");
        nextBtn.setStyle(footerBtnSt);
        nextBtn.setOnAction(e -> { currentPage++; loadPage(); });

        paginationBox = new HBox(8, prevBtn, nextBtn);
        paginationBox.setAlignment(Pos.CENTER_RIGHT);

        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);
        HBox tableFooter = new HBox(showingLabel, footerSpacer, paginationBox);
        tableFooter.setAlignment(Pos.CENTER_LEFT);
        tableFooter.setPadding(new Insets(10, 16, 10, 16));

        VBox tableCard = new VBox(0, table, new Separator(), tableFooter);
        tableCard.setStyle(cardStyle);
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        VBox.setMargin(tableCard, new Insets(0, 40, 0, 40));

        root.getChildren().addAll(headerRow, controlsRow, filterPanel, tableCard);
    }

    private HBox buildStatStrip(String cardBorder) {
        String stripStyle = "-fx-background-color: transparent; -fx-border-color: " + cardBorder +
            "; -fx-border-radius: 10; -fx-background-radius: 10;";

        VBox activeCell  = statCell("ACTIVE CASES", totalActiveLabel, false);
        VBox todayCell   = statCell("FILED TODAY",  filingTodayLabel, false);
        VBox overdueCell = statCell("OVERDUE",      overdueLabel,     true);
        overdueLabel.setStyle("-fx-text-fill: " + tm.accentRed() + ";");

        Region d1 = statDivider();
        Region d2 = statDivider();

        HBox strip = new HBox(activeCell, d1, todayCell, d2, overdueCell);
        strip.setAlignment(Pos.CENTER_LEFT);
        strip.setStyle(stripStyle);
        return strip;
    }

    private VBox statCell(String label, Label valueLabel, boolean redValue) {
        Label lbl = new Label(label);
        lbl.setFont(Font.font("Inter", 10));
        lbl.getStyleClass().add("text-muted");
        valueLabel.setFont(Font.font("Inter", FontWeight.BOLD, 28));
        VBox cell = new VBox(4, lbl, valueLabel);
        cell.setPadding(new Insets(14, 24, 14, 24));
        cell.setMinWidth(110);
        cell.setAlignment(Pos.CENTER_LEFT);
        return cell;
    }

    private Region statDivider() {
        Region d = new Region();
        d.setPrefWidth(1);
        d.setMinHeight(50);
        d.setStyle("-fx-background-color: " + tm.cardBorder() + ";");
        return d;
    }

    private String ghostBtnStyle(String cardBorder, boolean dark) {
        return "-fx-background-color: " + (dark ? "#ffffff0a" : "#f5f5f5") +
            "; -fx-border-color: " + cardBorder +
            "; -fx-border-radius: 8; -fx-background-radius: 8;" +
            "-fx-padding: 8 16; -fx-cursor: hand; -fx-font-size: 12;";
    }

    private String ghostBtnActiveStyle() {
        return "-fx-background-color: " + tm.accentBlue() + "22" +
            "; -fx-border-color: " + tm.accentBlue() +
            "; -fx-border-radius: 8; -fx-background-radius: 8;" +
            "-fx-padding: 8 16; -fx-cursor: hand; -fx-font-size: 12;";
    }

    private Button ghostBtn(Feather icon, String text, String cardBorder, boolean dark) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(13);
        Button btn = new Button(text);
        btn.setGraphic(fi);
        btn.setStyle(ghostBtnStyle(cardBorder, dark));
        return btn;
    }

    private Button actionRowBtn(String text, Feather icon, String color) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(14);
        fi.setIconColor(Color.web(color));
        Button btn = new Button(null, fi);
        btn.setTooltip(new Tooltip(text));
        String base = "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 5; " +
            "-fx-background-radius: 4;";
        String hover = "-fx-background-color: " + color + "22; -fx-cursor: hand; " +
            "-fx-padding: 5; -fx-background-radius: 4;";
        btn.setStyle(base);
        btn.setOnMouseEntered(e -> btn.setStyle(hover));
        btn.setOnMouseExited(e -> btn.setStyle(base));
        return btn;
    }

    private HBox buildActionCards(String cardStyle) {
        VBox registerCard = actionCard(Feather.USER_PLUS, "Register Person",
            "Add a new person to the registry", cardStyle, this::handleAdd);
        VBox causeCard = actionCard(Feather.PRINTER, "Daily Cause List",
            "Print today's hearing schedule", cardStyle, null);
        VBox archiveCard = actionCard(Feather.ARCHIVE, "Digital Archive",
            "Browse archived case files", cardStyle, null);

        HBox row = new HBox(14, registerCard, causeCard, archiveCard);
        HBox.setHgrow(registerCard, Priority.ALWAYS);
        HBox.setHgrow(causeCard,    Priority.ALWAYS);
        HBox.setHgrow(archiveCard,  Priority.ALWAYS);
        return row;
    }

    private VBox actionCard(Feather icon, String title, String subtitle, String cardStyle, Runnable action) {
        boolean dark = tm.isDark();
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(18);
        fi.getStyleClass().add("text-muted");

        StackPane iconBox = new StackPane(fi);
        iconBox.setPrefSize(40, 40);
        iconBox.setMaxSize(40, 40);
        iconBox.setStyle("-fx-background-color: " + (dark ? "#ffffff0f" : "#0000000a") + "; -fx-background-radius: 8;");

        Label titleLbl = new Label(title);
        titleLbl.setFont(Font.font("Inter", FontWeight.BOLD, 13));

        Label subLbl = new Label(subtitle);
        subLbl.setFont(Font.font("Inter", 11));
        subLbl.getStyleClass().add("text-muted");
        subLbl.setWrapText(true);

        VBox card = new VBox(10, iconBox, titleLbl, subLbl);
        card.setPadding(new Insets(20));
        card.setMaxWidth(Double.MAX_VALUE);
        String hoverStyle = cardStyle + "-fx-background-color: " + (dark ? "#ffffff08" : "#0000000a") + ";";
        if (action != null) {
            card.setStyle(cardStyle + "-fx-cursor: hand;");
            card.setOnMouseClicked(e -> action.run());
            card.setOnMouseEntered(e -> card.setStyle(hoverStyle + "-fx-cursor: hand;"));
            card.setOnMouseExited(e -> card.setStyle(cardStyle + "-fx-cursor: hand;"));
        } else {
            card.setStyle(cardStyle);
        }
        return card;
    }

    // ── Table ────────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private TableView<CourtCase> createTable() {
        TableView<CourtCase> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        // 1. CASE NUMBER
        TableColumn<CourtCase, CourtCase> caseIdCol = new TableColumn<>("CASE NUMBER");
        caseIdCol.setMinWidth(140);
        caseIdCol.setPrefWidth(160);
        caseIdCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        caseIdCol.setCellFactory(col -> new TableCell<>() {
            private final Label idLabel = new Label();
            { idLabel.setFont(Font.font("Inter", FontWeight.BOLD, 13)); }
            @Override protected void updateItem(CourtCase c, boolean empty) {
                super.updateItem(c, empty);
                if (empty || c == null) { setGraphic(null); setText(null); return; }
                idLabel.setText(c.getCaseNumber() != null ? c.getCaseNumber() : "");
                setGraphic(idLabel);
                setText(null);
            }
        });

        // 2. PARTIES / MATTER
        TableColumn<CourtCase, CourtCase> partyCol = new TableColumn<>("PARTIES / MATTER");
        partyCol.setMinWidth(200);
        partyCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        partyCol.setCellFactory(col -> new TableCell<>() {
            private final Label titleLbl = new Label();
            private final Label subLbl   = new Label();
            private final VBox  box      = new VBox(2, titleLbl, subLbl);
            {
                titleLbl.setFont(Font.font("Inter", FontWeight.NORMAL, 13));
                subLbl.setFont(Font.font("Inter", 11));
                subLbl.getStyleClass().add("text-muted");
            }
            @Override protected void updateItem(CourtCase c, boolean empty) {
                super.updateItem(c, empty);
                if (empty || c == null) { setGraphic(null); return; }
                titleLbl.setText(c.getCaseTitle() != null && !c.getCaseTitle().isBlank()
                    ? c.getCaseTitle() : c.getCaseNumber());
                String judge   = c.getJudgeName();
                String counsel = c.getProsecutionCounsel();
                String sub;
                if (judge != null && !judge.isBlank())        sub = "Judge: " + judge;
                else if (counsel != null && !counsel.isBlank()) sub = "Counsel: " + counsel;
                else                                            sub = "System Generated Entry";
                subLbl.setText(sub);
                setGraphic(box);
                setText(null);
            }
        });

        // 3. TYPE
        TableColumn<CourtCase, String> typeCol = new TableColumn<>("TYPE");
        typeCol.setPrefWidth(130);
        typeCol.setCellValueFactory(cd -> new SimpleStringProperty(cd.getValue().getCaseCategory()));
        typeCol.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            { badge.setPadding(new Insets(3, 10, 3, 10)); badge.setFont(Font.font("Inter", 10)); }
            @Override protected void updateItem(String cat, boolean empty) {
                super.updateItem(cat, empty);
                setText(null);
                if (empty || cat == null || cat.isBlank()) { setGraphic(null); return; }
                badge.setText(cat.toUpperCase());
                boolean dark = tm.isDark();
                badge.setStyle(dark
                    ? "-fx-background-color: #2a2a2a; -fx-text-fill: rgba(255,255,255,0.7);" +
                      "-fx-border-color: rgba(255,255,255,0.15); -fx-border-radius: 4; -fx-background-radius: 4;"
                    : "-fx-background-color: #f0f0f0; -fx-text-fill: rgba(0,0,0,0.65);" +
                      "-fx-border-color: rgba(0,0,0,0.12); -fx-border-radius: 4; -fx-background-radius: 4;");
                setGraphic(badge);
            }
        });

        // 4. STATUS
        TableColumn<CourtCase, CourtCase> statusCol = new TableColumn<>("STATUS");
        statusCol.setPrefWidth(180);
        statusCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            private final Circle dot = new Circle(4);
            private final Label  lbl = new Label();
            private final HBox   box = new HBox(8, dot, lbl);
            { box.setAlignment(Pos.CENTER_LEFT); lbl.setFont(Font.font("Inter", 13)); }
            @Override protected void updateItem(CourtCase c, boolean empty) {
                super.updateItem(c, empty);
                setText(null);
                if (empty || c == null) { setGraphic(null); return; }
                String stage   = WorkflowPredefs.mapStatus(c.getCaseStatus());
                boolean danger = c.isDangerFile();
                String dotColor;
                String text;
                if (danger && !"Closed".equals(stage)) {
                    dotColor = tm.accentRed();
                    text = "Overdue Submissions";
                } else {
                    switch (stage) {
                        case "Hearing"    -> { dotColor = tm.accentBlue();   text = "Hearing"; }
                        case "Appeal"     -> { dotColor = tm.accentRed();    text = "Appeal"; }
                        case "Mention"    -> { dotColor = tm.sidebarMuted(); text = "Mention"; }
                        case "Closed"     -> { dotColor = tm.sidebarMuted(); text = "Closed"; }
                        case "Registered" -> { dotColor = tm.sidebarMuted(); text = "Pending Review"; }
                        case "Ruling"     -> { dotColor = tm.accentPurple(); text = "Ruling"; }
                        default           -> { dotColor = tm.sidebarMuted(); text = stage; }
                    }
                }
                dot.setFill(Color.web(dotColor));
                lbl.setText(text);
                setGraphic(box);
            }
        });

        // 5. FILING DATE
        TableColumn<CourtCase, String> dateCol = new TableColumn<>("FILING DATE");
        dateCol.setPrefWidth(120);
        dateCol.setCellValueFactory(cd -> new SimpleStringProperty(
            cd.getValue().getFilingDate() != null ? cd.getValue().getFilingDate().format(DATE_FMT) : ""));
        dateCol.setCellFactory(col -> new TableCell<>() {
            private final Label lbl = new Label();
            { lbl.setFont(Font.font("Inter", 12)); lbl.getStyleClass().add("text-muted"); }
            @Override protected void updateItem(String date, boolean empty) {
                super.updateItem(date, empty);
                setText(null);
                if (empty || date == null || date.isBlank()) { setGraphic(null); return; }
                lbl.setText(date);
                setAlignment(Pos.CENTER_RIGHT);
                setGraphic(lbl);
            }
        });

        // 0. # numbering column
        TableColumn<CourtCase, Integer> numCol = new TableColumn<>("#");
        numCol.setPrefWidth(44);
        numCol.setMinWidth(44);
        numCol.setMaxWidth(44);
        numCol.setSortable(false);
        numCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(tv.getItems().indexOf(cd.getValue()) + 1 + currentPage * pageSize));
        numCol.setCellFactory(col -> new TableCell<>() {
            private final Label lbl = new Label();
            { lbl.setFont(Font.font("Inter", 12)); lbl.getStyleClass().add("text-muted"); }
            @Override protected void updateItem(Integer num, boolean empty) {
                super.updateItem(num, empty);
                setText(null);
                if (empty || num == null) { setGraphic(null); return; }
                lbl.setText(String.valueOf(num));
                setGraphic(lbl);
            }
        });

        // 6. ACTIONS column (appears on hover)
        TableColumn<CourtCase, CourtCase> actionsCol = new TableColumn<>("");
        actionsCol.setPrefWidth(160);
        actionsCol.setMinWidth(160);
        actionsCol.setMaxWidth(160);
        actionsCol.setSortable(false);
        actionsCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn    = actionRowBtn("Open", Feather.EXTERNAL_LINK, tm.accentBlue());
            private final Button editBtn    = actionRowBtn("Edit", Feather.EDIT_2, tm.sidebarMuted());
            private final Button deleteBtn  = actionRowBtn("Delete", Feather.TRASH_2, tm.accentRed());
            private final HBox   actions    = new HBox(4, viewBtn, editBtn, deleteBtn);
            {
                actions.setAlignment(Pos.CENTER_RIGHT);
                actions.setVisible(false);
                viewBtn.setOnAction(e -> handleView(getTableRow().getItem()));
                editBtn.setOnAction(e -> handleEdit(getTableRow().getItem()));
                deleteBtn.setOnAction(e -> handleDelete(getTableRow().getItem()));
            }
            @Override protected void updateItem(CourtCase c, boolean empty) {
                super.updateItem(c, empty);
                setText(null);
                if (empty || c == null) { setGraphic(null); return; }
                setGraphic(actions);
                getTableRow().setOnMouseEntered(e -> actions.setVisible(true));
                getTableRow().setOnMouseExited(e -> actions.setVisible(false));
            }
        });

        tv.getColumns().addAll(numCol, caseIdCol, partyCol, typeCol, statusCol, dateCol, actionsCol);
        tv.setPlaceholder(new Label("No cases found"));
        tv.setFixedCellSize(54);
        tv.setPrefHeight(54 * pageSize + 44); // rows + header

        String hoverBg = tm.isDark() ? "#ffffff08" : "#00000008";
        tv.setRowFactory(tv2 -> {
            TableRow<CourtCase> rowNode = new TableRow<>();
            rowNode.setCursor(javafx.scene.Cursor.HAND);
            rowNode.setOnMouseEntered(e -> { if (!rowNode.isEmpty()) rowNode.setStyle("-fx-background-color: " + hoverBg + ";"); });
            rowNode.setOnMouseExited(e -> rowNode.setStyle(""));
            rowNode.setOnMouseClicked(e -> { if (!rowNode.isEmpty()) handleView(rowNode.getItem()); });
            MenuItem viewItem    = new MenuItem("Open Case");
            viewItem.setOnAction(e -> handleView(rowNode.getItem()));
            MenuItem editItem    = new MenuItem("Edit…");
            editItem.setOnAction(e -> handleEdit(rowNode.getItem()));
            MenuItem advanceItem = new MenuItem("Advance Stage…");
            advanceItem.setOnAction(e -> handleAdvanceStage(rowNode.getItem()));
            MenuItem deleteItem  = new MenuItem("Delete");
            deleteItem.setOnAction(e -> handleDelete(rowNode.getItem()));
            ContextMenu menu = new ContextMenu(viewItem, editItem, advanceItem, deleteItem);
            rowNode.contextMenuProperty().bind(
                javafx.beans.binding.Bindings.when(rowNode.emptyProperty())
                    .then((ContextMenu) null).otherwise(menu));
            return rowNode;
        });
        return tv;
    }

    // ── Attention infra (chips not shown in UI but back-end still uses them) ─

    private Button makeAttentionChip(String mode, Feather icon, String label, String color) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(13);
        fi.setIconColor(Color.web(color));
        Label countLbl = new Label("—");
        countLbl.setFont(Font.font("Inter", FontWeight.BOLD, 12));
        countLbl.setStyle("-fx-text-fill: " + color + ";");
        attentionCountLabels.put(mode, countLbl);
        Label textLbl = new Label(label);
        textLbl.setFont(Font.font("Inter", 12));
        HBox box = new HBox(6, fi, countLbl, textLbl);
        box.setAlignment(Pos.CENTER_LEFT);
        Button chip = new Button();
        chip.setGraphic(box);
        chip.setStyle(attentionChipStyle(mode, color, false));
        chip.setOnAction(e -> toggleAttentionMode(mode));
        attentionChips.put(mode, chip);
        return chip;
    }

    private String attentionChipStyle(String mode, String color, boolean active) {
        if (active) {
            return "-fx-background-color: " + color + "22; -fx-border-color: " + color +
                   "; -fx-border-radius: 16; -fx-background-radius: 16; -fx-padding: 6 14; -fx-cursor: hand;";
        }
        return "-fx-background-color: transparent; -fx-border-color: " + tm.cardBorder() +
               "; -fx-border-radius: 16; -fx-background-radius: 16; -fx-padding: 6 14; -fx-cursor: hand;";
    }

    private static final Map<String, String> ATTENTION_DESCRIPTIONS = Map.of(
        "OVERDUE",    "cases with overdue pending deadlines",
        "NO_HEARING", "open cases with no hearing date scheduled",
        "STALE",      "open cases with no activity for 30+ days",
        "DANGER",     "cases flagged as danger files"
    );

    private void toggleAttentionMode(String mode) {
        attentionMode = mode.equals(attentionMode) ? null : mode;
        for (Map.Entry<String, Button> entry : attentionChips.entrySet()) {
            String chipColor = switch (entry.getKey()) {
                case "NO_HEARING" -> tm.accentOrange();
                case "STALE"      -> tm.accentBlue();
                default           -> tm.accentRed();
            };
            entry.getValue().setStyle(attentionChipStyle(entry.getKey(), chipColor,
                entry.getKey().equals(attentionMode)));
        }
        boolean active = attentionMode != null;
        attentionBanner.setVisible(active);
        attentionBanner.setManaged(active);
        if (active) {
            attentionBanner.setText("Showing " + ATTENTION_DESCRIPTIONS.get(attentionMode) +
                " — click the chip again to show all cases.");
        }
        pageCache.clear();
        currentPage = 0;
        loadPage();
    }

    private void toggleFilterPanel(Button refineBtn, String cardBorder, boolean dark) {
        filterVisible = !filterVisible;
        filterPanel.setVisible(filterVisible);
        filterPanel.setManaged(filterVisible);
        if (filterVisible) {
            refineBtn.setStyle("-fx-background-color: " + tm.accentBlue() + "22;" +
                "-fx-border-color: " + tm.accentBlue() + ";" +
                "-fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 10 16; -fx-cursor: hand;");
        } else {
            refineBtn.setStyle("-fx-background-color: " + (dark ? "#ffffff0a" : "#ffffff") + ";" +
                "-fx-border-color: " + cardBorder + ";" +
                "-fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 10 16; -fx-cursor: hand;");
        }
    }

    // ── Retained helpers ─────────────────────────────────────────────────────

    private String categoryBg(String cat) {
        return switch (cat) {
            case "Criminal"   -> tm.badgeCriminalBg();
            case "Traffic"    -> tm.badgeTrafficBg();
            case "Civil"      -> tm.badgeCivilBg();
            case "Succession" -> tm.badgeSuccessionBg();
            case "Children"   -> tm.badgeChildrenBg();
            default           -> tm.badgeOtherBg();
        };
    }

    private String categoryText(String cat) {
        return switch (cat) {
            case "Criminal"   -> tm.badgeCriminalText();
            case "Traffic"    -> tm.badgeTrafficText();
            case "Civil"      -> tm.badgeCivilText();
            case "Succession" -> tm.badgeSuccessionText();
            case "Children"   -> tm.badgeChildrenText();
            default           -> tm.badgeOtherText();
        };
    }

    private VBox buildStagePipeline(CourtCase c) {
        String stage = WorkflowPredefs.mapStatus(c.getCaseStatus());
        int stageIdx = WorkflowPredefs.STATUSES.indexOf(stage);
        if (stageIdx < 0) stageIdx = 0;
        String stageColor = stageAccentColor(stage);
        String inactive = tm.isDark() ? "#454545" : "#cfcfcf";
        HBox dots = new HBox(0);
        dots.setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < WorkflowPredefs.STATUSES.size(); i++) {
            javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(i == stageIdx ? 5 : 3.5);
            dot.setFill(Color.web(i <= stageIdx ? stageColor : "transparent"));
            dot.setStroke(Color.web(i <= stageIdx ? stageColor : inactive));
            dot.setStrokeWidth(1.5);
            Tooltip.install(dot, new Tooltip(WorkflowPredefs.STATUSES.get(i)));
            dots.getChildren().add(dot);
            if (i < WorkflowPredefs.STATUSES.size() - 1) {
                Region link = new Region();
                link.setPrefSize(14, 2);
                link.setMaxHeight(2);
                link.setStyle("-fx-background-color: " + (i < stageIdx ? stageColor : inactive) + ";");
                dots.getChildren().add(link);
            }
        }
        Label info = new Label(stage + daysInStageSuffix(c));
        info.setFont(Font.font("Inter", 11));
        info.getStyleClass().add("text-muted");
        VBox box = new VBox(4, dots, info);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private String daysInStageSuffix(CourtCase c) {
        java.time.LocalDateTime since = stageChangedAt.get(c.getCaseId());
        if (since == null && c.getUpdatedAt() != null) since = c.getUpdatedAt();
        if (since == null && c.getFilingDate() != null) since = c.getFilingDate().atStartOfDay();
        if (since == null) return "";
        long days = java.time.temporal.ChronoUnit.DAYS.between(since.toLocalDate(), java.time.LocalDate.now());
        return " • " + days + "d in stage";
    }

    private String stageAccentColor(String stage) {
        return switch (stage) {
            case "Registered" -> tm.accentBlue();
            case "Mention"    -> tm.accentOrange();
            case "Hearing"    -> "#c9a227";
            case "Ruling"     -> tm.accentPurple();
            case "Appeal"     -> tm.accentRed();
            case "Closed"     -> tm.accentGreen();
            default           -> tm.accentBlue();
        };
    }

    private String statusBadgeStyle(String status) {
        String s = WorkflowPredefs.mapStatus(status);
        return switch (s) {
            case "Registered" -> String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                tm.badgeOpenBg(), tm.badgeOpenText());
            case "Mention" -> String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                tm.badgeTrafficBg(), tm.badgeTrafficText());
            case "Hearing" -> "-fx-background-color: #c9a22733; -fx-text-fill: #c9a227; -fx-background-radius: 4;";
            case "Ruling" -> String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                tm.badgeCivilBg(), tm.badgeCivilText());
            case "Appeal" -> String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                tm.badgeSuccessionBg(), tm.badgeSuccessionText());
            case "Closed" -> String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                tm.badgeClosedBg(), tm.badgeClosedText());
            default -> "-fx-background-color: #66666633; -fx-text-fill: #666666; -fx-background-radius: 4;";
        };
    }

    private void refreshTable() {
        String query    = searchField.getText().trim();
        String status   = statusFilter.getValue();
        String category = categoryFilter.getValue();
        if (!query.isEmpty()) {
            caseRepo.search(query, cases -> Platform.runLater(() -> caseList.setAll(cases)));
        } else {
            caseRepo.getByStatusAndCategory(status, category, cases -> Platform.runLater(() -> caseList.setAll(cases)));
        }
    }

    private Button iconBtn(Feather icon, String tooltip, String color) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(16);
        fi.setIconColor(Color.web(color));
        Button btn = new Button();
        btn.setGraphic(fi);
        btn.setTooltip(new Tooltip(tooltip));
        btn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;");
        btn.setOnMouseEntered(e -> btn.setStyle(String.format(
            "-fx-background-color: %s18; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;", color)));
        btn.setOnMouseExited(e -> btn.setStyle(
            "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;"));
        return btn;
    }

    // ── Action handlers ───────────────────────────────────────────────────────

    private void handleAdd() {
        if (onEditCase != null) onEditCase.accept(null);
    }

    private void handleView(CourtCase c) {
        if (onViewDetail != null) onViewDetail.accept(c);
    }

    private void handleEdit(CourtCase c) {
        if (onEditCase != null) onEditCase.accept(c);
    }

    private void handleDelete(CourtCase c) {
        Dialog<Boolean> confirm = new Dialog<>();
        confirm.setTitle("Confirm Deletion");
        confirm.setHeaderText(null);
        confirm.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(confirm);

        VBox content = new VBox(12);
        content.setPadding(new Insets(16, 24, 8, 24));
        content.setPrefWidth(400);

        FontIcon warnIcon = new FontIcon(Feather.ALERT_TRIANGLE);
        warnIcon.setIconSize(28);
        warnIcon.setIconColor(Color.web(tm.accentRed()));

        Label titleLabel = new Label("Delete case " + c.getCaseNumber() + "?");
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 16));

        HBox titleRow = new HBox(12, warnIcon, titleLabel);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Label detailLabel = new Label("This case will be soft-deleted from the system. " +
            "The record can be restored later if needed.\n\n" +
            "Title: " + (c.getCaseTitle() != null ? c.getCaseTitle() : "—"));
        detailLabel.setWrapText(true);
        detailLabel.getStyleClass().add("text-muted");

        content.getChildren().addAll(titleRow, detailLabel);
        confirm.getDialogPane().setContent(content);

        ButtonType deleteType = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        confirm.getDialogPane().getButtonTypes().addAll(deleteType, ButtonType.CANCEL);
        Button deleteBtn = (Button) confirm.getDialogPane().lookupButton(deleteType);
        deleteBtn.setStyle("-fx-background-color: " + tm.accentRed() + "; -fx-text-fill: white;");

        confirm.setResultConverter(bt -> bt == deleteType);
        Optional<Boolean> result = confirm.showAndWait();
        if (result.isPresent() && result.get()) {
            caseRepo.delete(c.getCaseId(), this::refreshTable);
        }
    }

    private void handleAdvanceStage(CourtCase c) {
        if (c == null) return;
        String currentStage = WorkflowPredefs.mapStatus(c.getCaseStatus());
        List<String> targets = WorkflowPredefs.STATUSES.stream()
            .filter(s -> !s.equals(currentStage) && WorkflowPredefs.isValidTransition(currentStage, s))
            .toList();
        if (targets.isEmpty()) {
            Toast.showInfo("No valid stage transitions from " + currentStage + ".");
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Advance Stage — " + c.getCaseNumber());
        DialogHelper.style(dialog);
        dialog.setHeaderText(null);
        dialog.initModality(Modality.APPLICATION_MODAL);
        DialogHelper.style(dialog);

        Label fromLbl = new Label("Current stage: " + currentStage);
        fromLbl.setFont(Font.font("Inter", FontWeight.BOLD, 13));

        ComboBox<String> stageBox = new ComboBox<>(FXCollections.observableArrayList(targets));
        stageBox.setValue(targets.get(0));
        stageBox.setPrefWidth(280);

        TextArea notesArea = new TextArea();
        notesArea.setPrefRowCount(3);
        notesArea.setWrapText(true);
        notesArea.setText(WorkflowPredefs.getShuffledNotesFor(targets.get(0)).get(0));
        stageBox.setOnAction(e ->
            notesArea.setText(WorkflowPredefs.getShuffledNotesFor(stageBox.getValue()).get(0)));

        VBox content = new VBox(10, fromLbl,
            new Label("Advance to:"), stageBox,
            new Label("Transition notes:"), notesArea);
        content.setPadding(new Insets(16, 24, 8, 24));
        content.setPrefWidth(360);
        dialog.getDialogPane().setContent(content);

        ButtonType advanceType = new ButtonType("Advance", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(advanceType, ButtonType.CANCEL);

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == advanceType) {
                String newStage = stageBox.getValue();
                caseRepo.transitionStatus(c.getCaseId(), newStage, notesArea.getText(), () ->
                    Platform.runLater(() -> {
                        Toast.showSuccess(c.getCaseNumber() + " advanced to " + newStage + ".");
                        refresh();
                    }));
            }
        });
    }

    public Parent getRoot() { return root; }
}
