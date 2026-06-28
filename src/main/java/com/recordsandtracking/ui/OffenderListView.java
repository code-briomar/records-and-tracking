package com.recordsandtracking.ui;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import com.recordsandtracking.dao.CaseDao;
import com.recordsandtracking.model.CaseParticipant;
import com.recordsandtracking.model.Person;
import com.recordsandtracking.repository.PersonRepository;
import com.recordsandtracking.util.DialogUtil;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Modality;

public class OffenderListView {
    private final VBox root;
    private final PersonRepository personRepo = PersonRepository.getInstance();
    private final ThemeManager tm = ThemeManager.getInstance();
    private final Consumer<Person> onViewDetail;
    private TableView<Person> table;
    private ObservableList<Person> personList;
    private Label placeholderLabel;
    private TextField searchField;
    private Label totalOffendersLabel;
    private Label addedThisWeekLabel;
    private Label addedThisWeekPctLabel;
    private Label showingLabel;
    private HBox paginationBox;
    private Button prevBtn, nextBtn;
    private int currentPage = 0;
    private final int pageSize = 10;
    private int totalCount = 0;
    private final Map<String, List<Person>> pageCache = new LinkedHashMap<>(5, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Person>> eldest) {
            return size() > 5;
        }
    };

    private static final DateTimeFormatter DOB_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy");

    public OffenderListView(Consumer<Person> onViewDetail) {
        this.onViewDetail = onViewDetail;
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
        personRepo.countAll(count -> Platform.runLater(() ->
            totalOffendersLabel.setText(String.format("%,d", count))));

        personRepo.countAddedThisWeek(thisWeek ->
            personRepo.countAddedLastWeek(lastWeek -> Platform.runLater(() -> {
                addedThisWeekLabel.setText(String.format("%,d", thisWeek));
                if (lastWeek > 0) {
                    int pct = (int) Math.round(((double)(thisWeek - lastWeek) / lastWeek) * 100);
                    String sign = pct >= 0 ? "+" : "";
                    addedThisWeekPctLabel.setText(sign + pct + "%");
                    addedThisWeekPctLabel.setVisible(true);
                    addedThisWeekPctLabel.setManaged(true);
                    String pctColor = pct >= 0 ? "#16a34a" : tm.accentRed();
                    addedThisWeekPctLabel.setStyle(String.format(
                        "-fx-background-color: %s33; -fx-text-fill: %s;" +
                        "-fx-background-radius: 4; -fx-padding: 2 6; -fx-font-size: 11;",
                        pctColor, pctColor));
                } else {
                    addedThisWeekPctLabel.setVisible(false);
                    addedThisWeekPctLabel.setManaged(false);
                }
            })));
    }

    private String buildCacheKey(int page) {
        String query = searchField.getText();
        return (query != null ? query : "") + "|" + page;
    }

    private void loadPage() {
        String query = searchField.getText();
        String cacheKey = buildCacheKey(currentPage);
        int offset = currentPage * pageSize;

        List<Person> cached = pageCache.get(cacheKey);
        if (cached != null) {
            personList.setAll(cached);
            updatePlaceholder(query != null && !query.isEmpty() ? "No matching persons found" : "No persons in the system");
            personRepo.countAll(count -> Platform.runLater(() -> {
                totalCount = count;
                updatePaginationControls();
            }));
            preloadNextPage();
            return;
        }

        if (query != null && !query.isEmpty()) {
            personRepo.search(query, persons -> {
                int count = persons.size();
                List<Person> paged = persons.stream().skip(offset).limit(pageSize).toList();
                pageCache.put(buildCacheKey(currentPage), paged);
                Platform.runLater(() -> {
                    personList.setAll(paged);
                    totalCount = count;
                    updatePlaceholder(count == 0 ? "No matching persons found" : null);
                    updatePaginationControls();
                });
                preloadNextPage();
            });
        } else {
            personRepo.getAllPaginated(offset, pageSize, persons -> {
                pageCache.put(buildCacheKey(currentPage), persons);
                personRepo.countAll(count -> {
                    Platform.runLater(() -> {
                        personList.setAll(persons);
                        totalCount = count;
                        updatePlaceholder(count == 0 ? "No persons in the system" : null);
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
        String nextKey = buildCacheKey(currentPage + 1);
        if (pageCache.containsKey(nextKey)) return;
        String query = searchField.getText();
        int nextOffset = (currentPage + 1) * pageSize;
        if (query != null && !query.isEmpty()) {
            personRepo.search(query, persons -> {
                if (persons.size() > nextOffset)
                    pageCache.put(nextKey, persons.stream().skip(nextOffset).limit(pageSize).toList());
            });
        } else {
            personRepo.getAllPaginated(nextOffset, pageSize, persons -> {
                if (!persons.isEmpty()) pageCache.put(nextKey, persons);
            });
        }
    }

    private void updatePaginationControls() {
        int totalPages = (int) Math.ceil((double) totalCount / pageSize);
        int offset = currentPage * pageSize;
        int from = totalCount == 0 ? 0 : offset + 1;
        int to = Math.min(offset + pageSize, totalCount);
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

        // ── Header row ────────────────────────────────────────────────────────
        Label pageTitle = new Label("Person Registry");
        pageTitle.setFont(Font.font("Inter", FontWeight.BOLD, 36));
        Label pageSubtitle = new Label("Manage litigants, accused persons, and legal representatives.");
        pageSubtitle.getStyleClass().add("text-muted");
        pageSubtitle.setFont(Font.font("Inter", 13));
        VBox titleBox = new VBox(4, pageTitle, pageSubtitle);

        totalOffendersLabel   = new Label("—");
        addedThisWeekLabel    = new Label("—");
        addedThisWeekPctLabel = new Label();
        addedThisWeekPctLabel.setVisible(false);
        addedThisWeekPctLabel.setManaged(false);

        VBox totalCell = statCell("TOTAL PERSONS",   totalOffendersLabel, false);
        VBox weekCell  = statCell("ADDED THIS WEEK", addedThisWeekLabel,  false);
        Region d1 = statDivider();
        HBox statStrip = new HBox(totalCell, d1, weekCell);
        statStrip.setAlignment(Pos.CENTER_LEFT);
        statStrip.setStyle("-fx-background-color: transparent; -fx-border-color: " + cardBorder +
            "; -fx-border-radius: 10; -fx-background-radius: 10;");

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        HBox headerRow = new HBox(titleBox, headerSpacer, statStrip);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        headerRow.setPadding(new Insets(32, 40, 16, 40));

        // ── Controls row ──────────────────────────────────────────────────────
        searchField = new TextField();
        searchField.textProperty().addListener((obs, o, n) -> { pageCache.clear(); currentPage = 0; loadPage(); });

        Button filterBtn = ghostBtn(Feather.FILTER, "Filter", cardBorder, dark);
        Button sortBtn   = ghostBtn(Feather.LIST,   "Sort",   cardBorder, dark);
        filterBtn.setOnAction(e -> Toast.showInfo("Use global search to filter persons."));
        sortBtn.setOnAction(e -> Toast.showInfo("Sorted by registration date."));

        Label addLink = new Label("+ Register Person");
        addLink.setFont(Font.font("Inter", 13));
        addLink.setStyle("-fx-cursor: hand; -fx-text-fill: " + tm.accentBlue() + ";");
        addLink.setOnMouseClicked(e -> handleAdd());

        Region ctrlSpacer = new Region();
        HBox.setHgrow(ctrlSpacer, Priority.ALWAYS);
        HBox controlsRow = new HBox(new HBox(8, filterBtn, sortBtn), ctrlSpacer, addLink);
        controlsRow.setAlignment(Pos.CENTER_LEFT);
        controlsRow.setPadding(new Insets(8, 40, 12, 40));

        // ── Table ─────────────────────────────────────────────────────────────
        table = createTable();
        personList = FXCollections.observableArrayList();
        table.setItems(personList);
        placeholderLabel = new Label("Loading...");
        table.setPlaceholder(placeholderLabel);
        table.setStyle("-fx-border-color: transparent;");
        VBox.setVgrow(table, Priority.ALWAYS);

        // ── Footer ────────────────────────────────────────────────────────────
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
        VBox.setMargin(tableCard, new Insets(0, 40, 32, 40));

        root.getChildren().addAll(headerRow, controlsRow, tableCard);
    }

    private VBox statCell(String labelText, Label valueLabel, boolean red) {
        Label lbl = new Label(labelText);
        lbl.setFont(Font.font("Inter", 10));
        lbl.getStyleClass().add("text-muted");
        valueLabel.setFont(Font.font("Inter", FontWeight.BOLD, 28));
        if (red) valueLabel.setStyle("-fx-text-fill: " + tm.accentRed() + ";");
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

    private Button ghostBtn(Feather icon, String text, String cardBorder, boolean dark) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(13);
        String style = "-fx-background-color: " + (dark ? "#ffffff0a" : "#f5f5f5") +
            "; -fx-border-color: " + cardBorder +
            "; -fx-border-radius: 8; -fx-background-radius: 8;" +
            "-fx-padding: 8 16; -fx-cursor: hand; -fx-font-size: 12;";
        Button btn = new Button(text);
        btn.setGraphic(fi);
        btn.setStyle(style);
        return btn;
    }

    // ── Table ────────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private TableView<Person> createTable() {
        TableView<Person> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        // 0. #
        TableColumn<Person, Integer> numCol = new TableColumn<>("#");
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

        // 1. NAME
        TableColumn<Person, Person> nameCol = new TableColumn<>("NAME");
        nameCol.setPrefWidth(200);
        nameCol.setMinWidth(140);
        nameCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        nameCol.setCellFactory(col -> new TableCell<>() {
            private final Label nameLbl = new Label();
            private final Label subLbl  = new Label();
            private final VBox  box     = new VBox(2, nameLbl, subLbl);
            {
                nameLbl.setFont(Font.font("Inter", FontWeight.BOLD, 13));
                subLbl.setFont(Font.font("Inter", 11));
                subLbl.getStyleClass().add("text-muted");
            }
            @Override protected void updateItem(Person p, boolean empty) {
                super.updateItem(p, empty);
                setText(null);
                if (empty || p == null) { setGraphic(null); return; }
                String first = p.getFirstName() != null ? p.getFirstName() : "";
                String last  = p.getLastName()  != null ? p.getLastName()  : "";
                nameLbl.setText((first + " " + last).trim().toUpperCase());
                String id = p.getNationalId();
                subLbl.setText(id != null && !id.isBlank() ? "ID: " + id : "No ID recorded");
                setGraphic(box);
            }
        });

        // 2. GENDER
        TableColumn<Person, String> genderCol = new TableColumn<>("GENDER");
        genderCol.setPrefWidth(100);
        genderCol.setCellValueFactory(cd -> new SimpleStringProperty(
            cd.getValue().getGender() != null ? cd.getValue().getGender() : ""));
        genderCol.setCellFactory(col -> new TableCell<>() {
            private final Label lbl = new Label();
            { lbl.setFont(Font.font("Inter", 13)); }
            @Override protected void updateItem(String g, boolean empty) {
                super.updateItem(g, empty);
                setText(null);
                if (empty || g == null || g.isBlank()) { setGraphic(null); return; }
                boolean dark = tm.isDark();
                String color = "Male".equalsIgnoreCase(g) ? tm.accentBlue() : "#e879a0";
                lbl.setText(g.toUpperCase());
                lbl.setStyle("-fx-background-color: " + color + "22; -fx-text-fill: " + color +
                    "; -fx-border-color: " + color + "44; -fx-border-radius: 4; -fx-background-radius: 4;" +
                    "-fx-padding: 3 10; -fx-font-size: 10;");
                setGraphic(lbl);
            }
        });

        // 3. DATE OF BIRTH
        TableColumn<Person, String> dobCol = new TableColumn<>("DATE OF BIRTH");
        dobCol.setPrefWidth(130);
        dobCol.setCellValueFactory(cd -> {
            LocalDate dob = cd.getValue().getDob();
            return new SimpleStringProperty(dob != null ? dob.format(DOB_FMT) : "");
        });
        dobCol.setCellFactory(col -> new TableCell<>() {
            private final Label lbl = new Label();
            { lbl.setFont(Font.font("Inter", 12)); lbl.getStyleClass().add("text-muted"); }
            @Override protected void updateItem(String d, boolean empty) {
                super.updateItem(d, empty);
                setText(null);
                if (empty || d == null || d.isBlank()) { setGraphic(null); return; }
                lbl.setText(d);
                setGraphic(lbl);
            }
        });

        // 4. PHONE
        TableColumn<Person, String> phoneCol = new TableColumn<>("PHONE");
        phoneCol.setPrefWidth(140);
        phoneCol.setCellValueFactory(cd -> new SimpleStringProperty(
            cd.getValue().getPhoneNumber() != null ? cd.getValue().getPhoneNumber() : ""));
        phoneCol.setCellFactory(col -> new TableCell<>() {
            private final Label lbl = new Label();
            { lbl.setFont(Font.font("Inter", 12)); }
            @Override protected void updateItem(String ph, boolean empty) {
                super.updateItem(ph, empty);
                setText(null);
                if (empty || ph == null || ph.isBlank()) { setGraphic(null); return; }
                lbl.setText(ph);
                setGraphic(lbl);
            }
        });

        // 5. ACTIONS (hover)
        TableColumn<Person, Person> actionsCol = new TableColumn<>("");
        actionsCol.setPrefWidth(170);
        actionsCol.setMinWidth(170);
        actionsCol.setMaxWidth(170);
        actionsCol.setSortable(false);
        actionsCol.setCellValueFactory(cd -> new SimpleObjectProperty<>(cd.getValue()));
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button openBtn   = actionRowBtn("Open",   Feather.EXTERNAL_LINK, tm.accentBlue());
            private final Button editBtn   = actionRowBtn("Edit",   Feather.EDIT_2,        tm.sidebarMuted());
            private final Button deleteBtn = actionRowBtn("Delete", Feather.TRASH_2,       tm.accentRed());
            private final HBox   actions   = new HBox(4, openBtn, editBtn, deleteBtn);
            {
                actions.setAlignment(Pos.CENTER_RIGHT);
                actions.setVisible(false);
                openBtn.setOnAction(e   -> handleView(getTableRow().getItem()));
                editBtn.setOnAction(e   -> handleEdit(getTableRow().getItem()));
                deleteBtn.setOnAction(e -> handleDelete(getTableRow().getItem()));
            }
            @Override protected void updateItem(Person p, boolean empty) {
                super.updateItem(p, empty);
                setText(null);
                if (empty || p == null) { setGraphic(null); return; }
                setGraphic(actions);
                getTableRow().setOnMouseEntered(e -> actions.setVisible(true));
                getTableRow().setOnMouseExited(e -> actions.setVisible(false));
            }
        });

        tv.getColumns().addAll(numCol, nameCol, genderCol, dobCol, phoneCol, actionsCol);
        tv.setPlaceholder(new Label("No persons found"));
        tv.setFixedCellSize(54);
        tv.setPrefHeight(54 * pageSize + 44);

        String hoverBg = tm.isDark() ? "#ffffff08" : "#00000008";
        tv.setRowFactory(tv2 -> {
            TableRow<Person> rowNode = new TableRow<>();
            rowNode.setCursor(javafx.scene.Cursor.HAND);
            rowNode.setOnMouseEntered(e -> { if (!rowNode.isEmpty()) rowNode.setStyle("-fx-background-color: " + hoverBg + ";"); });
            rowNode.setOnMouseExited(e -> rowNode.setStyle(""));
            rowNode.setOnMouseClicked(e -> { if (!rowNode.isEmpty()) handleView(rowNode.getItem()); });
            MenuItem openItem   = new MenuItem("Open Person");
            openItem.setOnAction(e -> handleView(rowNode.getItem()));
            MenuItem editItem   = new MenuItem("Edit…");
            editItem.setOnAction(e -> handleEdit(rowNode.getItem()));
            MenuItem deleteItem = new MenuItem("Delete");
            deleteItem.setOnAction(e -> handleDelete(rowNode.getItem()));
            ContextMenu menu = new ContextMenu(openItem, editItem, deleteItem);
            rowNode.contextMenuProperty().bind(
                Bindings.when(rowNode.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            return rowNode;
        });
        return tv;
    }

    private Button actionRowBtn(String text, Feather icon, String color) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(12);
        fi.setIconColor(Color.web(color));
        Button btn = new Button(text);
        btn.setGraphic(fi);
        btn.setFont(Font.font("Inter", 11));
        btn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + color +
            "; -fx-cursor: hand; -fx-padding: 4 8; -fx-border-color: " + color +
            "44; -fx-border-radius: 4; -fx-background-radius: 4;");
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: " + color +
            "22; -fx-text-fill: " + color + "; -fx-cursor: hand; -fx-padding: 4 8;" +
            "-fx-border-color: " + color + "; -fx-border-radius: 4; -fx-background-radius: 4;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + color +
            "; -fx-cursor: hand; -fx-padding: 4 8; -fx-border-color: " + color +
            "44; -fx-border-radius: 4; -fx-background-radius: 4;"));
        return btn;
    }

    private void refreshTable() {
        currentPage = 0;
        pageCache.clear();
        loadPage();
    }

    private void handleAdd() {
        OffenderFormDialog dialog = new OffenderFormDialog(null);
        Optional<OffenderFormDialog.PersonCaseLink> result = dialog.showAndWait();
        result.ifPresent(link -> {
            personRepo.save(link.getPerson(), () -> {
                if (link.getCourtCase() != null && link.getCourtCase().getCaseId() != null) {
                    CaseParticipant cp = new CaseParticipant();
                    cp.setCaseId(link.getCourtCase().getCaseId());
                    cp.setPersonId(link.getPerson().getPersonId());
                    cp.setRoleType("Accused");
                    new CaseDao().addParticipant(cp);
                }
                Platform.runLater(this::refreshTable);
            });
        });
    }

    private void handleExport() {
        Dialog<Void> info = new Dialog<>();
        info.setTitle("Export Registry");
        info.setHeaderText(null);
        info.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(info);
        Label msg = new Label("Export functionality coming soon.\nThis will generate a PDF or CSV of the current records.");
        msg.setWrapText(true);
        VBox content = new VBox(msg);
        content.setPadding(new Insets(16, 24, 8, 24));
        info.getDialogPane().setContent(content);
        info.getDialogPane().getButtonTypes().add(ButtonType.OK);
        info.showAndWait();
    }

    private Button iconBtn(Feather icon, String tooltip, String color) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(16);
        fi.setIconColor(Color.web(color));
        Button btn = new Button();
        btn.setGraphic(fi);
        btn.setTooltip(new Tooltip(tooltip));
        btn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;");
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: " + color + "18; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;"));
        return btn;
    }

    private void handleView(Person p) {
        if (onViewDetail != null) onViewDetail.accept(p);
    }

    private void handleEdit(Person p) {
        OffenderFormDialog dialog = new OffenderFormDialog(p);
        Optional<OffenderFormDialog.PersonCaseLink> result = dialog.showAndWait();
        result.ifPresent(link -> personRepo.save(link.getPerson(), this::refreshTable));
    }

    private void handleDelete(Person p) {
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

        Label titleLabel = new Label("Delete " + p.getFullName() + "?");
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 16));

        HBox titleRow = new HBox(12, warnIcon, titleLabel);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        String nationalId = (p.getNationalId() != null && !p.getNationalId().isBlank()) ? p.getNationalId() : "—";
        Label detailLabel = new Label("This person will be soft-deleted from the system. " +
            "Their record can be restored later if needed.\n\nNational ID: " + nationalId);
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
            personRepo.delete(p.getPersonId(), this::refreshTable);
        }
    }

    public Parent getRoot() { return root; }
}
