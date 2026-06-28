package com.recordsandtracking.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.io.File;
import java.util.logging.Logger;
import java.util.logging.Level;

import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import com.recordsandtracking.dao.CaseDao;
import com.recordsandtracking.dao.PersonDao;
import com.recordsandtracking.model.CaseParticipant;
import com.recordsandtracking.model.CourtCase;
import com.recordsandtracking.model.Person;
import com.recordsandtracking.repository.CaseRepository;
import com.recordsandtracking.sync.SyncStatus;
import com.recordsandtracking.sync.CourtContext;
import com.recordsandtracking.update.UpdateInfo;
import com.recordsandtracking.util.DialogUtil;
import com.recordsandtracking.util.VersionPreferences;

import javafx.application.Platform;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.animation.PauseTransition;
import java.time.format.DateTimeFormatter;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Modality;
import javafx.util.Duration;

public class MainView {
    private static final Logger LOGGER = Logger.getLogger(MainView.class.getName());

    private final BorderPane root;
    private final StackPane contentArea;
    private final String username;
    private final Runnable onLogout;
    private final List<Button> navButtons = new ArrayList<>();
    private Button activeButton;
    private String currentPage = "dashboard";
    private String previousPage = "dashboard";
    private boolean showingDetail = false;
    private final ThemeManager tm = ThemeManager.getInstance();
    private boolean sidebarCollapsed = false;
    private String settingsReturnPage = "dashboard";
    private VBox sidebar;

    private static final double EXPANDED_WIDTH = 240;
    private static final double COLLAPSED_WIDTH = 64;

    // Elements that hide/show on collapse
    private final List<Label> navLabels = new ArrayList<>();
    private VBox titleBox;
    private VBox userInfo;
    private Button logoutBtn;
    private Label settingsLabel;

    // Update notification
    private StackPane centerWrapper;
    private UpdateNotificationBar updateBar;

    // Global Search Elements
    private TextField globalSearchField;
    private StackPane searchFieldContainer;
    private StackPane searchResultsOverlay;
    private VBox searchResultsList;
    private ScrollPane resultsScrollPane;
    private List<CourtCase> currentSearchResults = new ArrayList<>();
    private int selectedSearchResultIndex = -1;
    private PauseTransition searchDebouncer;

    // Notifications & Appeals
    private NotificationCenterView notificationCenter;
    private StackPane notificationOverlay;
    private Label notificationBadge;
    private Button bellBtn;
    private AppealRegisterView cachedAppealRegister;

    // Cached views - created once, reused forever
    private DashboardView cachedDashboard;
    private CaseListView cachedCases;
    private OffenderListView cachedOffenders;
    private RegistryPortalView cachedRegistryPortal;
    private ReportsView cachedReports;
    private BenchModeView cachedBenchMode;
    private UserManagementView cachedUserMgmt;
    private ScrollPane cachedSettings;

    public MainView(String username, Runnable onLogout) {
        this.username = username;
        this.onLogout = onLogout;
        this.root = new BorderPane();
        this.contentArea = new StackPane();
        buildUI();

        // Close notification center when clicking outside
        root.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, event -> {
                    if (notificationCenter != null && notificationCenter.isShowing()) {
                        if (event.getTarget() instanceof javafx.scene.Node) {
                            javafx.scene.Node target = (javafx.scene.Node) event.getTarget();
                            boolean inside = false;
                            javafx.scene.Node n = target;
                            while (n != null) {
                                if (n == notificationCenter.getRoot() || n == bellBtn) {
                                    inside = true;
                                    break;
                                }
                                n = n.getParent();
                            }
                            if (!inside) {
                                notificationCenter.hide();
                            }
                        } else {
                            notificationCenter.hide();
                        }
                    }
                });
            }
        });

        navigateTo("cases");
    }

    private VBox mainLayout;

    private void buildUI() {
        sidebar = buildSidebar();
        root.setLeft(sidebar);
        contentArea.setPadding(new Insets(0));

        // Bind content area background to look soft and premium in light mode (#f7f6f3)
        contentArea.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean dark = tm.isDark();
            String bg = dark ? "#191919" : "#f7f6f3";
            return String.format("-fx-background-color: %s;", bg);
        }, tm.darkModeProperty()));

        HBox headerBar = buildHeaderBar();

        mainLayout = new VBox();
        VBox.setVgrow(contentArea, Priority.ALWAYS);
        mainLayout.getChildren().addAll(headerBar, contentArea);

        centerWrapper = new StackPane(mainLayout);
        root.setCenter(centerWrapper);

        searchResultsOverlay = buildSearchResultsOverlay(headerBar);
        centerWrapper.getChildren().add(searchResultsOverlay);

        notificationCenter = new NotificationCenterView(this::showCaseDetail);
        notificationOverlay = notificationCenter.getRoot();
        StackPane.setAlignment(notificationOverlay, Pos.TOP_RIGHT);
        StackPane.setMargin(notificationOverlay, new Insets(56, 40, 0, 0));
        centerWrapper.getChildren().add(notificationOverlay);

        com.recordsandtracking.util.NotificationService.getInstance().addListener(this::updateNotificationBadge);
        updateNotificationBadge();
    }

    /**
     * Called from App.java when an update is detected. Shows a notification bar
     * above the content area.
     */
    public void showUpdateNotification(UpdateInfo updateInfo) {
        if (updateBar != null) {
            return; // already showing
        }
        mainLayout.getChildren().add(0, updateBar);
    }

    private HBox buildHeaderBar() {
        HBox bar = new HBox(20);
        bar.setPadding(new Insets(12, 40, 12, 40));
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPrefHeight(60);
        bar.setMinHeight(60);
        bar.setMaxHeight(60);

        bar.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean dark = tm.isDark();
            String bg = dark ? "#1f1f1f" : tm.sidebarBg();
            String border = dark ? "#2e2e2e" : tm.sidebarSep();
            return String.format("-fx-background-color: %s; -fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0;", bg, border);
        }, tm.darkModeProperty()));

        FontIcon searchIcon = new FontIcon(Feather.SEARCH);
        searchIcon.setIconSize(16);
        searchIcon.setIconColor(Color.web(tm.sidebarMuted()));

        globalSearchField = new TextField();
        globalSearchField.setPromptText("Search case number, party name, judge, or filing date...");
        globalSearchField.setPrefWidth(480);
        globalSearchField.setMinWidth(300);

        globalSearchField.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean dark = tm.isDark();
            String bg = dark ? "#2b2b2b" : "#f1f0ec";
            String fg = dark ? "#ffffff" : "#37352f";
            String border = dark ? "#3a3a3a" : "#d3d2ce";
            return String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 8 72 8 36; -fx-font-size: 13px;", bg, fg, border);
        }, tm.darkModeProperty()));

        Label shortcutLabel = new Label("Ctrl + K");
        shortcutLabel.setFont(Font.font("System Mono", FontWeight.NORMAL, 10));
        shortcutLabel.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean dark = tm.isDark();
            String bg = dark ? "#3a3a3a" : "#e3e2de";
            String fg = dark ? "#aaaaaa" : "#777777";
            return String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4; -fx-padding: 2 6 2 6;", bg, fg);
        }, tm.darkModeProperty()));

        searchFieldContainer = new StackPane(globalSearchField, searchIcon, shortcutLabel);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 12));
        StackPane.setAlignment(shortcutLabel, Pos.CENTER_RIGHT);
        StackPane.setMargin(shortcutLabel, new Insets(0, 10, 0, 0));

        FontIcon clearIcon = new FontIcon(Feather.X_CIRCLE);
        clearIcon.setIconSize(16);
        clearIcon.setIconColor(Color.web(tm.sidebarMuted()));
        Button clearBtn = new Button();
        clearBtn.setGraphic(clearIcon);
        clearBtn.setStyle("-fx-background-color: transparent; -fx-padding: 4; -fx-cursor: hand;");
        clearBtn.setVisible(false);
        clearBtn.setOnAction(e -> {
            globalSearchField.clear();
            globalSearchField.requestFocus();
        });

        StackPane.setAlignment(clearBtn, Pos.CENTER_RIGHT);
        StackPane.setMargin(clearBtn, new Insets(0, 68, 0, 0));
        searchFieldContainer.getChildren().add(clearBtn);

        globalSearchField.textProperty().addListener((obs, oldVal, newVal) -> {
            boolean hasText = newVal != null && !newVal.trim().isEmpty();
            clearBtn.setVisible(hasText);
            shortcutLabel.setVisible(!hasText);
            if (hasText) {
                performSearchDebounced(newVal.trim());
            } else {
                hideSearchResults();
            }
        });

        globalSearchField.focusedProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal) {
                if (globalSearchField.getText() != null && !globalSearchField.getText().trim().isEmpty()) {
                    showSearchResults();
                }
            } else {
                new Thread(() -> {
                    try {
                        Thread.sleep(180);
                    } catch (InterruptedException ignored) {}
                    Platform.runLater(() -> {
                        if (!globalSearchField.isFocused() && (searchResultsOverlay == null || !searchResultsOverlay.isHover())) {
                            hideSearchResults();
                        }
                    });
                }).start();
            }
        });

        globalSearchField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) {
                navigateSearchResults(1);
                e.consume();
            } else if (e.getCode() == KeyCode.UP) {
                navigateSearchResults(-1);
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                selectCurrentSearchHighlight();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                hideSearchResults();
                e.consume();
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        CourtContext ctx = CourtContext.getInstance();
        String courtId = ctx.isBound() ? ctx.getCourtId() : "LOCAL";

        Label courtIdLabel = new Label(courtId);
        courtIdLabel.setFont(Font.font("Inter", FontWeight.SEMI_BOLD, 12));
        courtIdLabel.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() ->
            "-fx-text-fill: " + tm.sidebarText() + ";", tm.darkModeProperty()));

        VBox courtBox = new VBox(1, courtIdLabel);
        courtBox.setAlignment(Pos.CENTER_RIGHT);

        Button newCaseBtn = new Button("+ New Case");
        newCaseBtn.setTooltip(new Tooltip("Register a new court case (Ctrl+N)"));
        newCaseBtn.setStyle(
            "-fx-background-color: rgba(255,255,255,0.9); -fx-text-fill: #191919; -fx-font-weight: bold;" +
            "-fx-border-color: transparent; -fx-border-radius: 6; -fx-padding: 7 14; -fx-background-radius: 6;" +
            "-fx-cursor: hand; -fx-font-size: 13px;");
        newCaseBtn.setOnAction(e -> showCaseForm(null));

        FontIcon bellIcon = new FontIcon(Feather.BELL);
        bellIcon.setIconSize(16);
        bellIcon.setIconColor(Color.web(tm.sidebarMuted()));
        tm.darkModeProperty().addListener((obs, o, n) ->
            bellIcon.setIconColor(Color.web(tm.sidebarMuted())));

        notificationBadge = new Label("");
        notificationBadge.setFont(Font.font("Inter", FontWeight.BOLD, 8));
        notificationBadge.setTextFill(Color.WHITE);
        notificationBadge.setMinSize(15, 15);
        notificationBadge.setMaxSize(15, 15);
        notificationBadge.setAlignment(Pos.CENTER);
        notificationBadge.setStyle("-fx-background-color: " + tm.accentRed() + "; -fx-background-radius: 8;");
        notificationBadge.setVisible(false);
        notificationBadge.setManaged(false);

        StackPane bellBadgePane = new StackPane(bellIcon, notificationBadge);
        StackPane.setAlignment(notificationBadge, Pos.TOP_RIGHT);
        StackPane.setMargin(notificationBadge, new Insets(-7, -7, 0, 0));

        bellBtn = new Button();
        bellBtn.setGraphic(bellBadgePane);
        bellBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6; -fx-background-radius: 4;");
        bellBtn.setOnMouseEntered(e -> bellBtn.setStyle("-fx-background-color: " + (tm.isDark() ? "#ffffff0c" : "#0000000a") + "; -fx-cursor: hand; -fx-padding: 6; -fx-background-radius: 4;"));
        bellBtn.setOnMouseExited(e -> bellBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6; -fx-background-radius: 4;"));
        bellBtn.setOnAction(e -> toggleNotificationCenter());

        FontIcon helpFi = new FontIcon(Feather.HELP_CIRCLE);
        helpFi.setIconSize(16);
        helpFi.setIconColor(Color.web(tm.sidebarMuted()));
        tm.darkModeProperty().addListener((obs, o, n) -> helpFi.setIconColor(Color.web(tm.sidebarMuted())));
        Button helpBtn = new Button();
        helpBtn.setGraphic(helpFi);
        helpBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6; -fx-background-radius: 4;");
        helpBtn.setTooltip(new Tooltip("Keyboard Shortcuts & Help"));
        helpBtn.setOnMouseEntered(e -> helpBtn.setStyle("-fx-background-color: " + (tm.isDark() ? "#ffffff0c" : "#0000000a") + "; -fx-cursor: hand; -fx-padding: 6; -fx-background-radius: 4;"));
        helpBtn.setOnMouseExited(e -> helpBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6; -fx-background-radius: 4;"));
        helpBtn.setOnAction(e -> navigateTo("settings"));

        bar.getChildren().addAll(searchFieldContainer, spacer, bellBtn, helpBtn, courtBox, newCaseBtn);
        return bar;
    }

    private StackPane buildSearchResultsOverlay(HBox headerBar) {
        searchResultsList = new VBox(0);
        searchResultsList.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean dark = tm.isDark();
            String bg = dark ? "#1e1e1e" : "#ffffff";
            return "-fx-background-color: " + bg + ";";
        }, tm.darkModeProperty()));

        resultsScrollPane = new ScrollPane(searchResultsList);
        resultsScrollPane.setFitToWidth(true);
        resultsScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        resultsScrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        resultsScrollPane.setPrefWidth(540);
        resultsScrollPane.setMaxHeight(400);

        StackPane overlay = new StackPane(resultsScrollPane);
        overlay.setVisible(false);
        overlay.setManaged(false);
        overlay.setAlignment(Pos.TOP_LEFT);

        overlay.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean dark = tm.isDark();
            String border = dark ? "#353535" : "#e3e2de";
            String shadow = dark ? "rgba(0,0,0,0.6)" : "rgba(0,0,0,0.15)";
            return String.format("-fx-background-color: transparent; -fx-border-color: %s; -fx-border-width: 1; -fx-border-radius: 8; -fx-background-radius: 8; -fx-effect: dropshadow(three-pass-box, %s, 16, 0.2, 0, 4);", border, shadow);
        }, tm.darkModeProperty()));

        StackPane.setAlignment(overlay, Pos.TOP_LEFT);
        StackPane.setMargin(overlay, new Insets(56, 0, 0, 40));
        overlay.setMaxWidth(540);
        overlay.setMaxHeight(400);

        return overlay;
    }

    private void performSearchDebounced(String query) {
        if (searchDebouncer == null) {
            searchDebouncer = new PauseTransition(Duration.millis(150));
            searchDebouncer.setOnFinished(e -> performSearch(globalSearchField.getText().trim()));
        }
        searchDebouncer.playFromStart();
    }

    private void performSearch(String query) {
        if (query == null || query.isBlank()) {
            hideSearchResults();
            return;
        }

        CaseRepository.getInstance().search(query, cases -> {
            Platform.runLater(() -> {
                if (!query.equals(globalSearchField.getText().trim())) {
                    return;
                }
                updateSearchResultsList(cases);
            });
        });
    }

    private void updateSearchResultsList(List<CourtCase> cases) {
        currentSearchResults.clear();
        searchResultsList.getChildren().clear();
        selectedSearchResultIndex = -1;

        if (cases == null || cases.isEmpty()) {
            VBox noResults = new VBox(8);
            noResults.setAlignment(Pos.CENTER);
            noResults.setPadding(new Insets(24));

            FontIcon sadIcon = new FontIcon(Feather.ALERT_CIRCLE);
            sadIcon.setIconSize(24);
            sadIcon.setIconColor(Color.web(tm.sidebarMuted()));

            Label noResLabel = new Label("No matching case files found");
            noResLabel.setFont(Font.font("System", FontWeight.BOLD, 13));
            noResLabel.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
                return "-fx-text-fill: " + tm.sidebarText() + ";";
            }, tm.darkModeProperty()));

            Label hintLabel = new Label("Check spelling or try a date fragment (e.g. YYYY-MM-DD)");
            hintLabel.setFont(Font.font("System", 11));
            hintLabel.getStyleClass().add("text-muted");
            hintLabel.setWrapText(true);
            hintLabel.setAlignment(Pos.CENTER);

            noResults.getChildren().addAll(sadIcon, noResLabel, hintLabel);
            searchResultsList.getChildren().add(noResults);
            showSearchResults();
            return;
        }

        int count = Math.min(cases.size(), 15);
        for (int i = 0; i < count; i++) {
            CourtCase c = cases.get(i);
            currentSearchResults.add(c);
            searchResultsList.getChildren().add(buildSearchResultRow(c, i));
        }

        showSearchResults();
    }

    private HBox buildSearchResultRow(CourtCase c, int index) {
        Label numLabel = new Label(c.getCaseNumber() != null ? c.getCaseNumber() : "No Number");
        numLabel.setFont(Font.font("System", FontWeight.BOLD, 13));
        numLabel.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            return "-fx-text-fill: " + tm.sidebarText() + ";";
        }, tm.darkModeProperty()));

        String catColor = categoryColor(c.getCaseCategory());
        Label catBadge = new Label(c.getCaseCategory() != null ? c.getCaseCategory() : "Other");
        catBadge.setFont(Font.font("System", FontWeight.BOLD, 9));
        catBadge.setStyle(String.format("-fx-background-color: %s22; -fx-text-fill: %s; -fx-background-radius: 4; -fx-padding: 2 6; -fx-font-size: 9px;", catColor, catColor));

        VBox leftCol = new VBox(4, numLabel, catBadge);
        leftCol.setMinWidth(140);
        leftCol.setPrefWidth(140);

        String titleText = c.getCaseTitle() != null ? c.getCaseTitle() : "Untitled Case";
        if (titleText.length() > 45) {
            titleText = titleText.substring(0, 42) + "...";
        }
        Label titleLabel = new Label(titleText);
        titleLabel.setFont(Font.font("System", FontWeight.SEMI_BOLD, 12));
        titleLabel.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            return "-fx-text-fill: " + tm.sidebarText() + ";";
        }, tm.darkModeProperty()));

        StringBuilder details = new StringBuilder();
        if (c.getAccusedName() != null && !c.getAccusedName().isBlank()) {
            details.append("Accused: ").append(c.getAccusedName().trim());
        }
        if (c.getJudgeName() != null && !c.getJudgeName().isBlank()) {
            if (details.length() > 0) details.append("  •  ");
            details.append("Judge: ").append(c.getJudgeName().trim());
        }
        Label detailsLabel = new Label(details.toString());
        detailsLabel.setFont(Font.font("System", 10));
        detailsLabel.getStyleClass().add("text-muted");

        VBox centerCol = new VBox(4, titleLabel, detailsLabel);
        HBox.setHgrow(centerCol, Priority.ALWAYS);

        String dateText = c.getFilingDate() != null ? c.getFilingDate().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) : "No Date";
        Label dateLabel = new Label(dateText);
        dateLabel.setFont(Font.font("System", 10));
        dateLabel.getStyleClass().add("text-muted");

        String statusColor = statusColor(c.getCaseStatus());
        Label statusBadge = new Label(c.getCaseStatus() != null ? c.getCaseStatus() : "Registered");
        statusBadge.setFont(Font.font("System", FontWeight.BOLD, 9));
        statusBadge.setStyle(String.format("-fx-background-color: %s22; -fx-text-fill: %s; -fx-background-radius: 4; -fx-padding: 2 6; -fx-font-size: 9px;", statusColor, statusColor));

        VBox rightCol = new VBox(4, dateLabel, statusBadge);
        rightCol.setAlignment(Pos.TOP_RIGHT);
        rightCol.setMinWidth(90);

        HBox row = new HBox(12, leftCol, centerCol, rightCol);
        row.setPadding(new Insets(10, 14, 10, 14));
        row.setAlignment(Pos.CENTER_LEFT);
        row.setCursor(javafx.scene.Cursor.HAND);

        row.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            boolean dark = tm.isDark();
            String border = dark ? "#2e2e2e" : "#f0efe9";
            return String.format("-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0; -fx-background-color: transparent;", border);
        }, tm.darkModeProperty()));

        row.setOnMouseEntered(e -> {
            if (selectedSearchResultIndex != index) {
                highlightSearchResult(index, false);
            }
        });

        row.setOnMouseClicked(e -> {
            navigateToCase(c);
        });

        return row;
    }

    private String categoryColor(String cat) {
        if (cat == null) return "#888888";
        return switch (cat) {
            case "Criminal" -> tm.accentRed();
            case "Traffic" -> tm.accentOrange();
            case "Civil" -> tm.accentBlue();
            case "Succession" -> tm.accentPurple();
            case "Children" -> "#d55e8a";
            default -> "#888888";
        };
    }

    private String statusColor(String status) {
        if (status == null) return "#888888";
        return switch (status) {
            case "Registered" -> tm.accentGreen();
            case "Mention" -> tm.accentOrange();
            case "Hearing" -> "#c9a227";
            case "Ruling" -> tm.accentBlue();
            case "Appeal" -> tm.accentPurple();
            case "Closed" -> "#9a9a9a";
            default -> "#888888";
        };
    }

    private void navigateSearchResults(int direction) {
        if (currentSearchResults.isEmpty()) return;

        int newIndex = selectedSearchResultIndex + direction;
        if (newIndex < 0) {
            newIndex = currentSearchResults.size() - 1;
        } else if (newIndex >= currentSearchResults.size()) {
            newIndex = 0;
        }

        highlightSearchResult(newIndex, true);
    }

    private void highlightSearchResult(int index, boolean scroll) {
        if (selectedSearchResultIndex >= 0 && selectedSearchResultIndex < searchResultsList.getChildren().size()) {
            HBox prevRow = (HBox) searchResultsList.getChildren().get(selectedSearchResultIndex);
            prevRow.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
                boolean dark = tm.isDark();
                String border = dark ? "#2e2e2e" : "#f0efe9";
                return String.format("-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0; -fx-background-color: transparent;", border);
            }, tm.darkModeProperty()));
        }

        selectedSearchResultIndex = index;

        if (selectedSearchResultIndex >= 0 && selectedSearchResultIndex < searchResultsList.getChildren().size()) {
            HBox newRow = (HBox) searchResultsList.getChildren().get(selectedSearchResultIndex);

            newRow.styleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
                boolean dark = tm.isDark();
                String border = dark ? "#2e2e2e" : "#f0efe9";
                String bg = dark ? "#ffffff14" : "#0000000a";
                return String.format("-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0; -fx-background-color: %s;", border, bg);
            }, tm.darkModeProperty()));

            if (scroll) {
                double scrollHeight = searchResultsList.getBoundsInLocal().getHeight();
                double nodeY = newRow.getBoundsInParent().getMinY();
                double viewportHeight = resultsScrollPane.getViewportBounds().getHeight();

                if (scrollHeight > viewportHeight) {
                    double vValue = nodeY / (scrollHeight - viewportHeight);
                    resultsScrollPane.setVvalue(vValue);
                }
            }
        }
    }

    private void selectCurrentSearchHighlight() {
        if (selectedSearchResultIndex >= 0 && selectedSearchResultIndex < currentSearchResults.size()) {
            CourtCase c = currentSearchResults.get(selectedSearchResultIndex);
            navigateToCase(c);
        } else if (!currentSearchResults.isEmpty()) {
            navigateToCase(currentSearchResults.get(0));
        }
    }

    private void navigateToCase(CourtCase c) {
        hideSearchResults();
        globalSearchField.clear();
        root.requestFocus();
        showCaseDetail(c);
    }

    private void hideSearchResults() {
        if (searchResultsOverlay != null) {
            searchResultsOverlay.setVisible(false);
            searchResultsOverlay.setManaged(false);
        }
    }

    private void toggleNotificationCenter() {
        if (notificationCenter != null) {
            if (notificationCenter.isShowing()) {
                notificationCenter.hide();
            } else {
                hideSearchResults();
                notificationCenter.show();
            }
        }
    }

    private void updateNotificationBadge() {
        Platform.runLater(() -> {
            if (notificationBadge != null) {
                int count = com.recordsandtracking.util.NotificationService.getInstance().getUnreadCount();
                if (count > 0) {
                    notificationBadge.setText(String.valueOf(count));
                    notificationBadge.setVisible(true);
                    notificationBadge.setManaged(true);
                } else {
                    notificationBadge.setVisible(false);
                    notificationBadge.setManaged(false);
                }
            }
        });
    }

    private void showSearchResults() {
        if (searchResultsOverlay != null && !searchResultsList.getChildren().isEmpty()) {
            searchResultsOverlay.setVisible(true);
            searchResultsOverlay.setManaged(true);
            searchResultsOverlay.toFront();
        }
    }

    private void handleUpdateBarRemoval() {
        if (updateBar != null) {
            mainLayout.getChildren().remove(updateBar);
            updateBar = null;
        }
    }

    private VBox buildSidebar() {
        VBox sb = new VBox();
        double width = sidebarCollapsed ? COLLAPSED_WIDTH : EXPANDED_WIDTH;
        sb.setPrefWidth(width);
        sb.setMinWidth(width);
        sb.setMaxWidth(width);
        sb.setStyle(String.format("""
                    -fx-background-color: %s;
                    -fx-border-color: transparent %s transparent transparent;
                    -fx-border-width: 0 1 0 0;
                """, tm.sidebarBg(), tm.sidebarSep()));

        // --- Toggle button ---
        Button toggleBtn = new Button();
        FontIcon menuIcon = new FontIcon(sidebarCollapsed ? Feather.CHEVRONS_RIGHT : Feather.CHEVRONS_LEFT);
        menuIcon.setIconSize(16);
        menuIcon.setIconColor(Color.web(tm.sidebarMuted()));
        toggleBtn.setGraphic(menuIcon);
        toggleBtn.setStyle("""
                    -fx-background-color: transparent;
                    -fx-cursor: hand;
                    -fx-padding: 8;
                """);
        toggleBtn.setTooltip(new Tooltip(sidebarCollapsed ? "Expand sidebar" : "Collapse sidebar"));
        toggleBtn.setOnAction(e -> toggleSidebar());

        HBox toggleRow = new HBox(toggleBtn);
        toggleRow.setAlignment(sidebarCollapsed ? Pos.CENTER : Pos.CENTER_RIGHT);
        toggleRow.setPadding(new Insets(8, 8, 0, 8));

        // --- App header ---
        HBox logoRow = new HBox(10);
        logoRow.setAlignment(Pos.CENTER_LEFT);
        logoRow.setPadding(sidebarCollapsed ? new Insets(12, 0, 16, 0) : new Insets(12, 20, 16, 20));
        if (sidebarCollapsed) {
            logoRow.setAlignment(Pos.CENTER);
        }

        FontIcon logoIconFi = new FontIcon(Feather.SHIELD);
        logoIconFi.setIconSize(20);
        logoIconFi.setIconColor(Color.web(tm.sidebarText()));
        StackPane logoIcon = new StackPane(logoIconFi);
        logoIcon.setMinSize(36, 36);
        logoIcon.setMaxSize(36, 36);
        logoIcon.setStyle(String.format("""
                    -fx-background-color: %s;
                    -fx-background-radius: 8;
                """, tm.isDark() ? "#ffffff14" : "#00000012"));

        titleBox = new VBox(1);
        Label appTitle = new Label("Records & Tracking");
        appTitle.setFont(Font.font("Inter", FontWeight.BOLD, 14));
        appTitle.setTextFill(Color.web(tm.sidebarText()));
        Label appSubtitle = new Label("JUDICIARY PORTAL");
        appSubtitle.setFont(Font.font("Inter", 9));
        appSubtitle.setTextFill(Color.web(tm.sidebarMuted()));
        titleBox.getChildren().addAll(appTitle, appSubtitle);

        logoRow.getChildren().add(logoIcon);
        if (!sidebarCollapsed) {
            logoRow.getChildren().add(titleBox);
        }

        // --- Navigation ---
        VBox navSection = new VBox(2);
        navSection.setPadding(new Insets(8, 8, 8, 8));

        navButtons.clear();
        navLabels.clear();
        navSection.getChildren().addAll(
                createNavButton("Dashboard", "dashboard", Feather.HOME),
                createNavButton("Cases", "cases", Feather.FOLDER),
                createNavButton("Offenders", "offenders", Feather.USERS),
                createNavButton("Registry", "ecitizen_payments", Feather.CREDIT_CARD),
                createNavButton("Reports", "reports", Feather.BAR_CHART_2),
                createNavButton("Appeal Register", "appeal_register", Feather.BOOK_OPEN));

        // SYSTEM section label
        if (!sidebarCollapsed) {
            Label sysLabel = new Label("SYSTEM");
            sysLabel.setFont(Font.font("Inter", 9));
            sysLabel.setStyle("-fx-text-fill: " + tm.sidebarMuted() + "; -fx-opacity: 0.7;");
            sysLabel.setPadding(new Insets(12, 14, 4, 14));
            navSection.getChildren().add(sysLabel);
        } else {
            Region sysGap = new Region();
            sysGap.setPrefHeight(8);
            navSection.getChildren().add(sysGap);
        }

        navSection.getChildren().add(createNavButton("Bench Mode", "bench_mode", Feather.SHIELD));

        String currentUserRole = com.recordsandtracking.sync.CourtContext.getInstance().getUserRole();
        if ("ADMIN".equalsIgnoreCase(currentUserRole)) {
            navSection.getChildren().add(createNavButton("Users", "users", Feather.USER_CHECK));
        }

        // Settings as a full page
        Button settingsNavBtn = createNavButton("Settings", "settings", Feather.SETTINGS);
        navSection.getChildren().add(settingsNavBtn);

        // Wrap nav in a ScrollPane so bottom section stays visible even with many items
        ScrollPane navScroll = new ScrollPane(navSection);
        navScroll.setFitToWidth(true);
        navScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        navScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        navScroll.setStyle("-fx-background: transparent; -fx-background-color: transparent; -fx-border-color: transparent;");
        navScroll.getStyleClass().add("edge-to-edge");
        VBox.setVgrow(navScroll, Priority.ALWAYS);

        // --- Bottom section ---
        VBox bottomBox = new VBox(8);
        bottomBox.setPadding(new Insets(12, 8, 16, 8));

        // User card
        VBox userCard = new VBox(10);
        userCard.setPadding(new Insets(12));
        userCard.setStyle(String.format("""
                    -fx-background-color: %s;
                    -fx-background-radius: 8;
                """, tm.sidebarActive()));

        HBox userRow = new HBox(10);
        userRow.setAlignment(sidebarCollapsed ? Pos.CENTER : Pos.CENTER_LEFT);

        StackPane userAvatar = new StackPane();
        userAvatar.setMinSize(32, 32);
        userAvatar.setMaxSize(32, 32);
        userAvatar.setStyle(String.format("""
                    -fx-background-color: %s;
                    -fx-background-radius: 16;
                """, tm.accentPurple()));
        Label avatarInitials = new Label(username.substring(0, Math.min(2, username.length())).toUpperCase());
        avatarInitials.setFont(Font.font("System", FontWeight.BOLD, 12));
        avatarInitials.setTextFill(Color.WHITE);
        userAvatar.getChildren().add(avatarInitials);

        userInfo = new VBox(0);
        Label userName = new Label(username);
        userName.setFont(Font.font("System", FontWeight.MEDIUM, 13));
        userName.setTextFill(Color.web(tm.sidebarText()));
        Label userRole = new Label("Administrator");
        userRole.setFont(Font.font("System", 11));
        userRole.setTextFill(Color.web(tm.sidebarMuted()));
        userInfo.getChildren().addAll(userName, userRole);

        userRow.getChildren().add(userAvatar);
        if (!sidebarCollapsed) {
            userRow.getChildren().add(userInfo);
        }

        // Inline logout icon button
        FontIcon logoutFi = new FontIcon(Feather.LOG_OUT);
        logoutFi.setIconSize(14);
        logoutFi.setIconColor(Color.web(tm.sidebarMuted()));
        logoutBtn = new Button();
        logoutBtn.setGraphic(logoutFi);
        logoutBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4;");
        logoutBtn.setTooltip(new Tooltip("Sign Out"));
        logoutBtn.setOnAction(e -> {
            VersionPreferences.getInstance().clearSession();
            onLogout.run();
        });

        Region logoutSpacer = new Region();
        HBox.setHgrow(logoutSpacer, Priority.ALWAYS);

        if (!sidebarCollapsed) {
            userRow.getChildren().addAll(logoutSpacer, logoutBtn);
        }

        userCard.getChildren().add(userRow);

        if (sidebarCollapsed) {
            Tooltip.install(userAvatar, new Tooltip(username + "\nClick avatar to sign out"));
            userAvatar.setOnMouseClicked(e -> {
                VersionPreferences.getInstance().clearSession();
                onLogout.run();
            });
        }

        // Sync status indicator
        HBox syncRow = buildSyncIndicator();
        bottomBox.getChildren().addAll(syncRow, userCard);

        sb.getChildren().addAll(toggleRow, logoRow, navScroll, bottomBox);
        return sb;
    }

    private HBox buildSyncIndicator() {
        SyncStatus sync = SyncStatus.getInstance();

        FontIcon icon = new FontIcon(Feather.CLOUD_OFF);
        icon.setIconSize(16);

        Label label = new Label();
        label.setFont(Font.font("System", 12));

        // Manual sync button with spin animation
        FontIcon syncBtnIcon = new FontIcon(Feather.REFRESH_CW);
        syncBtnIcon.setIconSize(14);
        syncBtnIcon.setIconColor(Color.web(tm.sidebarMuted()));

        RotateTransition spin = new RotateTransition(Duration.millis(800), syncBtnIcon);
        spin.setByAngle(360);
        spin.setCycleCount(Animation.INDEFINITE);
        spin.setInterpolator(Interpolator.LINEAR);

        Button syncBtn = new Button();
        syncBtn.setGraphic(syncBtnIcon);
        syncBtn.setStyle("""
                    -fx-background-color: transparent;
                    -fx-cursor: hand;
                    -fx-padding: 4;
                    -fx-background-radius: 4;
                """);
        syncBtn.setTooltip(new Tooltip("Sync Now"));
        syncBtn.setOnAction(e -> {
            com.recordsandtracking.sync.SyncCoordinator.getInstance().syncAllAsync(true);
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox row = new HBox(8, icon);
        row.setAlignment(sidebarCollapsed ? Pos.CENTER : Pos.CENTER_LEFT);
        row.setPadding(new Insets(8, 14, 8, 14));
        row.setStyle(String.format("-fx-background-color: %s; -fx-background-radius: 6;", tm.sidebarActive()));
        if (!sidebarCollapsed) {
            row.getChildren().addAll(label, spacer, syncBtn);
        }

        Runnable updateIndicator = () -> {
            SyncStatus.State state = sync.getState();
            syncBtn.setDisable(state == SyncStatus.State.SYNCING);
            if (state == SyncStatus.State.SYNCING) {
                spin.play();
                syncBtnIcon.setIconColor(Color.web(tm.accentBlue()));
            } else {
                spin.stop();
                syncBtnIcon.setRotate(0);
                syncBtnIcon.setIconColor(Color.web(tm.sidebarMuted()));
            }
            switch (state) {
                case SYNCED -> {
                    icon.setIconCode(Feather.CLOUD);
                    icon.setIconColor(Color.web(tm.accentGreen()));
                    label.setText(sync.messageProperty().get());
                    label.setTextFill(Color.web(tm.accentGreen()));
                }
                case SYNCING -> {
                    icon.setIconCode(Feather.REFRESH_CW);
                    icon.setIconColor(Color.web(tm.accentBlue()));
                    label.setText(sync.messageProperty().get());
                    label.setTextFill(Color.web(tm.accentBlue()));
                }
                case ERROR -> {
                    icon.setIconCode(Feather.CLOUD_OFF);
                    icon.setIconColor(Color.web(tm.accentRed()));
                    label.setText(sync.messageProperty().get());
                    label.setTextFill(Color.web(tm.accentRed()));
                }
                case OFFLINE -> {
                    icon.setIconCode(Feather.CLOUD_OFF);
                    icon.setIconColor(Color.web(tm.sidebarMuted()));
                    label.setText("Offline");
                    label.setTextFill(Color.web(tm.sidebarMuted()));
                }
            }
        };

        // Initial state
        updateIndicator.run();

        // Listen for changes
        sync.stateProperty().addListener((obs, oldVal, newVal) -> updateIndicator.run());
        sync.messageProperty().addListener((obs, oldVal, newVal) -> updateIndicator.run());

        Tooltip tip = new Tooltip();
        tip.textProperty().bind(sync.messageProperty());
        Tooltip.install(row, tip);

        return row;
    }

    private void toggleSidebar() {
        sidebarCollapsed = !sidebarCollapsed;
        rebuildSidebar();
    }

    private void rebuildSidebar() {
        sidebar = buildSidebar();
        root.setLeft(sidebar);
        // Restore active button state
        int idx = switch (currentPage) {
            case "dashboard" -> 0;
            case "cases" -> 1;
            case "offenders" -> 2;
            case "ecitizen_payments" -> 3;
            case "reports" -> 4;
            case "appeal_register" -> 5;
            case "bench_mode" -> 6;
            case "users" -> 7;
            default -> 0;
        };
        if (idx < navButtons.size()) {
            activeButton = navButtons.get(idx);
            activeButton.setStyle(navActiveStyle());
        }
    }

    private ScrollPane buildSettingsPage() {
        String bg       = tm.isDark() ? "#161616" : "#f4f4f4";
        String cardBg   = tm.isDark() ? "#1e1e1e" : "#ffffff";
        String cardBdr  = tm.isDark() ? "#383838" : "#dedede";
        String mutedClr = tm.isDark() ? "#8a8a8a" : "#5a5a5a";

        // ---- helper: section card ----
        // builds a titled card with minimalist styling
        java.util.function.BiFunction<String, Feather, VBox[]> makeCard = (title, icon) -> {
            VBox card = new VBox(0);
            card.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s;" +
                    "-fx-border-width:1; -fx-border-radius:8; -fx-background-radius:8;", cardBg, cardBdr));

            FontIcon fi = new FontIcon(icon); fi.setIconSize(14);
            fi.setIconColor(Color.web(tm.isDark() ? "#ffffffaa" : "#37352f"));
            Label lbl = new Label(title);
            lbl.setFont(Font.font("System", FontWeight.SEMI_BOLD, 13));
            lbl.setTextFill(Color.web(tm.isDark() ? "#ffffffd0" : "#2f3537"));

            HBox header = new HBox(8, fi, lbl);
            header.setAlignment(Pos.CENTER_LEFT);
            header.setPadding(new Insets(11, 14, 9, 12));
            header.setStyle(String.format("-fx-border-color: transparent transparent %s transparent;" +
                    "-fx-border-width:0 0 1 0; -fx-background-radius:8 8 0 0;", cardBdr));

            VBox body = new VBox(0);
            body.setPadding(new Insets(14, 18, 16, 18));
            card.getChildren().addAll(header, body);
            return new VBox[]{card, body};
        };

        // ---- helper: setting row ----
        java.util.function.Function<String[], HBox> makeRow = parts -> {
            Label name = new Label(parts[0]);
            name.setFont(Font.font("System", FontWeight.SEMI_BOLD, 12));
            Label desc = new Label(parts[1]);
            desc.setFont(Font.font("System", 11));
            desc.setStyle("-fx-text-fill: " + mutedClr + ";");
            VBox text = new VBox(2, name, desc);
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(12, text);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(6, 0, 6, 0));
            return row;
        };

        // ================================================================
        // Section 1: Appearance
        // ================================================================
        VBox[] appearanceCard = makeCard.apply("Appearance", Feather.MONITOR);
        VBox appearanceBody = appearanceCard[1];

        // Theme row
        HBox themeRow = makeRow.apply(new String[]{
                "Theme",
                tm.isDark() ? "Dark mode is active" : "Light mode is active"
        });
        FontIcon themeIcon = new FontIcon(tm.isDark() ? Feather.SUN : Feather.MOON);
        themeIcon.setIconSize(15); themeIcon.setIconColor(Color.web(tm.accentOrange()));
        Button themeBtn = new Button(tm.isDark() ? "Switch to Light" : "Switch to Dark");
        themeBtn.getStyleClass().add("accent");
        themeBtn.setOnAction(e -> { tm.toggle(); applyTheme(); invalidateCachedViews(); navigateTo(settingsReturnPage); });
        themeRow.getChildren().add(0, themeIcon);
        themeRow.getChildren().add(themeBtn);

        // Sidebar row
        HBox sidebarRow = makeRow.apply(new String[]{
                "Sidebar",
                sidebarCollapsed ? "Currently collapsed" : "Currently expanded"
        });
        FontIcon sbIcon = new FontIcon(Feather.SIDEBAR);
        sbIcon.setIconSize(15); sbIcon.setIconColor(Color.web(tm.accentGreen()));
        Button sidebarBtn = new Button(sidebarCollapsed ? "Expand" : "Collapse");
        sidebarBtn.setOnAction(e -> { toggleSidebar(); });
        sidebarRow.getChildren().add(0, sbIcon);
        sidebarRow.getChildren().add(sidebarBtn);

        // ── Monochrome / Color scheme toggle ────────────────────────
        com.recordsandtracking.util.AppearancePreferences ap = com.recordsandtracking.util.AppearancePreferences.getInstance();

        HBox monoRow = makeRow.apply(new String[]{
                "Color Scheme",
                ap.isMonochrome() ? "Monochrome — all accents are greyscale" : "Colorful — badge and accent colors are active"
        });
        FontIcon paletteIcon = new FontIcon(Feather.SLIDERS);
        paletteIcon.setIconSize(15);
        paletteIcon.setIconColor(Color.web(mutedClr));
        Button monoBtn = new Button(ap.isMonochrome() ? "Switch to Colorful" : "Switch to Monochrome");
        monoBtn.setOnAction(e -> {
            ap.setMonochrome(!ap.isMonochrome());
            tm.loadAppearance();
            invalidateCachedViews();
            navigateTo(settingsReturnPage);
        });
        monoRow.getChildren().add(0, paletteIcon);
        monoRow.getChildren().add(monoBtn);

        // ── Per-accent color pickers (hidden in monochrome mode) ─────
        VBox colorPickersBox = new VBox(6);
        colorPickersBox.setVisible(!ap.isMonochrome());
        colorPickersBox.setManaged(!ap.isMonochrome());

        String[][] accentDefs = {
            {"Blue (primary)",  ap.getAccentBlue()},
            {"Green (success)", ap.getAccentGreen()},
            {"Orange (warning)",ap.getAccentOrange()},
            {"Red (danger)",    ap.getAccentRed()},
            {"Purple (special)",ap.getAccentPurple()},
        };
        java.util.function.Consumer<Void>[] accentSavers = new java.util.function.Consumer[5];

        Label pickerHeader = new Label("Accent Colors");
        pickerHeader.setFont(Font.font("Inter", 11));
        pickerHeader.setStyle("-fx-opacity: 0.55;");
        pickerHeader.setPadding(new Insets(8, 0, 2, 0));
        colorPickersBox.getChildren().add(pickerHeader);

        String[] accentKeys = {"blue", "green", "orange", "red", "purple"};
        for (int i = 0; i < accentDefs.length; i++) {
            Label accentLbl = new Label(accentDefs[i][0]);
            accentLbl.setFont(Font.font("Inter", 13));
            accentLbl.setMinWidth(140);
            HBox.setHgrow(accentLbl, Priority.NEVER);

            javafx.scene.control.ColorPicker picker = new javafx.scene.control.ColorPicker(
                    javafx.scene.paint.Color.web(accentDefs[i][1]));
            picker.setPrefWidth(100);
            picker.setStyle("-fx-font-size: 12px;");

            final int idx = i;
            picker.setOnAction(ev -> {
                javafx.scene.paint.Color c = picker.getValue();
                String hex = String.format("#%02x%02x%02x",
                        (int)(c.getRed()*255), (int)(c.getGreen()*255), (int)(c.getBlue()*255));
                switch (idx) {
                    case 0 -> { ap.setAccentBlue(hex);   }
                    case 1 -> { ap.setAccentGreen(hex);  }
                    case 2 -> { ap.setAccentOrange(hex); }
                    case 3 -> { ap.setAccentRed(hex);    }
                    case 4 -> { ap.setAccentPurple(hex); }
                }
                tm.loadAppearance();
                invalidateCachedViews();
            });

            HBox pickerRow = new HBox(12, accentLbl, picker);
            pickerRow.setAlignment(Pos.CENTER_LEFT);
            pickerRow.setPadding(new Insets(3, 0, 3, 0));
            colorPickersBox.getChildren().add(pickerRow);
        }

        appearanceBody.getChildren().addAll(themeRow, new Separator(), sidebarRow, new Separator(), monoRow, colorPickersBox);

        // ================================================================
        // Section 2: Session / Court
        // ================================================================
        VBox[] sessionCard = makeCard.apply("Session", Feather.USER);
        VBox sessionBody = sessionCard[1];

        com.recordsandtracking.sync.CourtContext ctx = com.recordsandtracking.sync.CourtContext.getInstance();
        sessionBody.getChildren().addAll(
                infoRow("Logged in as", username, mutedClr),
                infoRow("Email", ctx.isBound() ? ctx.getUserEmail() : "—", mutedClr),
                infoRow("Role", ctx.isBound() ? ctx.getUserRole() : "—", mutedClr),
                new Separator(),
                infoRow("Court", ctx.isBound() ? ctx.getCourtName() : "Not bound", mutedClr),
                infoRow("Court ID", ctx.isBound() ? ctx.getCourtId() : "—", mutedClr)
        );

        // ================================================================
        // Section 3: Sync
        // ================================================================
        VBox[] syncCard = makeCard.apply("Sync", Feather.REFRESH_CW);
        VBox syncBody = syncCard[1];

        SyncStatus syncStatus = SyncStatus.getInstance();

        // Status badge
        String stateText = switch (syncStatus.getState()) {
            case SYNCED  -> "Up to date";
            case SYNCING -> "Syncing…";
            case ERROR   -> "Sync error";
            case OFFLINE -> "Offline";
        };
        String stateDot = switch (syncStatus.getState()) {
            case SYNCED  -> tm.accentGreen();
            case SYNCING -> tm.accentBlue();
            case ERROR   -> tm.accentRed();
            case OFFLINE -> mutedClr;
        };

        Region dot = new Region();
        dot.setPrefSize(8, 8); dot.setMinSize(8, 8);
        dot.setStyle("-fx-background-color: " + stateDot + "; -fx-background-radius: 4;");
        Label stateLabel = new Label(stateText);
        stateLabel.setFont(Font.font("System", 12));
        Label msgLabel = new Label(syncStatus.messageProperty().get());
        msgLabel.setFont(Font.font("System", 11));
        msgLabel.setStyle("-fx-text-fill: " + mutedClr + ";");
        msgLabel.setWrapText(true);
        HBox.setHgrow(msgLabel, Priority.ALWAYS);

        // Force sync button
        FontIcon syncIcon = new FontIcon(Feather.UPLOAD_CLOUD);
        syncIcon.setIconSize(13); syncIcon.setIconColor(Color.web(tm.accentBlue()));
        Button syncNowBtn = new Button("Sync Now");
        syncNowBtn.setGraphic(syncIcon);
        syncNowBtn.setDisable(syncStatus.getState() == SyncStatus.State.SYNCING);
        syncNowBtn.setOnAction(e -> {
            syncNowBtn.setDisable(true);
            syncNowBtn.setText("Syncing…");
            com.recordsandtracking.sync.SyncCoordinator.getInstance().syncAllAsync(true);
        });

        HBox statusRow = new HBox(8, dot, stateLabel);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        statusRow.setPadding(new Insets(4, 0, 2, 0));

        HBox syncMsgRow = new HBox(12, msgLabel);
        HBox.setHgrow(syncMsgRow, Priority.ALWAYS);
        syncMsgRow.setAlignment(Pos.CENTER_LEFT);
        syncMsgRow.setPadding(new Insets(0, 0, 8, 0));

        HBox syncBtnRow = new HBox(syncNowBtn);
        syncBtnRow.setAlignment(Pos.CENTER_LEFT);
        syncBtnRow.setPadding(new Insets(4, 0, 4, 0));

        syncBody.getChildren().addAll(statusRow, syncMsgRow, syncBtnRow);

        // ================================================================
        // Section 4: About & Updates
        // ================================================================
        VBox[] aboutCard = makeCard.apply("About", Feather.INFO);
        VBox aboutBody = aboutCard[1];

        String version = com.recordsandtracking.util.AppVersion.getVersion();
        aboutBody.getChildren().addAll(
                infoRow("Application", "Records & Tracking", mutedClr),
                infoRow("Version", "v" + version, mutedClr),
                infoRow("Platform", System.getProperty("os.name"), mutedClr)
        );

        FontIcon updateIcon = new FontIcon(Feather.DOWNLOAD_CLOUD);
        updateIcon.setIconSize(13); updateIcon.setIconColor(Color.web(tm.accentBlue()));
        Button checkUpdateBtn = new Button("Check for Updates");
        checkUpdateBtn.setGraphic(updateIcon);
        checkUpdateBtn.setOnAction(e -> {
            checkUpdateBtn.setDisable(true);
            checkUpdateBtn.setText("Checking…");
            new Thread(() -> {
                com.recordsandtracking.update.UpdateChecker checker = new com.recordsandtracking.update.UpdateChecker();
                java.util.Optional<com.recordsandtracking.update.UpdateInfo> info = checker.checkForUpdate();
                javafx.application.Platform.runLater(() -> {
                    if (info.isPresent()) {
                        showUpdateNotification(info.get());
                    } else {
                        checkUpdateBtn.setDisable(false);
                        checkUpdateBtn.setText("Up to date");
                    }
                });
            }).start();
        });

        HBox updateRow = new HBox(checkUpdateBtn);
        updateRow.setAlignment(Pos.CENTER_LEFT);
        updateRow.setPadding(new Insets(10, 0, 4, 0));
        aboutBody.getChildren().add(updateRow);

        // ================================================================
        // Section 5: Keyboard Shortcuts
        // ================================================================
        VBox[] kbCard = makeCard.apply("Keyboard Shortcuts", Feather.COMMAND);
        VBox kbBody = kbCard[1];

        GridPane shortcutsGrid = new GridPane();
        shortcutsGrid.setHgap(20); shortcutsGrid.setVgap(8);
        ColumnConstraints kc1 = new ColumnConstraints(); kc1.setMinWidth(160);
        ColumnConstraints kc2 = new ColumnConstraints(); kc2.setHgrow(Priority.ALWAYS);
        shortcutsGrid.getColumnConstraints().addAll(kc1, kc2);
        addShortcutRow(shortcutsGrid, 0, "Ctrl + N",         "New Case");
        addShortcutRow(shortcutsGrid, 1, "Ctrl + Shift + N", "New Person");
        addShortcutRow(shortcutsGrid, 2, "Ctrl + Enter",     "Save form (in dialogs)");
        addShortcutRow(shortcutsGrid, 3, "Ctrl + 1",         "Go to Dashboard");
        addShortcutRow(shortcutsGrid, 4, "Ctrl + 2",         "Go to Cases");
        addShortcutRow(shortcutsGrid, 5, "Ctrl + 3",         "Go to Persons");
        addShortcutRow(shortcutsGrid, 6, "Ctrl + 4",         "Go to Reports");
        addShortcutRow(shortcutsGrid, 7, "Ctrl + 5",         "Go to Bench Mode");
        addShortcutRow(shortcutsGrid, 8, "Escape",           "Back / Close detail");
        kbBody.getChildren().add(shortcutsGrid);

        // ================================================================
        // Section 4.5: Maintenance
        // ================================================================
        VBox[] maintCard = makeCard.apply("Maintenance", Feather.SHIELD);
        VBox maintBody = maintCard[1];

        HBox backupRow = makeRow.apply(new String[]{
                "Database Backup",
                "Create a locked, transactionally consistent ZIP backup of the local database."
        });
        FontIcon backupIcon = new FontIcon(Feather.ARCHIVE);
        backupIcon.setIconSize(15); backupIcon.setIconColor(Color.web(tm.accentBlue()));
        Button backupBtn = new Button("Backup DB");
        backupBtn.setOnAction(e -> {
            triggerDatabaseBackup();
        });
        backupRow.getChildren().add(0, backupIcon);
        backupRow.getChildren().add(backupBtn);

        maintBody.getChildren().add(backupRow);

        // ================================================================
        // Assemble page content
        // ================================================================
        Label pageTitle = new Label("Settings");
        pageTitle.setFont(Font.font("System", FontWeight.BOLD, 22));
        pageTitle.setStyle("-fx-text-fill: " + (tm.isDark() ? "#ffffff" : "#1a1a1a") + ";");
        pageTitle.setPadding(new Insets(0, 0, 4, 0));

        VBox pageHeader = new VBox(pageTitle);
        pageHeader.setPadding(new Insets(20, 16, 8, 16));

        VBox cards = new VBox(10,
                appearanceCard[0], sessionCard[0], syncCard[0], aboutCard[0], maintCard[0], kbCard[0]);
        cards.setPadding(new Insets(0, 16, 24, 16));
        cards.setStyle("-fx-background-color: " + bg + ";");

        VBox scrollContent = new VBox(0, pageHeader, cards);
        scrollContent.setStyle("-fx-background-color: " + bg + ";");
        scrollContent.setMaxWidth(660);

        VBox centeredWrapper = new VBox(scrollContent);
        centeredWrapper.setAlignment(Pos.TOP_CENTER);
        centeredWrapper.setFillWidth(false);
        centeredWrapper.setStyle("-fx-background-color: " + bg + ";");

        ScrollPane scroll = new ScrollPane(centeredWrapper);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: " + bg + "; -fx-background: " + bg + ";");
        return scroll;
    }

    private void triggerDatabaseBackup() {
        javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
        fileChooser.setTitle("Save Database Backup");
        fileChooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("ZIP Archives", "*.zip"));
        
        String timestamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        fileChooser.setInitialFileName("court_records_backup_" + timestamp + ".zip");
        
        File selectedFile = fileChooser.showSaveDialog(root.getScene().getWindow());
        if (selectedFile != null) {
            new Thread(() -> {
                try {
                    com.recordsandtracking.db.DatabaseManager.getInstance().backupDatabase(selectedFile);
                    javafx.application.Platform.runLater(() -> {
                        Toast.showSuccess("Database backup completed successfully.");
                    });
                } catch (Exception ex) {
                    LOGGER.log(Level.SEVERE, "Database backup failed", ex);
                    javafx.application.Platform.runLater(() -> {
                        Toast.showError("Backup failed: " + ex.getMessage());
                    });
                }
            }).start();
        }
    }

    /** Compact key–value display row used in settings cards. */
    private HBox infoRow(String key, String value, String mutedClr) {
        Label keyLbl = new Label(key);
        keyLbl.setFont(Font.font("System", 12));
        keyLbl.setStyle("-fx-text-fill: " + mutedClr + ";");
        keyLbl.setMinWidth(110);

        Label valLbl = new Label(value != null ? value : "—");
        valLbl.setFont(Font.font("System", FontWeight.SEMI_BOLD, 12));
        HBox.setHgrow(valLbl, Priority.ALWAYS);

        HBox row = new HBox(12, keyLbl, valLbl);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(5, 0, 5, 0));
        return row;
    }

    private void addShortcutRow(GridPane grid, int row, String keys, String action) {
        String keyBg = tm.isDark() ? "#2a2a2a" : "#f0f0f0";
        String keyBorder = tm.isDark() ? "#484848" : "#c8c8c8";
        Label keyLabel = new Label(keys);
        keyLabel.setFont(Font.font("System Mono", FontWeight.NORMAL, 11));
        keyLabel.setStyle(String.format(
                "-fx-background-color: %s; -fx-border-color: %s; " +
                        "-fx-border-radius: 4; -fx-background-radius: 4; -fx-padding: 2 8 2 8;",
                keyBg, keyBorder));

        Label actionLabel = new Label(action);
        actionLabel.setFont(Font.font("System", 12));
        actionLabel.getStyleClass().add("text-muted");

        grid.add(keyLabel, 0, row);
        grid.add(actionLabel, 1, row);
    }

    private void applyTheme() {
        javafx.scene.Scene scene = root.getScene();
        if (scene != null) {
            com.recordsandtracking.App.swapColorCss(scene);
        }
        rebuildSidebar();
        navigateTo(currentPage);
    }

    /** Clears all cached views so they rebuild with updated colors on next navigation. */
    private void invalidateCachedViews() {
        contentArea.getChildren().clear();
        cachedDashboard = null;
        cachedCases = null;
        cachedOffenders = null;
        cachedRegistryPortal = null;
        cachedReports = null;
        cachedBenchMode = null;
        cachedUserMgmt = null;
        cachedSettings = null;
        navigateTo(currentPage);
    }

    private Button createNavButton(String text, String page, Feather icon) {
        Button btn = new Button();
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setAlignment(sidebarCollapsed ? Pos.CENTER : Pos.CENTER_LEFT);
        btn.setPadding(new Insets(10, 14, 10, 14));

        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(16);
        fi.setIconColor(Color.web(tm.sidebarMuted()));

        Label label = new Label(text);
        label.setFont(Font.font("System", 13));
        label.setTextFill(Color.web(tm.sidebarMuted()));
        navLabels.add(label);

        HBox content = new HBox(10, fi);
        content.setAlignment(sidebarCollapsed ? Pos.CENTER : Pos.CENTER_LEFT);
        if (!sidebarCollapsed) {
            content.getChildren().add(label);
        }

        btn.setGraphic(content);
        btn.setText(null);
        btn.setStyle(navInactiveStyle());
        btn.setTooltip(new Tooltip(text));

        btn.setOnMouseEntered(e -> {
            if (btn != activeButton) {
                btn.setStyle(navHoverStyle());
                HBox contentBox = (HBox) btn.getGraphic();
                FontIcon iconGraphic = (FontIcon) contentBox.getChildren().get(0);
                iconGraphic.setIconColor(Color.web(tm.sidebarText()));
                if (contentBox.getChildren().size() > 1) {
                    Label lbl = (Label) contentBox.getChildren().get(1);
                    lbl.setTextFill(Color.web(tm.sidebarText()));
                }
            }
        });
        btn.setOnMouseExited(e -> {
            if (btn != activeButton) {
                btn.setStyle(navInactiveStyle());
                HBox contentBox = (HBox) btn.getGraphic();
                FontIcon iconGraphic = (FontIcon) contentBox.getChildren().get(0);
                iconGraphic.setIconColor(Color.web(tm.sidebarMuted()));
                if (contentBox.getChildren().size() > 1) {
                    Label lbl = (Label) contentBox.getChildren().get(1);
                    lbl.setTextFill(Color.web(tm.sidebarMuted()));
                }
            }
        });
        if (page != null) {
            btn.setOnAction(e -> navigateTo(page));
            navButtons.add(btn);
        }
        return btn;
    }

    private String navActiveStyle() {
        return String.format("""
                    -fx-background-color: %s;
                    -fx-text-fill: %s;
                    -fx-font-size: 14px;
                    -fx-font-weight: bold;
                    -fx-cursor: hand;
                    -fx-background-radius: 0 6 6 0;
                    -fx-border-color: transparent transparent transparent #2eaadc;
                    -fx-border-width: 0 0 0 2;
                """, tm.sidebarActive(), tm.sidebarText());
    }

    private String navHoverStyle() {
        return String.format("""
                    -fx-background-color: %s;
                    -fx-text-fill: %s;
                    -fx-font-size: 14px;
                    -fx-cursor: hand;
                    -fx-background-radius: 6;
                """, tm.sidebarHover(), tm.sidebarText());
    }

    private String navInactiveStyle() {
        return String.format("""
                    -fx-background-color: transparent;
                    -fx-text-fill: %s;
                    -fx-font-size: 14px;
                    -fx-cursor: hand;
                    -fx-background-radius: 6;
                """, tm.sidebarText());
    }

    private void navigateTo(String page) {
        if (showingDetail) {
            exitDetailAndNavigate(page);
            return;
        }

        if (cachedDashboard == null) {
            cachedDashboard = new DashboardView(
                    () -> navigateTo("cases"),
                    () -> navigateTo("offenders"),
                    () -> {
                        navigateTo("reports");
                        if (cachedReports != null) {
                            cachedReports.selectCauseListTab();
                        }
                    },
                    this::showCaseDetail,
                    this::showCaseForm);
            cachedCases = new CaseListView(this::showCaseDetail, this::showCaseForm);
            cachedOffenders = new OffenderListView(this::showPersonDetail);
            cachedRegistryPortal = new RegistryPortalView(this::showCaseDetail);
            cachedReports = new ReportsView(this::showCaseDetail);
            cachedAppealRegister = new AppealRegisterView(this::showCaseDetail);
            cachedBenchMode = new BenchModeView(this::showCaseDetail, () -> {
                navigateTo(previousPage != null && !previousPage.equals("bench_mode") ? previousPage : "dashboard");
            });

            cachedDashboard.getRoot().setVisible(false);
            cachedDashboard.getRoot().setManaged(false);
            cachedCases.getRoot().setVisible(false);
            cachedCases.getRoot().setManaged(false);
            cachedOffenders.getRoot().setVisible(false);
            cachedOffenders.getRoot().setManaged(false);
            cachedRegistryPortal.getRoot().setVisible(false);
            cachedRegistryPortal.getRoot().setManaged(false);
            cachedReports.getRoot().setVisible(false);
            cachedReports.getRoot().setManaged(false);
            cachedAppealRegister.getRoot().setVisible(false);
            cachedAppealRegister.getRoot().setManaged(false);
            cachedBenchMode.getRoot().setVisible(false);
            cachedBenchMode.getRoot().setManaged(false);

            cachedUserMgmt = new UserManagementView();
            cachedUserMgmt.getRoot().setVisible(false);
            cachedUserMgmt.getRoot().setManaged(false);

            cachedSettings = buildSettingsPage();
            cachedSettings.setVisible(false);
            cachedSettings.setManaged(false);

            contentArea.getChildren().addAll(
                    cachedDashboard.getRoot(),
                    cachedCases.getRoot(),
                    cachedOffenders.getRoot(),
                    cachedRegistryPortal.getRoot(),
                    cachedReports.getRoot(),
                    cachedAppealRegister.getRoot(),
                    cachedBenchMode.getRoot(),
                    cachedUserMgmt.getRoot(),
                    cachedSettings);
        }

        cachedDashboard.getRoot().setVisible(false);
        cachedDashboard.getRoot().setManaged(false);
        cachedCases.getRoot().setVisible(false);
        cachedCases.getRoot().setManaged(false);
        cachedOffenders.getRoot().setVisible(false);
        cachedOffenders.getRoot().setManaged(false);
        if (cachedRegistryPortal != null) {
            cachedRegistryPortal.getRoot().setVisible(false);
            cachedRegistryPortal.getRoot().setManaged(false);
        }
        if (cachedReports != null) {
            cachedReports.getRoot().setVisible(false);
            cachedReports.getRoot().setManaged(false);
        }
        if (cachedAppealRegister != null) {
            cachedAppealRegister.getRoot().setVisible(false);
            cachedAppealRegister.getRoot().setManaged(false);
        }
        if (cachedBenchMode != null) {
            cachedBenchMode.getRoot().setVisible(false);
            cachedBenchMode.getRoot().setManaged(false);
        }
        if (cachedUserMgmt != null) {
            cachedUserMgmt.getRoot().setVisible(false);
            cachedUserMgmt.getRoot().setManaged(false);
        }
        if (cachedSettings != null) {
            cachedSettings.setVisible(false);
            cachedSettings.setManaged(false);
        }

        if ("bench_mode".equals(page)) {
            root.setLeft(null);
        } else {
            root.setLeft(sidebar);
        }

        searchFieldContainer.setVisible(true);
        searchFieldContainer.setManaged(true);

        switch (page) {
            case "dashboard" -> {
                cachedDashboard.getRoot().setVisible(true);
                cachedDashboard.getRoot().setManaged(true);
                cachedDashboard.refresh();
            }
            case "cases" -> {
                cachedCases.getRoot().setVisible(true);
                cachedCases.getRoot().setManaged(true);
                cachedCases.refresh();
                searchFieldContainer.setVisible(false);
                searchFieldContainer.setManaged(false);
            }
            case "offenders" -> {
                cachedOffenders.getRoot().setVisible(true);
                cachedOffenders.getRoot().setManaged(true);
                cachedOffenders.refresh();
            }
            case "ecitizen_payments" -> {
                cachedRegistryPortal.getRoot().setVisible(true);
                cachedRegistryPortal.getRoot().setManaged(true);
                cachedRegistryPortal.refresh();
            }
            case "reports" -> {
                cachedReports.getRoot().setVisible(true);
                cachedReports.getRoot().setManaged(true);
                cachedReports.refresh();
            }
            case "appeal_register" -> {
                cachedAppealRegister.getRoot().setVisible(true);
                cachedAppealRegister.getRoot().setManaged(true);
                cachedAppealRegister.refresh();
            }
            case "bench_mode" -> {
                cachedBenchMode.getRoot().setVisible(true);
                cachedBenchMode.getRoot().setManaged(true);
                cachedBenchMode.refresh();
            }
            case "users" -> {
                if (cachedUserMgmt != null) {
                    cachedUserMgmt.getRoot().setVisible(true);
                    cachedUserMgmt.getRoot().setManaged(true);
                    cachedUserMgmt.refresh();
                }
            }
            case "settings" -> {
                settingsReturnPage = currentPage.equals("settings") ? settingsReturnPage : currentPage;
                if (cachedSettings == null) {
                    cachedSettings = buildSettingsPage();
                    contentArea.getChildren().add(cachedSettings);
                }
                cachedSettings.setVisible(true);
                cachedSettings.setManaged(true);
                cachedSettings.setVvalue(0);
            }
        }

        if (notificationCenter != null) {
            notificationCenter.hide();
        }

        currentPage = page;
        previousPage = page;
        updateNavHighlight(page);
    }

    private void exitDetailAndNavigate(String targetPage) {
        if (!contentArea.getChildren().isEmpty()) {
            contentArea.getChildren().remove(contentArea.getChildren().size() - 1);
        }
        showingDetail = false;
        previousPage = targetPage;
        navigateTo(targetPage);
    }

    private void hideCurrentCachedView() {
        if (cachedDashboard != null) {
            cachedDashboard.getRoot().setVisible(false);
            cachedDashboard.getRoot().setManaged(false);
        }
        if (cachedCases != null) {
            cachedCases.getRoot().setVisible(false);
            cachedCases.getRoot().setManaged(false);
        }
        if (cachedOffenders != null) {
            cachedOffenders.getRoot().setVisible(false);
            cachedOffenders.getRoot().setManaged(false);
        }
        if (cachedRegistryPortal != null) {
            cachedRegistryPortal.getRoot().setVisible(false);
            cachedRegistryPortal.getRoot().setManaged(false);
        }
        if (cachedReports != null) {
            cachedReports.getRoot().setVisible(false);
            cachedReports.getRoot().setManaged(false);
        }
        if (cachedAppealRegister != null) {
            cachedAppealRegister.getRoot().setVisible(false);
            cachedAppealRegister.getRoot().setManaged(false);
        }
        if (cachedBenchMode != null) {
            cachedBenchMode.getRoot().setVisible(false);
            cachedBenchMode.getRoot().setManaged(false);
        }
    }

    private void updateNavHighlight(String page) {
        for (Button btn : navButtons) {
            btn.setStyle(navInactiveStyle());
            HBox contentBox = (HBox) btn.getGraphic();
            FontIcon iconGraphic = (FontIcon) contentBox.getChildren().get(0);
            iconGraphic.setIconColor(Color.web(tm.sidebarMuted()));
            if (contentBox.getChildren().size() > 1) {
                Label lbl = (Label) contentBox.getChildren().get(1);
                lbl.setTextFill(Color.web(tm.sidebarMuted()));
            }
        }
        int idx = switch (page) {
            case "dashboard" -> 0;
            case "cases" -> 1;
            case "offenders" -> 2;
            case "ecitizen_payments" -> 3;
            case "reports" -> 4;
            case "appeal_register" -> 5;
            case "bench_mode" -> 6;
            case "users" -> 7;
            default -> 0;
        };
        if (idx < navButtons.size()) {
            activeButton = navButtons.get(idx);
            activeButton.setStyle(navActiveStyle());
            HBox contentBox = (HBox) activeButton.getGraphic();
            FontIcon iconGraphic = (FontIcon) contentBox.getChildren().get(0);
            iconGraphic.setIconColor(Color.web(tm.accentBlue())); // Highlight active icon in blue
            if (contentBox.getChildren().size() > 1) {
                Label lbl = (Label) contentBox.getChildren().get(1);
                lbl.setTextFill(Color.web(tm.sidebarText()));
            }
        }
    }

    public void showCaseDetail(CourtCase courtCase) {
        if (showingDetail) {
            if (!contentArea.getChildren().isEmpty()) {
                contentArea.getChildren().remove(contentArea.getChildren().size() - 1);
            }
        }
        hideCurrentCachedView();
        showingDetail = true;
        CaseDetailView detailView = new CaseDetailView(courtCase, this::onBack, this::showPersonDetail, this::enterBenchMode, this::showCaseForm);
        contentArea.getChildren().add(detailView.getRoot());
    }

    public void showCaseForm(CourtCase courtCase) {
        if (showingDetail) {
            if (!contentArea.getChildren().isEmpty()) {
                contentArea.getChildren().remove(contentArea.getChildren().size() - 1);
            }
        }
        hideCurrentCachedView();
        showingDetail = true;

        final RapidCaseEntryView[] entryViewHolder = new RapidCaseEntryView[1];
        RapidCaseEntryView entryView = new RapidCaseEntryView(courtCase, (c, participants) -> {
            CaseRepository.getInstance().save(c, null, () -> {
                com.recordsandtracking.model.CaseDeadline cd = entryViewHolder[0].getQuickDeadline();
                if (cd != null) {
                    new com.recordsandtracking.dao.CaseDeadlineDao().insert(cd);
                }
                com.recordsandtracking.model.Charge charge = new com.recordsandtracking.model.Charge();
                charge.setCaseId(c.getCaseId());
                charge.setParticulars(c.getChargeParticulars());
                charge.setPlea(c.getChargePlea());
                charge.setVerdict(c.getChargeVerdict());
                CaseRepository.getInstance().saveCharge(charge, () -> {
                    saveParticipantsInBackground(c, participants);
                    Platform.runLater(() -> {
                        Toast.showSuccess("Case " + c.getCaseNumber() + " saved successfully!");
                        if (cachedDashboard != null) cachedDashboard.refresh();
                        if (cachedCases != null) cachedCases.refresh();
                        onBack();
                    });
                });
            });
        }, () -> Platform.runLater(this::onBack));
        entryViewHolder[0] = entryView;

        contentArea.getChildren().add(entryView.getRoot());
    }

    public void registerKeyShortcuts(javafx.scene.Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.isControlDown() && e.isShiftDown() && e.getCode() == KeyCode.N) {
                openNewPersonDialog();
                e.consume();
            } else if (e.isControlDown() && e.getCode() == KeyCode.N) {
                openNewCaseDialog();
                e.consume();
            } else if (e.isControlDown() && (e.getCode() == KeyCode.F || e.getCode() == KeyCode.K)) {
                if (globalSearchField != null) {
                    globalSearchField.requestFocus();
                    globalSearchField.selectAll();
                    e.consume();
                }
            } else if (e.getCode() == KeyCode.ESCAPE) {
                if (searchResultsOverlay != null && searchResultsOverlay.isVisible()) {
                    hideSearchResults();
                    e.consume();
                } else if (showingDetail) {
                    onBack();
                    e.consume();
                }
            } else if (e.isControlDown() && e.getCode() == KeyCode.DIGIT1) {
                navigateTo("dashboard");
                e.consume();
            } else if (e.isControlDown() && e.getCode() == KeyCode.DIGIT2) {
                navigateTo("cases");
                e.consume();
            } else if (e.isControlDown() && e.getCode() == KeyCode.DIGIT3) {
                navigateTo("offenders");
                e.consume();
            } else if (e.isControlDown() && e.getCode() == KeyCode.DIGIT4) {
                navigateTo("reports");
                e.consume();
            } else if (e.isControlDown() && e.getCode() == KeyCode.DIGIT5) {
                navigateTo("bench_mode");
                e.consume();
            }
        });
    }

    private void openNewCaseDialog() {
        showCaseForm(null);
    }

    private void saveParticipantsInBackground(CourtCase c, List<RapidCaseEntryView.ParticipantEntry> entries) {
        if (entries.isEmpty())
            return;
        for (RapidCaseEntryView.ParticipantEntry entry : entries) {
            Person p = new Person();
            p.setFirstName(entry.firstName());
            p.setLastName(entry.lastName());
            if (!entry.nationalId().isBlank())
                p.setNationalId(entry.nationalId());
            new PersonDao().insert(p);
            CaseParticipant cp = new CaseParticipant();
            cp.setCaseId(c.getCaseId());
            cp.setPersonId(p.getPersonId());
            cp.setRoleType(entry.roleType());
            new com.recordsandtracking.dao.CaseDao().addParticipant(cp);
        }
    }

    private void openNewPersonDialog() {
        OffenderFormDialog dialog = new OffenderFormDialog(null);
        Optional<OffenderFormDialog.PersonCaseLink> result = dialog.showAndWait();
        result.ifPresent(link -> {
            PersonDao personDao = new PersonDao();
            personDao.insert(link.getPerson());
            if (link.getCourtCase() != null) {
                CaseParticipant cp = new CaseParticipant();
                cp.setCaseId(link.getCourtCase().getCaseId());
                cp.setPersonId(link.getPerson().getPersonId());
                cp.setRoleType("Accused");
                new CaseDao().addParticipant(cp);
            }
            if (cachedDashboard != null)
                cachedDashboard.refresh();
            if (cachedOffenders != null)
                cachedOffenders.refresh();
        });
    }

    public void showPersonDetail(Person person) {
        if (showingDetail) {
            if (!contentArea.getChildren().isEmpty()) {
                contentArea.getChildren().remove(contentArea.getChildren().size() - 1);
            }
        }
        hideCurrentCachedView();
        showingDetail = true;
        PersonDetailView detailView = new PersonDetailView(person, this::onBack);
        contentArea.getChildren().add(detailView.getRoot());
    }

    private void onBack() {
        if (!contentArea.getChildren().isEmpty()) {
            contentArea.getChildren().remove(contentArea.getChildren().size() - 1);
        }
        showingDetail = false;
        navigateTo(previousPage);
    }

    public void enterBenchMode(CourtCase courtCase) {
        if (showingDetail) {
            if (!contentArea.getChildren().isEmpty()) {
                contentArea.getChildren().remove(contentArea.getChildren().size() - 1);
            }
            showingDetail = false;
        }

        if (cachedDashboard == null) {
            // Force initialization of other cached views first
            navigateTo("dashboard");
        }

        hideCurrentCachedView();
        root.setLeft(null);
        cachedBenchMode.setSelectedCase(courtCase);

        cachedBenchMode.getRoot().setVisible(true);
        cachedBenchMode.getRoot().setManaged(true);
        cachedBenchMode.refresh();

        currentPage = "bench_mode";
    }

    public Parent getRoot() {
        return root;
    }
}
