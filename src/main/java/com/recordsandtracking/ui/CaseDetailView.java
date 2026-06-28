package com.recordsandtracking.ui;

import com.recordsandtracking.dao.CaseDao;
import com.recordsandtracking.dao.CaseStageHistoryDao;
import com.recordsandtracking.model.CaseParticipant;
import com.recordsandtracking.model.CaseStageHistory;
import com.recordsandtracking.model.Charge;
import com.recordsandtracking.model.CourtCase;
import com.recordsandtracking.model.Person;
import com.recordsandtracking.repository.CaseRepository;
import com.recordsandtracking.repository.PersonRepository;
import com.recordsandtracking.sync.SyncCoordinator;
import com.recordsandtracking.sync.PaymentReconciliationService;
import com.recordsandtracking.dao.CaseInvoiceDao;
import com.recordsandtracking.model.CaseInvoice;
import com.recordsandtracking.dao.CaseDeadlineDao;
import com.recordsandtracking.dao.AppealRecordDao;
import com.recordsandtracking.dao.ExhibitDao;
import com.recordsandtracking.dao.AdvocateNoticeDao;
import com.recordsandtracking.model.CaseDeadline;
import com.recordsandtracking.model.AppealRecord;
import com.recordsandtracking.model.Exhibit;
import com.recordsandtracking.model.AdvocateNotice;
import com.recordsandtracking.util.WorkflowPredefs;
import com.recordsandtracking.util.DialogUtil;
import javafx.application.Platform;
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

import com.recordsandtracking.sync.SyncCoordinator;
import javafx.stage.Modality;
import javafx.stage.Stage;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public class CaseDetailView {
    private final VBox root;
    private final CourtCase courtCase;
    private final CaseDao caseDao = new CaseDao();
    private final CaseStageHistoryDao stageHistoryDao = new CaseStageHistoryDao();
    private final CaseRepository caseRepo = CaseRepository.getInstance();
    private final ThemeManager tm = ThemeManager.getInstance();
    private final Runnable onBack;
    private final Consumer<Person> onViewPerson;
    private final Consumer<CourtCase> onEnterBenchMode;
    private final Consumer<CourtCase> onEditCase;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    public CaseDetailView(CourtCase courtCase, Runnable onBack) {
        this(courtCase, onBack, null, null, null);
    }

    public CaseDetailView(CourtCase courtCase, Runnable onBack, Consumer<Person> onViewPerson) {
        this(courtCase, onBack, onViewPerson, null, null);
    }

    public CaseDetailView(CourtCase courtCase, Runnable onBack, Consumer<Person> onViewPerson, Consumer<CourtCase> onEnterBenchMode, Consumer<CourtCase> onEditCase) {
        this.courtCase = courtCase;
        this.onBack = onBack;
        this.onViewPerson = onViewPerson;
        this.onEnterBenchMode = onEnterBenchMode;
        this.onEditCase = onEditCase;
        this.root = new VBox(0);
        populateUI(courtCase);
    }

    private void populateUI(CourtCase c) {

        VBox content = new VBox(0);
        content.setPadding(new Insets(0));

        // --- Top bar: back + edit ---
        HBox topBar = new HBox(12);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(24, 40, 0, 40));

        Button backBtn = new Button();
        FontIcon backIcon = new FontIcon(Feather.ARROW_LEFT);
        backIcon.setIconSize(16);
        backIcon.setIconColor(Color.web(tm.accentBlue()));
        backBtn.setGraphic(backIcon);
        backBtn.setText("Back to Cases");
        backBtn.setStyle("""
            -fx-background-color: transparent;
            -fx-cursor: hand;
            -fx-padding: 6 12;
            -fx-font-size: 13px;
            -fx-background-radius: 6;
        """);
        backBtn.setOnMouseEntered(e -> backBtn.setStyle(String.format("""
            -fx-background-color: %s18;
            -fx-cursor: hand;
            -fx-padding: 6 12;
            -fx-font-size: 13px;
            -fx-background-radius: 6;
        """, tm.accentBlue())));
        backBtn.setOnMouseExited(e -> backBtn.setStyle("""
            -fx-background-color: transparent;
            -fx-cursor: hand;
            -fx-padding: 6 12;
            -fx-font-size: 13px;
            -fx-background-radius: 6;
        """));
        backBtn.setOnAction(e -> onBack.run());

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);

        Button editBtn = new Button("Edit Case");
        editBtn.getStyleClass().add("accent");
        final CourtCase caseRef = c;
        editBtn.setOnAction(e -> handleEdit(caseRef));

        String neutralBtnStyle = String.format("""
            -fx-background-color: transparent;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-cursor: hand;
        """, tm.isDark() ? "#444" : "#cccccc");

        Button transitionBtn = new Button("Transition Stage");
        transitionBtn.setStyle(neutralBtnStyle);
        transitionBtn.setOnAction(e -> handleTransitionStage(caseRef));

        FontIcon delIcon = new FontIcon(Feather.TRASH_2);
        delIcon.setIconSize(14);
        delIcon.setIconColor(Color.web(tm.accentRed()));
        Button deleteBtn = new Button("Delete");
        deleteBtn.setGraphic(delIcon);
        deleteBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-cursor: hand;
        """, tm.accentRed(), tm.accentRed()));
        deleteBtn.setOnAction(e -> handleDelete(caseRef));

        Button draftBtn = new Button("Drafting Shortcuts");
        FontIcon draftIcon = new FontIcon(Feather.EDIT_3);
        draftIcon.setIconSize(14);
        draftIcon.setIconColor(Color.web(tm.accentGreen()));
        draftBtn.setGraphic(draftIcon);
        draftBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-cursor: hand;
        """, tm.accentGreen(), tm.accentGreen()));
        draftBtn.setOnAction(e -> handleDraftingShortcuts(caseRef));

        Button procBtn = new Button("New Proceedings");
        FontIcon procIcon = new FontIcon(Feather.FILE_TEXT);
        procIcon.setIconSize(14);
        procIcon.setIconColor(Color.web(tm.accentBlue()));
        procBtn.setGraphic(procIcon);
        procBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-cursor: hand;
        """, tm.accentBlue(), tm.accentBlue()));
        procBtn.setOnAction(e -> com.recordsandtracking.util.ProceedingsTemplateService.generateAndOpen(caseRef, java.time.LocalDate.now(), caseRef.getJudgeName()));

        Button dangerToggleBtn = new Button(c.isDangerFile() ? "Unflag Danger" : "Flag Danger");
        FontIcon warningIcon = new FontIcon(Feather.ALERT_TRIANGLE);
        warningIcon.setIconSize(14);
        warningIcon.setIconColor(Color.web(tm.accentRed()));
        dangerToggleBtn.setGraphic(warningIcon);
        dangerToggleBtn.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-text-fill: %s;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 6 12;
            -fx-cursor: hand;
        """, tm.accentRed(), tm.accentRed()));
        dangerToggleBtn.setOnAction(e -> {
            if (c.isDangerFile()) {
                caseDao.unflagDanger(c.getCaseId());
                Toast.showSuccess("Unflagged case " + c.getCaseNumber());
            } else {
                TextInputDialog inputDlg = new TextInputDialog("Certificate of Urgency");
                inputDlg.setTitle("Flag as Danger File");
                inputDlg.setHeaderText("Please provide the reason for flagging this case:");
                inputDlg.setContentText("Reason:");
                DialogUtil.applyIcon(inputDlg);
                inputDlg.showAndWait().ifPresent(reason -> {
                    caseDao.flagAsDanger(c.getCaseId(), reason.isBlank() ? "Certificate of Urgency" : reason);
                    Toast.showSuccess("Flagged case " + c.getCaseNumber() + " as danger file.");
                });
            }
            caseRepo.getById(c.getCaseId(), refreshed -> {
                if (refreshed != null) {
                    Platform.runLater(() -> {
                        root.getChildren().clear();
                        populateUI(refreshed);
                    });
                }
            });
        });

        if (onEnterBenchMode != null) {
            Button benchBtn = new Button("Bench Mode");
            FontIcon benchIcon = new FontIcon(Feather.SHIELD);
            benchIcon.setIconSize(14);
            benchIcon.setIconColor(Color.web(tm.isDark() ? "#9a9aa2" : "#666666"));
            benchBtn.setGraphic(benchIcon);
            benchBtn.setStyle(neutralBtnStyle);
            benchBtn.setOnAction(e -> onEnterBenchMode.accept(caseRef));
            topBar.getChildren().addAll(backBtn, topSpacer, transitionBtn, benchBtn,
                buildMoreActionsMenu(c, dangerToggleBtn, deleteBtn, draftBtn, procBtn), editBtn);
        } else {
            topBar.getChildren().addAll(backBtn, topSpacer, transitionBtn,
                buildMoreActionsMenu(c, dangerToggleBtn, deleteBtn, draftBtn, procBtn), editBtn);
        }
        content.getChildren().add(topBar);

        // --- Header ---
        VBox header = new VBox(6);
        header.setPadding(new Insets(20, 40, 16, 40));

        HBox numberRow = new HBox(12);
        numberRow.setAlignment(Pos.CENTER_LEFT);

        Label caseNumber = new Label(or(c.getCaseNumber()));
        caseNumber.setFont(Font.font("System", FontWeight.BOLD, 28));
        numberRow.getChildren().add(caseNumber);

        if (c.isDangerFile()) {
            Label dangerBadge = buildBadge("⚠️ DANGER FILE", tm.accentRed() + "22", tm.accentRed());
            Tooltip.install(dangerBadge, new Tooltip("Danger reason: " + or(c.getDangerReason())));
            numberRow.getChildren().add(dangerBadge);
        }

        if (c.getCaseTitle() != null && !c.getCaseTitle().isBlank()) {
            Label titleLabel = new Label(c.getCaseTitle());
            titleLabel.setFont(Font.font("System", 16));
            titleLabel.getStyleClass().add("text-muted");
            titleLabel.setWrapText(true);
            header.getChildren().addAll(numberRow, titleLabel);
        } else {
            header.getChildren().add(numberRow);
        }

        // Badges row
        HBox badges = new HBox(8);
        badges.setPadding(new Insets(8, 0, 0, 0));

        if (c.getCaseCategory() != null) {
            badges.getChildren().add(buildBadge(c.getCaseCategory(),
                categoryBg(c.getCaseCategory()), categoryColor(c.getCaseCategory())));
        }
        if (c.getCaseStatus() != null) {
            String mappedStatus = com.recordsandtracking.util.WorkflowPredefs.mapStatus(c.getCaseStatus());
            boolean isOpen = !"Closed".equalsIgnoreCase(mappedStatus);
            badges.getChildren().add(buildBadge(mappedStatus,
                isOpen ? tm.badgeOpenBg() : tm.badgeClosedBg(),
                isOpen ? tm.badgeOpenText() : tm.badgeClosedText()));
        }
        if (c.getPriority() != null) {
            String pColor = switch (c.getPriority()) {
                case "HIGH" -> tm.accentRed();
                case "MEDIUM" -> tm.accentOrange();
                default -> tm.accentGreen();
            };
            badges.getChildren().add(buildBadge(c.getPriority() + " Priority",
                pColor + "18", pColor));
        }
        if (c.getAppealStatus() != null && !c.getAppealStatus().isBlank() && !"NONE".equals(c.getAppealStatus())) {
            badges.getChildren().add(buildBadge("Appeal: " + c.getAppealStatus(),
                tm.accentPurple() + "18", tm.accentPurple()));
        }

        header.getChildren().add(badges);
        content.getChildren().add(header);

        VBox timelineCard = buildTimelineCard(c);
        VBox.setMargin(timelineCard, new Insets(8, 40, 8, 40));
        content.getChildren().add(timelineCard);

        // --- Sections in a 2-column card layout ---
        FlowPane cards = new FlowPane();
        cards.setHgap(20);
        cards.setVgap(20);
        cards.setPadding(new Insets(8, 40, 32, 40));

        // Card 1: Case Information
        VBox caseInfoCard = buildCard("Case Information", Feather.BRIEFCASE, tm.accentBlue());
        GridPane caseGrid = buildDetailGrid();
        int row = 0;
        addDetailRow(caseGrid, row++, "Case Number", or(c.getCaseNumber()));
        addDetailRow(caseGrid, row++, "Category", or(c.getCaseCategory()));
        addDetailRow(caseGrid, row++, "Case Type", or(c.getCaseType()));
        addDetailRow(caseGrid, row++, "Court", or(c.getCourtName() != null ? c.getCourtName() : c.getCourtId()));
        addDetailRow(caseGrid, row++, "Filing Date", c.getFilingDate() != null ? c.getFilingDate().format(DATE_FMT) : "\u2014");
        addDetailRow(caseGrid, row++, "Status", or(c.getCaseStatus()));
        addDetailRow(caseGrid, row++, "Priority", or(c.getPriority()));
        caseInfoCard.getChildren().add(caseGrid);

        // Card 2: Charge Details
        VBox chargeCard = buildCard("Charge Details", Feather.FILE_TEXT, tm.accentOrange());
        GridPane chargeGrid = buildDetailGrid();
        int crow = 0;
        addDetailRow(chargeGrid, crow++, "Particulars", or(c.getChargeParticulars()));
        addDetailRow(chargeGrid, crow++, "Plea", or(c.getChargePlea()));
        addDetailRow(chargeGrid, crow++, "Verdict", c.getChargeVerdict() != null ? c.getChargeVerdict().replace("_", " ") : "\u2014");
        chargeCard.getChildren().add(chargeGrid);

        // Additional charges
        caseRepo.getCharges(c.getCaseId(), charges -> {
            Platform.runLater(() -> {
                if (charges.size() > 1) {
                    for (int i = 1; i < charges.size(); i++) {
                        Charge ch = charges.get(i);
                        Separator chSep = new Separator();
                        chSep.setPadding(new Insets(4, 0, 4, 0));
                        chargeCard.getChildren().add(chSep);

                        GridPane extraGrid = buildDetailGrid();
                        int erow = 0;
                        addDetailRow(extraGrid, erow++, "Charge " + (i + 1), or(ch.getParticulars()));
                        addDetailRow(extraGrid, erow++, "Plea", or(ch.getPlea()));
                        addDetailRow(extraGrid, erow++, "Verdict", or(ch.getVerdict()));
                        chargeCard.getChildren().add(extraGrid);
                    }
                }
            });
        });

        // Card 3: Judgment & Sentencing
        VBox judgmentCard = buildCard("Judgment & Sentencing", Feather.AWARD, tm.accentRed());
        GridPane judgGrid = buildDetailGrid();
        int jrow = 0;
        addDetailRow(judgGrid, jrow++, "Judgment Date", c.getDateOfJudgment() != null ? c.getDateOfJudgment().format(DATE_FMT) : "\u2014");
        addDetailRow(judgGrid, jrow++, "Sentence", or(c.getSentence()));
        addDetailRow(judgGrid, jrow++, "Mitigation", or(c.getMitigationNotes()));
        addDetailRow(judgGrid, jrow++, "Appeal Status", or(c.getAppealStatus()));
        judgmentCard.getChildren().add(judgGrid);

        // Card 4: Additional Details
        VBox detailCard = buildCard("Additional Details", Feather.INFO, tm.accentGreen());
        GridPane detGrid = buildDetailGrid();
        int drow = 0;
        addDetailRow(detGrid, drow++, "Prosecutor", or(c.getProsecutionCounsel()));
        addDetailRow(detGrid, drow++, "Court Assistant", or(c.getCourtAssistant()));
        addDetailRow(detGrid, drow++, "Location", or(c.getLocationOfOffence()));
        detailCard.getChildren().add(detGrid);

        // Card 5: Evidence & Hearings
        VBox evidenceCard = buildCard("Evidence & Hearings", Feather.CLIPBOARD, tm.accentPurple());
        GridPane evGrid = buildDetailGrid();
        int erow = 0;
        addDetailRow(evGrid, erow++, "Evidence", or(c.getEvidenceSummary()));
        addDetailRow(evGrid, erow++, "Hearings", or(c.getHearingDates()));
        evidenceCard.getChildren().add(evGrid);

        // Card 6: Description
        if (c.getDescription() != null && !c.getDescription().isBlank()) {
            VBox descCard = buildCard("Description", Feather.ALIGN_LEFT, tm.accentBlue());
            descCard.getChildren().add(buildHtmlViewer(c.getDescription()));
            cards.getChildren().add(descCard);
        }

        // Card 7: Participants — loaded from CaseDao.getParticipants
        List<CaseParticipant> participants = caseDao.getParticipants(c.getCaseId());
        if (!participants.isEmpty()) {
            VBox partCard = buildCard("Participants", Feather.USERS, tm.accentBlue());
            VBox partList = new VBox(8);
            partList.setPadding(new Insets(10, 16, 14, 16));
            partCard.getChildren().add(partList);
            cards.getChildren().add(partCard);

            for (CaseParticipant cp : participants) {
                PersonRepository.getInstance().getById(cp.getPersonId(), person -> {
                    if (person == null) return;
                    Platform.runLater(() -> {
                        HBox personRow = new HBox(10);
                        personRow.setAlignment(Pos.CENTER_LEFT);

                        Hyperlink nameLink = new Hyperlink(person.getFirstName() + " " + person.getLastName());
                        nameLink.setFont(Font.font("System", 13));
                        if (onViewPerson != null) {
                            nameLink.setOnAction(e -> onViewPerson.accept(person));
                        }

                        if (cp.getRoleType() != null && !cp.getRoleType().isBlank()) {
                            Label roleLabel = new Label(cp.getRoleType());
                            roleLabel.setPadding(new Insets(2, 8, 2, 8));
                            roleLabel.setFont(Font.font("System", 10));
                            roleLabel.setStyle(String.format(
                                "-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                                tm.accentBlue() + "22", tm.accentBlue()));
                            personRow.getChildren().addAll(nameLink, roleLabel);
                        } else {
                            personRow.getChildren().add(nameLink);
                        }
                        partList.getChildren().add(personRow);
                    });
                });
            }
        }

        VBox paymentCard = buildPaymentsCard(c);
        VBox deadlinesCard = buildDeadlinesCard(c);
        VBox exhibitsCard = buildExhibitsCard(c);
        VBox noticesCard = buildNoticesCard(c);
        VBox appealTimelineCard = buildAppealTimelineCard(c);
        cards.getChildren().addAll(0, java.util.List.of(caseInfoCard, chargeCard, judgmentCard, detailCard, evidenceCard, paymentCard, deadlinesCard, exhibitsCard, noticesCard, appealTimelineCard));

        // Set card widths to fill ~half
        for (var node : cards.getChildren()) {
            if (node instanceof VBox card) {
                card.setPrefWidth(420);
                card.setMinWidth(300);
                card.setMaxWidth(500);
            }
        }

        content.getChildren().add(cards);

        // Wrap in scroll
        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        root.getChildren().add(scrollPane);
    }

    /** Secondary actions live behind one "More" menu so the action bar stays scannable. */
    private MenuButton buildMoreActionsMenu(CourtCase c, Button dangerToggleBtn, Button deleteBtn,
                                            Button draftBtn, Button procBtn) {
        MenuItem procItem = new MenuItem("New Proceedings");
        procItem.setOnAction(e -> procBtn.fire());
        MenuItem draftItem = new MenuItem("Drafting Shortcuts");
        draftItem.setOnAction(e -> draftBtn.fire());
        MenuItem dangerItem = new MenuItem(c.isDangerFile() ? "Unflag Danger File" : "Flag as Danger File");
        dangerItem.setOnAction(e -> dangerToggleBtn.fire());
        MenuItem deleteItem = new MenuItem("Delete Case");
        deleteItem.setStyle("-fx-text-fill: " + tm.accentRed() + ";");
        deleteItem.setOnAction(e -> deleteBtn.fire());

        MenuButton more = new MenuButton("More");
        FontIcon moreIcon = new FontIcon(Feather.MORE_HORIZONTAL);
        moreIcon.setIconSize(14);
        more.setGraphic(moreIcon);
        more.getItems().addAll(procItem, draftItem, new SeparatorMenuItem(), dangerItem, deleteItem);
        more.setStyle(String.format("""
            -fx-background-color: transparent;
            -fx-border-color: %s;
            -fx-border-radius: 6;
            -fx-background-radius: 6;
            -fx-padding: 4 10;
            -fx-cursor: hand;
        """, tm.isDark() ? "#444" : "#cccccc"));
        return more;
    }

    private javafx.scene.web.WebView buildHtmlViewer(String html) {
        boolean dark = tm.isDark();
        String bg = dark ? "#1c1c1c" : "#ffffff";
        String fg = dark ? "#fafafa"  : "#09090b";
        String content = "<!DOCTYPE html><html><head><meta charset='UTF-8'><style>" +
            "*{margin:0;padding:0;box-sizing:border-box}" +
            "body{background:" + bg + ";color:" + fg + ";font-family:system-ui,sans-serif;" +
            "font-size:13px;padding:12px 16px;line-height:1.7}" +
            "ul,ol{padding-left:22px;margin:4px 0}li{margin:2px 0}" +
            "b,strong{font-weight:bold}i,em{font-style:italic}u{text-decoration:underline}" +
            "h1{font-size:1.4em;font-weight:bold;margin:6px 0}" +
            "h2{font-size:1.15em;font-weight:bold;margin:4px 0}" +
            "p{margin:2px 0}" +
            "</style></head><body>" + html + "</body></html>";
        javafx.scene.web.WebView wv = new javafx.scene.web.WebView();
        wv.getEngine().loadContent(content);
        wv.setContextMenuEnabled(false);
        // Auto-size to content height once loaded
        wv.getEngine().getLoadWorker().stateProperty().addListener((obs, old, state) -> {
            if (state == javafx.concurrent.Worker.State.SUCCEEDED) {
                Object h = wv.getEngine().executeScript(
                    "document.body.scrollHeight");
                if (h instanceof Number n)
                    wv.setPrefHeight(n.doubleValue() + 24);
            }
        });
        wv.setPrefHeight(120);
        return wv;
    }

    private VBox buildCard(String title, Feather icon, String color) {
        VBox card = new VBox(0);
        card.setStyle(String.format("""
            -fx-background-color: %s;
            -fx-border-color: %s;
            -fx-border-width: 1;
            -fx-border-radius: 8;
            -fx-background-radius: 8;
        """, tm.isDark() ? "#1e1e1e" : "#ffffff", tm.isDark() ? "#333" : "#e5e5e5"));

        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(15);
        fi.setIconColor(Color.web(color));

        Label label = new Label(title);
        label.setFont(Font.font("System", FontWeight.SEMI_BOLD, 14));

        HBox header = new HBox(8, fi, label);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(14, 16, 10, 16));
        header.setStyle(String.format("-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0;",
            tm.isDark() ? "#333" : "#e5e5e5"));

        card.getChildren().add(header);
        return card;
    }

    private record TimelineEvent(java.time.LocalDateTime when, Feather icon, String color,
                                 String title, String meta, String notes) {}

    /** Muted slate for informational events — color is reserved for states that need attention. */
    private String timelineNeutral() {
        return tm.isDark() ? "#8b93a7" : "#64748b";
    }

    private List<TimelineEvent> collectTimelineEvents(CourtCase c) {
        List<TimelineEvent> events = new java.util.ArrayList<>();
        String neutral = timelineNeutral();

        if (c.getFilingDate() != null) {
            events.add(new TimelineEvent(c.getFilingDate().atStartOfDay(), Feather.FILE_PLUS, neutral,
                "Case filed", c.getFilingDate().format(DATE_FMT), null));
        }

        for (CaseStageHistory h : stageHistoryDao.findByCaseId(c.getCaseId())) {
            if (h.getChangedAt() == null) continue;
            String transition = h.getFromStatus() == null
                ? "Case moved to " + h.getToStatus()
                : "Case moved from " + h.getFromStatus() + " to " + h.getToStatus();
            events.add(new TimelineEvent(h.getChangedAt(), Feather.FLAG, neutral,
                transition, h.getChangedAt().toLocalDate().format(DATE_FMT) + " • " + or(h.getChangedBy()), h.getNotes()));
        }

        for (CaseDeadline d : new CaseDeadlineDao().findByCaseId(c.getCaseId())) {
            if (d.getDueDate() == null) continue;
            boolean overdue = "Pending".equalsIgnoreCase(d.getStatus()) && d.getDueDate().isBefore(java.time.LocalDate.now());
            boolean met = "Met".equalsIgnoreCase(d.getStatus());
            String color = overdue ? tm.accentRed() : met ? tm.accentGreen() : tm.accentOrange();
            events.add(new TimelineEvent(d.getDueDate().atStartOfDay(), Feather.CLOCK, color,
                "Deadline: " + or(d.getDeadlineType()) + (overdue ? " (OVERDUE)" : ""),
                "Due " + d.getDueDate().format(DATE_FMT) + " • " + or(d.getStatus()), d.getDescription()));
        }

        for (CaseInvoice inv : new CaseInvoiceDao().findByCaseId(c.getCaseId())) {
            java.time.LocalDateTime when = inv.getUpdatedAt() != null ? inv.getUpdatedAt() : inv.getCreatedAt();
            if (when == null) continue;
            boolean paid = "Paid".equalsIgnoreCase(inv.getStatus());
            String title = paid
                ? String.format("Payment received — %s (KES %,.0f)", or(inv.getDescription()), inv.getAmount())
                : String.format("Fee assessed — %s (KES %,.0f, awaiting payment)", or(inv.getDescription()), inv.getAmount());
            String meta = when.toLocalDate().format(DATE_FMT) +
                (inv.getMpesaReceiptNumber() != null ? " • M-Pesa " + inv.getMpesaReceiptNumber() : "");
            events.add(new TimelineEvent(when, Feather.DOLLAR_SIGN,
                paid ? tm.accentGreen() : tm.accentOrange(), title, meta, null));
        }

        for (Exhibit ex : new ExhibitDao().findByCaseId(c.getCaseId())) {
            java.time.LocalDateTime when = ex.getSubmittedDate() != null
                ? ex.getSubmittedDate().atStartOfDay() : ex.getCreatedAt();
            if (when == null) continue;
            events.add(new TimelineEvent(when, Feather.PAPERCLIP, neutral,
                "Exhibit " + or(ex.getExhibitNumber()) + " — " + or(ex.getStatus()),
                when.toLocalDate().format(DATE_FMT) + " • " + or(ex.getParty()), ex.getDescription()));
        }

        for (AdvocateNotice n : new AdvocateNoticeDao().findByCaseId(c.getCaseId())) {
            java.time.LocalDateTime when = n.getSentDate() != null
                ? n.getSentDate().atStartOfDay() : n.getCreatedAt();
            if (when == null) continue;
            events.add(new TimelineEvent(when, Feather.SEND, neutral,
                "Notice: " + or(n.getNoticeType()) + " to " + or(n.getAdvocateName()),
                when.toLocalDate().format(DATE_FMT) + " • " + or(n.getStatus()) + " • " + or(n.getDeliveryMethod()), null));
        }

        events.sort(java.util.Comparator.comparing(TimelineEvent::when).reversed());
        return events;
    }

    private VBox buildTimelineCard(CourtCase c) {
        VBox card = buildCard("Case Timeline", Feather.CLOCK, tm.accentBlue());
        List<TimelineEvent> allEvents = collectTimelineEvents(c);
        VBox list = new VBox(0);
        list.setPadding(new Insets(16));
        card.getChildren().add(list);

        if (allEvents.isEmpty()) {
            Label empty = new Label("No activity has been recorded for this case yet.");
            empty.setWrapText(true);
            empty.setFont(Font.font("System", 12));
            empty.getStyleClass().add("text-muted");
            list.getChildren().add(empty);
            return card;
        }

        renderTimelineEvents(list, allEvents, true);
        return card;
    }

    private static final int TIMELINE_COLLAPSED_SIZE = 6;

    private void renderTimelineEvents(VBox list, List<TimelineEvent> allEvents, boolean collapse) {
        boolean truncated = collapse && allEvents.size() > TIMELINE_COLLAPSED_SIZE;
        List<TimelineEvent> history = truncated ? allEvents.subList(0, TIMELINE_COLLAPSED_SIZE) : allEvents;

        for (int i = 0; i < history.size(); i++) {
            TimelineEvent event = history.get(i);

            StackPane markerPane = new StackPane();
            markerPane.setPrefWidth(30);
            markerPane.setMinWidth(30);
            markerPane.setAlignment(Pos.TOP_CENTER);

            VBox lineBox = new VBox();
            lineBox.setAlignment(Pos.TOP_CENTER);

            Region topSegment = new Region();
            topSegment.setPrefWidth(2);
            topSegment.setMaxWidth(2);
            topSegment.setStyle("-fx-background-color: " + (tm.isDark() ? "#383838" : "#dedede") + ";");

            Region bottomSegment = new Region();
            bottomSegment.setPrefWidth(2);
            bottomSegment.setMaxWidth(2);
            bottomSegment.setStyle("-fx-background-color: " + (tm.isDark() ? "#383838" : "#dedede") + ";");

            topSegment.setMinHeight(10);
            topSegment.setPrefHeight(10);
            bottomSegment.setMinHeight(20);
            bottomSegment.setPrefHeight(20);
            VBox.setVgrow(bottomSegment, Priority.ALWAYS);

            if (history.size() > 1) {
                if (i == 0) {
                    Region topSpace = new Region();
                    topSpace.setMinHeight(10); topSpace.setPrefHeight(10);
                    lineBox.getChildren().addAll(topSpace, bottomSegment);
                } else if (i == history.size() - 1) {
                    Region bottomSpace = new Region();
                    bottomSpace.setMinHeight(20); bottomSpace.setPrefHeight(20);
                    VBox.setVgrow(bottomSpace, Priority.ALWAYS);
                    lineBox.getChildren().addAll(topSegment, bottomSpace);
                } else {
                    lineBox.getChildren().addAll(topSegment, bottomSegment);
                }
            }

            javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(5);
            StackPane.setMargin(dot, new Insets(6, 0, 0, 0));
            dot.setFill(Color.web(event.color()));
            if (i == 0) {
                dot.setRadius(6);
                dot.setStroke(Color.web(event.color() + "44"));
                dot.setStrokeWidth(3);
            }

            markerPane.getChildren().addAll(lineBox, dot);

            VBox contentBox = new VBox(4);
            contentBox.setPadding(new Insets(2, 0, 18, 8));
            contentBox.setMinHeight(54);
            HBox.setHgrow(contentBox, Priority.ALWAYS);

            FontIcon evIcon = new FontIcon(event.icon());
            evIcon.setIconSize(13);
            evIcon.setIconColor(Color.web(event.color()));
            Label title = new Label(event.title());
            title.setFont(Font.font("System", FontWeight.BOLD, 13));
            title.setWrapText(true);
            HBox titleRowBox = new HBox(6, evIcon, title);
            titleRowBox.setAlignment(Pos.CENTER_LEFT);

            Label meta = new Label(event.meta());
            meta.setFont(Font.font("System", 11));
            meta.setStyle("-fx-text-fill: " + (tm.isDark() ? "#a8aeb8" : "#5a6068") + ";");

            contentBox.getChildren().addAll(titleRowBox, meta);

            if (event.notes() != null && !event.notes().isBlank()) {
                Label notes = new Label(event.notes());
                notes.setWrapText(true);
                notes.setFont(Font.font("System", 12));
                notes.setPadding(new Insets(4, 10, 4, 10));
                // Plain text block with a left accent — a full border reads as an editable field.
                notes.setStyle(String.format(
                    "-fx-border-color: transparent transparent transparent %s; -fx-border-width: 0 0 0 3; -fx-text-fill: %s;",
                    event.color(), tm.isDark() ? "#c8cdd6" : "#444444"
                ));
                contentBox.getChildren().add(notes);
            }

            HBox row = new HBox(0, markerPane, contentBox);
            list.getChildren().add(row);
        }

        if (truncated) {
            Hyperlink showAll = new Hyperlink("Show full history (" + allEvents.size() + " events)");
            showAll.setFont(Font.font("System", 12));
            showAll.setOnAction(e -> {
                list.getChildren().clear();
                renderTimelineEvents(list, allEvents, false);
            });
            list.getChildren().add(showAll);
        }
    }

    private GridPane buildDetailGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(10);
        grid.setPadding(new Insets(12, 16, 14, 16));

        ColumnConstraints keyCol = new ColumnConstraints();
        keyCol.setPrefWidth(110);
        keyCol.setMinWidth(90);
        ColumnConstraints valCol = new ColumnConstraints();
        valCol.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(keyCol, valCol);

        return grid;
    }

    private void addDetailRow(GridPane grid, int row, String label, String value) {
        Label keyLabel = new Label(label);
        keyLabel.setFont(Font.font("System", 12));
        keyLabel.getStyleClass().add("text-muted");

        Label valLabel = new Label(value);
        valLabel.setFont(Font.font("System", 13));
        valLabel.setWrapText(true);

        grid.add(keyLabel, 0, row);
        grid.add(valLabel, 1, row);
    }

    private Label buildBadge(String text, String bg, String textColor) {
        Label badge = new Label(text);
        badge.setPadding(new Insets(4, 12, 4, 12));
        badge.setFont(Font.font("System", FontWeight.MEDIUM, 11));
        badge.setStyle(String.format(
            "-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 6;",
            bg, textColor));
        return badge;
    }

    private String categoryBg(String cat) {
        return switch (cat) {
            case "Criminal" -> tm.badgeCriminalBg();
            case "Traffic" -> tm.badgeTrafficBg();
            case "Civil" -> tm.badgeCivilBg();
            case "Succession" -> tm.badgeSuccessionBg();
            case "Children" -> tm.badgeChildrenBg();
            default -> tm.badgeOtherBg();
        };
    }

    private String categoryColor(String cat) {
        return switch (cat) {
            case "Criminal" -> tm.badgeCriminalText();
            case "Traffic" -> tm.badgeTrafficText();
            case "Civil" -> tm.badgeCivilText();
            case "Succession" -> tm.badgeSuccessionText();
            case "Children" -> tm.badgeChildrenText();
            default -> tm.badgeOtherText();
        };
    }

    private String or(String s) {
        return (s != null && !s.isBlank()) ? s : "\u2014";
    }

    private void handleEdit(CourtCase c) {
        if (onEditCase != null) {
            onEditCase.accept(c);
        }
    }

    private void handleTransitionStage(CourtCase c) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Transition Stage");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Log a stage transition for case: " + c.getCaseNumber());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setResizable(true);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(440);

        Label currentStatusLabel = new Label("Current Status: " + com.recordsandtracking.util.WorkflowPredefs.mapStatus(c.getCaseStatus()));
        currentStatusLabel.setFont(Font.font("System", FontWeight.BOLD, 13));

        ComboBox<String> statusSelect = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(
                "Registered", "Mention", "Hearing", "Ruling", "Appeal", "Closed"
        ));
        statusSelect.setValue(com.recordsandtracking.util.WorkflowPredefs.mapStatus(c.getCaseStatus()));
        statusSelect.setMaxWidth(Double.MAX_VALUE);

        Label notesTitleLabel = new Label("Select Transition Note *");
        notesTitleLabel.setFont(Font.font("System", FontWeight.BOLD, 12));
        notesTitleLabel.setStyle("-fx-text-fill: " + (tm.isDark() ? "#8a8a8a" : "#5a5a5a") + ";");

        VBox notesContainer = new VBox(8);
        ToggleGroup notesGroup = new ToggleGroup();

        Runnable loadPredefNotes = () -> {
            notesContainer.getChildren().clear();
            notesGroup.getToggles().clear();
            String selStatus = statusSelect.getValue();
            if (selStatus != null) {
                List<String> notes = com.recordsandtracking.util.WorkflowPredefs.getShuffledNotesFor(selStatus);
                for (String note : notes) {
                    RadioButton rb = new RadioButton(note);
                    rb.setWrapText(true);
                    rb.setMaxWidth(390);
                    rb.setToggleGroup(notesGroup);
                    rb.setStyle("-fx-font-size: 12px;");
                    notesContainer.getChildren().add(rb);
                }
                if (!notesContainer.getChildren().isEmpty()) {
                    ((RadioButton) notesContainer.getChildren().get(0)).setSelected(true);
                }
            }
            if (dialog.getDialogPane().getScene() != null && dialog.getDialogPane().getScene().getWindow() != null) {
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
            }
        };

        statusSelect.valueProperty().addListener((obs, oldV, newV) -> loadPredefNotes.run());
        loadPredefNotes.run(); // initial load

        box.getChildren().addAll(
                currentStatusLabel,
                new Label("New Status / Stage:"),
                statusSelect,
                notesTitleLabel,
                notesContainer
        );
        dialog.getDialogPane().setContent(box);

        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.setText("Save Transition");
        okBtn.getStyleClass().add("accent");

        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            if (statusSelect.getValue() == null) {
                Toast.showError("Please select a status.");
                ev.consume();
            } else if (!com.recordsandtracking.util.WorkflowPredefs.isValidTransition(c.getCaseStatus(), statusSelect.getValue())) {
                Toast.showError("Invalid transition: " +
                    com.recordsandtracking.util.WorkflowPredefs.mapStatus(c.getCaseStatus()) +
                    " → " + statusSelect.getValue());
                ev.consume();
            }
        });

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                String newStatus = statusSelect.getValue();
                RadioButton selectedRb = (RadioButton) notesGroup.getSelectedToggle();
                String notes = selectedRb != null ? selectedRb.getText() : "Stage transitioned to " + newStatus;

                caseRepo.transitionStatus(c.getCaseId(), newStatus, notes, () -> {
                    caseRepo.getById(c.getCaseId(), refreshed -> {
                        if (refreshed != null) {
                            Platform.runLater(() -> {
                                root.getChildren().clear();
                                populateUI(refreshed);
                            });
                        }
                    });
                });
            }
        });
    }

    private void handleDelete(CourtCase c) {
        Dialog<Boolean> confirm = new Dialog<>();
        confirm.setTitle("Confirm Deletion");
        confirm.setHeaderText(null);
        confirm.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(confirm);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 8, 24));
        box.setPrefWidth(400);

        FontIcon warnIcon = new FontIcon(Feather.ALERT_TRIANGLE);
        warnIcon.setIconSize(28);
        warnIcon.setIconColor(Color.web(tm.accentRed()));

        Label titleLabel = new Label("Delete case " + c.getCaseNumber() + "?");
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 16));

        HBox titleRow = new HBox(12, warnIcon, titleLabel);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Label detailLabel = new Label("This case will be soft-deleted. The record can be restored later if needed.");
        detailLabel.setWrapText(true);
        detailLabel.getStyleClass().add("text-muted");

        box.getChildren().addAll(titleRow, detailLabel);
        confirm.getDialogPane().setContent(box);

        ButtonType deleteType = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        confirm.getDialogPane().getButtonTypes().addAll(deleteType, ButtonType.CANCEL);

        Button delBtn = (Button) confirm.getDialogPane().lookupButton(deleteType);
        delBtn.setStyle("-fx-background-color: " + tm.accentRed() + "; -fx-text-fill: white;");

        confirm.setResultConverter(bt -> bt == deleteType);
        Optional<Boolean> result = confirm.showAndWait();
        if (result.isPresent() && result.get()) {
            caseRepo.delete(c.getCaseId(), () -> Platform.runLater(onBack));
        }
    }

    private void handleDraftingShortcuts(CourtCase c) {
        DraftingShortcutsDialog dialog = new DraftingShortcutsDialog(c);
        dialog.showAndWait();
    }

    private VBox buildPaymentsCard(CourtCase c) {
        VBox card = buildCard("Fees & Payments", Feather.CREDIT_CARD, tm.accentOrange());
        VBox list = new VBox(8);
        list.setPadding(new Insets(10, 16, 14, 16));
        card.getChildren().add(list);

        new Thread(() -> {
            CaseInvoiceDao invoiceDao = new CaseInvoiceDao();
            List<CaseInvoice> invoices = invoiceDao.findByCaseId(c.getCaseId());
            double totalPaid = invoiceDao.getTotalPaidByCaseId(c.getCaseId());
            double totalOutstanding = invoiceDao.getTotalOutstandingByCaseId(c.getCaseId());
            
            Platform.runLater(() -> {
                boolean allSettled = totalOutstanding <= 0 && !invoices.isEmpty();
                Label summaryLbl = new Label(allSettled
                    ? "✓ All fees paid"
                    : String.format("KES %,.2f outstanding", totalOutstanding));
                summaryLbl.setFont(Font.font("System", FontWeight.BOLD, 13));
                summaryLbl.setTextFill(Color.web(allSettled ? tm.accentGreen() : tm.accentOrange()));

                Label paidLbl = new Label(String.format("KES %,.2f paid to date", totalPaid));
                paidLbl.setFont(Font.font("System", 11));
                paidLbl.getStyleClass().add("text-muted");

                VBox summaryBox = new VBox(2, summaryLbl, paidLbl);
                summaryBox.setPadding(new Insets(0, 0, 10, 0));
                list.getChildren().add(summaryBox);

                if (invoices.isEmpty()) {
                    Label empty = new Label("No fee assessments recorded for this case.");
                    empty.getStyleClass().add("text-muted");
                    empty.setFont(Font.font("System", 12));
                    list.getChildren().add(empty);
                } else {
                    for (CaseInvoice inv : invoices) {
                        HBox row = new HBox(8);
                        row.setAlignment(Pos.CENTER_LEFT);
                        row.setPadding(new Insets(4, 0, 4, 0));

                        VBox info = new VBox(2);
                        HBox.setHgrow(info, Priority.ALWAYS);
                        Label numLbl = new Label(inv.getInvoiceNumber() + " - KES " + String.format("%,.2f", inv.getAmount()));
                        numLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
                        
                        boolean overdue = false;
                        if ("Unpaid".equalsIgnoreCase(inv.getStatus()) && inv.getCreatedAt() != null) {
                            java.time.temporal.ChronoUnit unit = java.time.temporal.ChronoUnit.DAYS;
                            long days = unit.between(inv.getCreatedAt(), java.time.LocalDateTime.now());
                            if (days > 30) {
                                overdue = true;
                            }
                        }

                        if (overdue) {
                            numLbl.setTextFill(Color.web(tm.accentRed()));
                        }

                        Label descLbl = new Label(inv.getDescription() + (overdue ? " (⚠️ OVERDUE >30 DAYS)" : ""));
                        descLbl.setFont(Font.font("System", 10));
                        if (overdue) {
                            descLbl.setStyle("-fx-text-fill: " + tm.accentRed() + "; -fx-font-weight: bold;");
                        } else {
                            descLbl.getStyleClass().add("text-muted");
                        }
                        info.getChildren().addAll(numLbl, descLbl);

                        boolean paid = "Paid".equalsIgnoreCase(inv.getStatus());
                        Button actBtn = new Button();
                        actBtn.setFont(Font.font("System", 10));
                        actBtn.setPadding(new Insets(2, 6, 2, 6));
                        if (!paid) {
                            actBtn.setText("Pay");
                            actBtn.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;", tm.accentOrange()));
                            actBtn.setOnAction(e -> triggerDetailStkSimulation(inv, c));
                        } else {
                            actBtn.setText("Receipt");
                            actBtn.setStyle(String.format("-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 4; -fx-cursor: hand;", tm.sidebarText(), tm.sidebarSep()));
                            actBtn.setOnAction(e -> openDetailElectronicReceipt(inv));
                        }

                        row.getChildren().addAll(info, actBtn);
                        list.getChildren().add(row);
                    }
                }

                Button addStageBtn = new Button("Add Fee Stage");
                FontIcon plusIcon = new FontIcon(Feather.PLUS);
                plusIcon.setIconSize(11);
                addStageBtn.setGraphic(plusIcon);
                addStageBtn.setStyle(String.format("""
                    -fx-background-color: transparent;
                    -fx-text-fill: %s;
                    -fx-border-color: %s;
                    -fx-border-radius: 4;
                    -fx-background-radius: 4;
                    -fx-padding: 4 8;
                    -fx-cursor: hand;
                    -fx-font-size: 11px;
                """, tm.accentBlue(), tm.accentBlue()));
                addStageBtn.setOnAction(e -> openAddFeeStageDialog(c));

                Button statementBtn = new Button("Statement of Account");
                FontIcon printIcon = new FontIcon(Feather.PRINTER);
                printIcon.setIconSize(11);
                statementBtn.setGraphic(printIcon);
                statementBtn.setStyle(String.format("""
                    -fx-background-color: transparent;
                    -fx-text-fill: %s;
                    -fx-border-color: %s;
                    -fx-border-radius: 4;
                    -fx-background-radius: 4;
                    -fx-padding: 4 8;
                    -fx-cursor: hand;
                    -fx-font-size: 11px;
                """, tm.accentGreen(), tm.accentGreen()));
                statementBtn.setOnAction(e -> handlePrintStatementOfAccount(c, invoices, totalPaid, totalOutstanding));

                HBox btnRow = new HBox(8, addStageBtn, statementBtn);
                btnRow.setPadding(new Insets(8, 0, 0, 0));
                list.getChildren().add(btnRow);
            });
        }).start();

        return card;
    }

    private void openAddFeeStageDialog(CourtCase c) {
        boolean dark = tm.isDark();
        String inputStyle = String.format(
            "-fx-background-color: %s; -fx-text-fill: %s; -fx-border-color: %s; " +
            "-fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 9 12; -fx-font-size: 13px;",
            dark ? "#1c1c1c" : "#ffffff", dark ? "#fafafa" : "#09090b", dark ? "#3f3f46" : "#e4e4e7");
        String labelStyle = "-fx-text-fill: " + (dark ? "#e4e4e7" : "#18181b") + "; -fx-font-size: 12px; -fx-font-weight: bold;";

        TextField descField = new TextField();
        descField.setPromptText("e.g. Attestation of Consent, Citation fee");
        descField.setStyle(inputStyle);

        TextField amountField = new TextField();
        amountField.setPromptText("Amount in KES");
        amountField.setStyle(inputStyle);

        TextField payerNameField = new TextField(
            c.getComplainantName() != null ? c.getComplainantName() : "Registry Counter Payer");
        payerNameField.setStyle(inputStyle);

        TextField payerPhoneField = new TextField("+254712345678");
        payerPhoneField.setStyle(inputStyle);

        Label descLbl = new Label("Fee Stage Description"); descLbl.setStyle(labelStyle);
        Label amtLbl  = new Label("Amount (KES)");         amtLbl.setStyle(labelStyle);
        Label nameLbl = new Label("Payer Name");            nameLbl.setStyle(labelStyle);
        Label phLbl   = new Label("Payer Phone (STK Push target)"); phLbl.setStyle(labelStyle);

        // Action buttons inside content
        Button assessBtn = new Button("Assess Fee");
        assessBtn.setStyle(String.format(
            "-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; " +
            "-fx-padding: 9 20; -fx-background-radius: 6; -fx-cursor: hand; -fx-font-size: 13px;",
            tm.accentBlue()));

        Button cancelBtn = new Button("Cancel");
        cancelBtn.setStyle(String.format(
            "-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s; " +
            "-fx-border-radius: 6; -fx-padding: 9 20; -fx-cursor: hand; -fx-font-size: 13px;",
            tm.sidebarText(), tm.cardBorder()));

        HBox btnRow = new HBox(10, assessBtn, cancelBtn);
        btnRow.setAlignment(Pos.CENTER_RIGHT);
        btnRow.setPadding(new Insets(8, 0, 0, 0));

        VBox content = new VBox(10,
            descLbl, descField,
            amtLbl, amountField,
            nameLbl, payerNameField,
            phLbl, payerPhoneField,
            btnRow
        );
        content.setPadding(new Insets(20, 24, 8, 24));

        Stage stage = DialogHelper.show(
            root.getScene().getWindow(),
            "Assess Additional Fee Stage",
            "Create a custom fee stage invoice for this case.",
            content, 420, 460
        );

        cancelBtn.setOnAction(e -> stage.close());

        assessBtn.setOnAction(e -> {
            double val;
            try {
                val = Double.parseDouble(amountField.getText().trim());
                if (val <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                Toast.showError("Please enter a valid amount.");
                return;
            }
            CaseInvoice inv = new CaseInvoice();
            inv.setCaseId(c.getCaseId());
            inv.setInvoiceNumber("INV-2026-" + (1000 + new java.util.Random().nextInt(9000)));
            inv.setAmount(val);
            inv.setDescription(descField.getText());
            inv.setPayerName(payerNameField.getText());
            inv.setPayerPhone(payerPhoneField.getText());
            inv.setStatus("Unpaid");
            stage.close();
            new Thread(() -> {
                new CaseInvoiceDao().insert(inv);
                Platform.runLater(() -> {
                    Toast.showSuccess("Custom fee stage invoice generated successfully.");
                    caseRepo.getById(c.getCaseId(), refreshed -> {
                        if (refreshed != null) Platform.runLater(() -> {
                            root.getChildren().clear();
                            populateUI(refreshed);
                        });
                    });
                });
            }).start();
        });
    }

    private void handlePrintStatementOfAccount(CourtCase c, List<CaseInvoice> invoices, double totalPaid, double totalOutstanding) {
        Dialog<Void> printDialog = new Dialog<>();
        printDialog.setTitle("Statement of Account - " + c.getCaseNumber());
        DialogUtil.applyIcon(printDialog);
        printDialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox content = new VBox(12);
        content.setPadding(new Insets(24));
        content.setPrefWidth(500);

        Label title = new Label("JUDICIARY STATEMENT OF ACCOUNT");
        title.setFont(Font.font("System", FontWeight.BOLD, 16));
        title.setAlignment(Pos.CENTER);

        Label caseDetails = new Label(String.format("Case Number: %s\nTitle: %s\nCategory: %s", 
                c.getCaseNumber(), c.getCaseTitle(), c.getCaseCategory()));
        caseDetails.setFont(Font.font("System", 12));

        VBox table = new VBox(6);
        table.setPadding(new Insets(12, 0, 12, 0));
        
        HBox header = new HBox(8);
        Label hInv = new Label("INVOICE"); hInv.setPrefWidth(120); hInv.setFont(Font.font("System", FontWeight.BOLD, 12));
        Label hDesc = new Label("STAGE/DESC"); hDesc.setPrefWidth(180); hDesc.setFont(Font.font("System", FontWeight.BOLD, 12));
        Label hAmt = new Label("AMOUNT"); hAmt.setPrefWidth(90); hAmt.setFont(Font.font("System", FontWeight.BOLD, 12));
        Label hStat = new Label("STATUS"); hStat.setPrefWidth(70); hStat.setFont(Font.font("System", FontWeight.BOLD, 12));
        header.getChildren().addAll(hInv, hDesc, hAmt, hStat);
        table.getChildren().add(header);
        table.getChildren().add(new Separator());

        for (CaseInvoice inv : invoices) {
            HBox row = new HBox(8);
            Label lInv = new Label(inv.getInvoiceNumber()); lInv.setPrefWidth(120);
            Label lDesc = new Label(inv.getDescription()); lDesc.setPrefWidth(180);
            Label lAmt = new Label(String.format("KES %,.2f", inv.getAmount())); lAmt.setPrefWidth(90);
            Label lStat = new Label(inv.getStatus()); lStat.setPrefWidth(70);
            row.getChildren().addAll(lInv, lDesc, lAmt, lStat);
            table.getChildren().add(row);
        }

        table.getChildren().add(new Separator());
        
        Label totals = new Label(String.format("Total Invoiced: KES %,.2f\nTotal Paid: KES %,.2f\nTotal Outstanding: KES %,.2f", 
                totalPaid + totalOutstanding, totalPaid, totalOutstanding));
        totals.setFont(Font.font("System", FontWeight.BOLD, 13));

        Button print = new Button("Print Statement");
        print.getStyleClass().add("accent");
        print.setOnAction(e -> {
            Toast.showSuccess("Statement sent to printer spool successfully.");
            printDialog.close();
        });

        content.getChildren().addAll(title, caseDetails, table, totals, print);
        printDialog.getDialogPane().setContent(content);
        printDialog.showAndWait();
    }

    private VBox buildDeadlinesCard(CourtCase c) {
        VBox card = buildCard("Deadlines & Notifications", Feather.CLOCK, tm.accentRed());
        VBox list = new VBox(8);
        list.setPadding(new Insets(10, 16, 14, 16));
        card.getChildren().add(list);

        new Thread(() -> {
            CaseDeadlineDao deadlineDao = new CaseDeadlineDao();
            List<CaseDeadline> deadlines = deadlineDao.findByCaseId(c.getCaseId());
            Platform.runLater(() -> {
                if (deadlines.isEmpty()) {
                    Label empty = new Label("No deadlines set for this case.");
                    empty.getStyleClass().add("text-muted");
                    empty.setFont(Font.font("System", 12));
                    list.getChildren().add(empty);
                } else {
                    for (CaseDeadline cd : deadlines) {
                        HBox row = new HBox(8);
                        row.setAlignment(Pos.CENTER_LEFT);
                        row.setPadding(new Insets(4, 0, 4, 0));

                        VBox info = new VBox(2);
                        HBox.setHgrow(info, Priority.ALWAYS);
                        
                        Label typeLbl = new Label(cd.getDeadlineType() + " - Due: " + cd.getDueDate().format(DATE_FMT));
                        typeLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
                        
                        Label descLbl = new Label(cd.getDescription());
                        descLbl.setFont(Font.font("System", 10));
                        descLbl.getStyleClass().add("text-muted");
                        info.getChildren().addAll(typeLbl, descLbl);

                        Label badge = new Label(cd.getStatus().toUpperCase());
                        badge.setFont(Font.font("System", FontWeight.BOLD, 9));
                        badge.setPadding(new Insets(1, 5, 1, 5));
                        
                        String statusBg = tm.badgeClosedBg();
                        String statusText = tm.badgeClosedText();
                        if ("Pending".equalsIgnoreCase(cd.getStatus())) {
                            statusBg = tm.badgeTrafficBg();
                            statusText = tm.badgeTrafficText();
                        } else if ("Met".equalsIgnoreCase(cd.getStatus())) {
                            statusBg = tm.badgeOpenBg();
                            statusText = tm.badgeOpenText();
                        }
                        badge.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;", statusBg, statusText));

                        HBox actions = new HBox(4);
                        actions.setAlignment(Pos.CENTER_RIGHT);

                        if ("Pending".equalsIgnoreCase(cd.getStatus())) {
                            Button metBtn = new Button();
                            FontIcon checkIcon = new FontIcon(Feather.CHECK);
                            checkIcon.setIconSize(10);
                            metBtn.setGraphic(checkIcon);
                            metBtn.setTooltip(new Tooltip("Mark as Met"));
                            metBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
                            metBtn.setOnAction(e -> {
                                new Thread(() -> {
                                    deadlineDao.markAsMet(cd.getDeadlineId());
                                    com.recordsandtracking.util.NotificationService.getInstance().checkDeadlines();
                                    Platform.runLater(() -> {
                                        Toast.showSuccess("Deadline marked as met.");
                                        caseRepo.getById(c.getCaseId(), refreshed -> {
                                            if (refreshed != null) {
                                                Platform.runLater(() -> {
                                                    root.getChildren().clear();
                                                    populateUI(refreshed);
                                                });
                                            }
                                        });
                                    });
                                }).start();
                            });
                            actions.getChildren().add(metBtn);
                        }

                        Button delBtn = new Button();
                        FontIcon trashIcon = new FontIcon(Feather.TRASH);
                        trashIcon.setIconSize(10);
                        delBtn.setGraphic(trashIcon);
                        delBtn.setTooltip(new Tooltip("Delete Deadline"));
                        delBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
                        delBtn.setOnAction(e -> {
                            new Thread(() -> {
                                deadlineDao.delete(cd.getDeadlineId());
                                Platform.runLater(() -> {
                                    Toast.showSuccess("Deadline deleted.");
                                    caseRepo.getById(c.getCaseId(), refreshed -> {
                                        if (refreshed != null) {
                                            Platform.runLater(() -> {
                                                root.getChildren().clear();
                                                populateUI(refreshed);
                                            });
                                        }
                                    });
                                });
                            }).start();
                        });
                        actions.getChildren().add(delBtn);

                        row.getChildren().addAll(info, badge, actions);
                        list.getChildren().add(row);
                    }
                }

                Button addBtn = new Button("Add Deadline");
                FontIcon plusIcon = new FontIcon(Feather.PLUS);
                plusIcon.setIconSize(12);
                addBtn.setGraphic(plusIcon);
                addBtn.setStyle(String.format("""
                    -fx-background-color: transparent;
                    -fx-text-fill: %s;
                    -fx-border-color: %s;
                    -fx-border-radius: 4;
                    -fx-background-radius: 4;
                    -fx-padding: 4 8;
                    -fx-cursor: hand;
                    -fx-font-size: 11px;
                """, tm.accentBlue(), tm.accentBlue()));
                addBtn.setOnAction(e -> openAddDeadlineDialog(c));
                
                HBox btnRow = new HBox(addBtn);
                btnRow.setPadding(new Insets(8, 0, 0, 0));
                list.getChildren().add(btnRow);
            });
        }).start();

        return card;
    }

    private void openAddDeadlineDialog(CourtCase c) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Add Case Deadline");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Schedule a deadline for case: " + c.getCaseNumber());
        dialog.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(360);

        ComboBox<String> typeSelect = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(
            "Filing Response", "Filing Submission", "Compliance", "Service of Summons", "Custom Deadline"
        ));
        typeSelect.setValue("Filing Response");
        typeSelect.setMaxWidth(Double.MAX_VALUE);

        TextField descField = new TextField();
        descField.setPromptText("Filing of submissions within 4 days, etc.");

        DatePicker dueSelect = new DatePicker(java.time.LocalDate.now().plusDays(4));
        dueSelect.setMaxWidth(Double.MAX_VALUE);

        box.getChildren().addAll(
            new Label("Deadline Type:"), typeSelect,
            new Label("Description / Title:"), descField,
            new Label("Due Date:"), dueSelect
        );
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Add Deadline");

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                CaseDeadline cd = new CaseDeadline();
                cd.setDeadlineId(UUID.randomUUID().toString());
                cd.setCaseId(c.getCaseId());
                cd.setDeadlineType(typeSelect.getValue());
                cd.setDescription(descField.getText().isBlank() ? typeSelect.getValue() : descField.getText());
                cd.setDueDate(dueSelect.getValue());
                cd.setCreatedDate(java.time.LocalDate.now());
                cd.setStatus("Pending");
                cd.setAlertDaysBefore(3);
                cd.setNotificationSent(false);

                new Thread(() -> {
                    new CaseDeadlineDao().insert(cd);
                    com.recordsandtracking.util.NotificationService.getInstance().checkDeadlines();
                    Platform.runLater(() -> {
                        Toast.showSuccess("Deadline scheduled successfully.");
                        caseRepo.getById(c.getCaseId(), refreshed -> {
                            if (refreshed != null) {
                                Platform.runLater(() -> {
                                    root.getChildren().clear();
                                    populateUI(refreshed);
                                });
                            }
                        });
                    });
                }).start();
            }
        });
    }

    private VBox buildExhibitsCard(CourtCase c) {
        VBox card = buildCard("Exhibits Register", Feather.CLIPBOARD, tm.accentPurple());
        VBox list = new VBox(8);
        list.setPadding(new Insets(10, 16, 14, 16));
        card.getChildren().add(list);

        new Thread(() -> {
            ExhibitDao exhibitDao = new ExhibitDao();
            List<Exhibit> exhibits = exhibitDao.findByCaseId(c.getCaseId());
            Platform.runLater(() -> {
                if (exhibits.isEmpty()) {
                    Label empty = new Label("No exhibits tendered for this case.");
                    empty.getStyleClass().add("text-muted");
                    empty.setFont(Font.font("System", 12));
                    list.getChildren().add(empty);
                } else {
                    for (Exhibit ex : exhibits) {
                        HBox row = new HBox(8);
                        row.setAlignment(Pos.CENTER_LEFT);
                        row.setPadding(new Insets(4, 0, 4, 0));

                        VBox info = new VBox(2);
                        HBox.setHgrow(info, Priority.ALWAYS);
                        
                        Label numLbl = new Label(ex.getExhibitNumber() + " - " + ex.getDescription());
                        numLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
                        
                        Label descLbl = new Label("Tendered by: " + ex.getSubmittedBy() + " on " + ex.getSubmittedDate().format(DATE_FMT) + 
                                                   " | Location: " + (ex.getStorageLocation() != null ? ex.getStorageLocation() : "Unspecified"));
                        descLbl.setFont(Font.font("System", 10));
                        descLbl.getStyleClass().add("text-muted");
                        info.getChildren().addAll(numLbl, descLbl);

                        Label badge = new Label(ex.getStatus().toUpperCase());
                        badge.setFont(Font.font("System", FontWeight.BOLD, 9));
                        badge.setPadding(new Insets(1, 5, 1, 5));
                        
                        String statusBg = tm.badgeClosedBg();
                        String statusText = tm.badgeClosedText();
                        if ("Admitted".equalsIgnoreCase(ex.getStatus())) {
                            statusBg = tm.badgeOpenBg();
                            statusText = tm.badgeOpenText();
                        } else if ("Tendered".equalsIgnoreCase(ex.getStatus())) {
                            statusBg = tm.badgeTrafficBg();
                            statusText = tm.badgeTrafficText();
                        }
                        badge.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;", statusBg, statusText));

                        HBox actions = new HBox(4);
                        actions.setAlignment(Pos.CENTER_RIGHT);

                        Button admitBtn = new Button();
                        FontIcon checkIcon = new FontIcon(Feather.CHECK_CIRCLE);
                        checkIcon.setIconSize(10);
                        admitBtn.setGraphic(checkIcon);
                        admitBtn.setTooltip(new Tooltip("Mark as Admitted"));
                        admitBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
                        admitBtn.setOnAction(e -> {
                            new Thread(() -> {
                                ex.setStatus("Admitted");
                                exhibitDao.update(ex);
                                Platform.runLater(() -> {
                                    Toast.showSuccess("Exhibit marked as Admitted.");
                                    caseRepo.getById(c.getCaseId(), refreshed -> {
                                        if (refreshed != null) {
                                            Platform.runLater(() -> {
                                                root.getChildren().clear();
                                                populateUI(refreshed);
                                            });
                                        }
                                    });
                                });
                            }).start();
                        });

                        Button delBtn = new Button();
                        FontIcon trashIcon = new FontIcon(Feather.TRASH);
                        trashIcon.setIconSize(10);
                        delBtn.setGraphic(trashIcon);
                        delBtn.setTooltip(new Tooltip("Delete Exhibit"));
                        delBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
                        delBtn.setOnAction(e -> {
                            new Thread(() -> {
                                exhibitDao.delete(ex.getExhibitId());
                                Platform.runLater(() -> {
                                    Toast.showSuccess("Exhibit deleted.");
                                    caseRepo.getById(c.getCaseId(), refreshed -> {
                                        if (refreshed != null) {
                                            Platform.runLater(() -> {
                                                root.getChildren().clear();
                                                populateUI(refreshed);
                                            });
                                        }
                                    });
                                });
                            }).start();
                        });
                        
                        if ("Tendered".equalsIgnoreCase(ex.getStatus())) {
                            actions.getChildren().add(admitBtn);
                        }
                        actions.getChildren().add(delBtn);

                        row.getChildren().addAll(info, badge, actions);
                        list.getChildren().add(row);
                    }
                }

                Button addBtn = new Button("Add Exhibit");
                FontIcon plusIcon = new FontIcon(Feather.PLUS);
                plusIcon.setIconSize(11);
                addBtn.setGraphic(plusIcon);
                addBtn.setStyle(String.format("""
                    -fx-background-color: transparent;
                    -fx-text-fill: %s;
                    -fx-border-color: %s;
                    -fx-border-radius: 4;
                    -fx-background-radius: 4;
                    -fx-padding: 4 8;
                    -fx-cursor: hand;
                    -fx-font-size: 11px;
                """, tm.accentBlue(), tm.accentBlue()));
                addBtn.setOnAction(e -> openAddExhibitDialog(c));

                Button printBtn = new Button("Print Register");
                FontIcon printIcon = new FontIcon(Feather.PRINTER);
                printIcon.setIconSize(11);
                printBtn.setGraphic(printIcon);
                printBtn.setStyle(String.format("""
                    -fx-background-color: transparent;
                    -fx-text-fill: %s;
                    -fx-border-color: %s;
                    -fx-border-radius: 4;
                    -fx-background-radius: 4;
                    -fx-padding: 4 8;
                    -fx-cursor: hand;
                    -fx-font-size: 11px;
                """, tm.accentGreen(), tm.accentGreen()));
                printBtn.setOnAction(e -> {
                    Toast.showSuccess("Exhibit Register printed to spool for case " + c.getCaseNumber());
                });

                HBox btnRow = new HBox(8, addBtn, printBtn);
                btnRow.setPadding(new Insets(8, 0, 0, 0));
                list.getChildren().add(btnRow);
            });
        }).start();

        return card;
    }

    private void openAddExhibitDialog(CourtCase c) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Tender New Exhibit");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Record an exhibit for case: " + c.getCaseNumber());
        dialog.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(380);

        ComboBox<String> partySelect = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(
            "Prosecution", "Defence"
        ));
        partySelect.setValue("Prosecution");
        partySelect.setMaxWidth(Double.MAX_VALUE);

        TextField descField = new TextField();
        descField.setPromptText("e.g. Police Case File, AK-47, Medical Report");

        TextField byField = new TextField();
        byField.setPromptText("Tendered by (e.g. Cpl. Mwangi, Dr. Omondi)");

        DatePicker dateSelect = new DatePicker(java.time.LocalDate.now());
        dateSelect.setMaxWidth(Double.MAX_VALUE);

        TextField storageField = new TextField();
        storageField.setPromptText("Storage location (e.g. Exhibit Store Cabinet B)");

        box.getChildren().addAll(
            new Label("Party Tendered By:"), partySelect,
            new Label("Description:"), descField,
            new Label("Tendered By Name:"), byField,
            new Label("Tendered Date:"), dateSelect,
            new Label("Storage Location:"), storageField
        );
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Tender Exhibit");

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                ExhibitDao exhibitDao = new ExhibitDao();
                String party = partySelect.getValue();
                
                Exhibit ex = new Exhibit();
                ex.setExhibitId(UUID.randomUUID().toString());
                ex.setCaseId(c.getCaseId());
                ex.setParty(party);
                ex.setDescription(descField.getText());
                ex.setSubmittedBy(byField.getText());
                ex.setSubmittedDate(dateSelect.getValue());
                ex.setStatus("Tendered");
                ex.setStorageLocation(storageField.getText());
                
                String exNum = exhibitDao.getNextExhibitNumber(c.getCaseId(), party);
                ex.setExhibitNumber(exNum);

                new Thread(() -> {
                    exhibitDao.insert(ex);
                    Platform.runLater(() -> {
                        Toast.showSuccess("Exhibit " + exNum + " recorded successfully.");
                        caseRepo.getById(c.getCaseId(), refreshed -> {
                            if (refreshed != null) {
                                Platform.runLater(() -> {
                                    root.getChildren().clear();
                                    populateUI(refreshed);
                                });
                            }
                        });
                    });
                }).start();
            }
        });
    }

    private VBox buildNoticesCard(CourtCase c) {
        VBox card = buildCard("Advocate Notices", Feather.MAIL, tm.accentBlue());
        VBox list = new VBox(8);
        list.setPadding(new Insets(10, 16, 14, 16));
        card.getChildren().add(list);

        new Thread(() -> {
            AdvocateNoticeDao noticeDao = new AdvocateNoticeDao();
            List<AdvocateNotice> notices = noticeDao.findByCaseId(c.getCaseId());
            Platform.runLater(() -> {
                if (notices.isEmpty()) {
                    Label empty = new Label("No notices dispatched for this case.");
                    empty.getStyleClass().add("text-muted");
                    empty.setFont(Font.font("System", 12));
                    list.getChildren().add(empty);
                } else {
                    for (AdvocateNotice an : notices) {
                        HBox row = new HBox(8);
                        row.setAlignment(Pos.CENTER_LEFT);
                        row.setPadding(new Insets(4, 0, 4, 0));

                        VBox info = new VBox(2);
                        HBox.setHgrow(info, Priority.ALWAYS);
                        
                        Label typeLbl = new Label(an.getNoticeType() + " to " + an.getAdvocateName());
                        typeLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
                        
                        Label descLbl = new Label("Sent via " + an.getDeliveryMethod() + " on " + (an.getSentDate() != null ? an.getSentDate().format(DATE_FMT) : "Draft"));
                        descLbl.setFont(Font.font("System", 10));
                        descLbl.getStyleClass().add("text-muted");
                        info.getChildren().addAll(typeLbl, descLbl);

                        Label badge = new Label(an.getStatus().toUpperCase());
                        badge.setFont(Font.font("System", FontWeight.BOLD, 9));
                        badge.setPadding(new Insets(1, 5, 1, 5));
                        
                        boolean sent = "Sent".equalsIgnoreCase(an.getStatus());
                        badge.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                            sent ? tm.badgeOpenBg() : tm.badgeTrafficBg(),
                            sent ? tm.badgeOpenText() : tm.badgeTrafficText()));

                        row.getChildren().addAll(info, badge);
                        list.getChildren().add(row);
                    }
                }

                Button addBtn = new Button("Dispatch Notice");
                FontIcon plusIcon = new FontIcon(Feather.SEND);
                plusIcon.setIconSize(11);
                addBtn.setGraphic(plusIcon);
                addBtn.setStyle(String.format("""
                    -fx-background-color: transparent;
                    -fx-text-fill: %s;
                    -fx-border-color: %s;
                    -fx-border-radius: 4;
                    -fx-background-radius: 4;
                    -fx-padding: 4 8;
                    -fx-cursor: hand;
                    -fx-font-size: 11px;
                """, tm.accentBlue(), tm.accentBlue()));
                addBtn.setOnAction(e -> openDispatchNoticeDialog(c));

                HBox btnRow = new HBox(addBtn);
                btnRow.setPadding(new Insets(8, 0, 0, 0));
                list.getChildren().add(btnRow);
            });
        }).start();

        return card;
    }

    private void openDispatchNoticeDialog(CourtCase c) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Dispatch Notice to Advocate");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Select notice type and advocate details to dispatch.");
        dialog.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(380);

        ComboBox<String> typeSelect = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(
            "Hearing Date Notice", "Compliance Order Reminder", "Summons to Witness", "Custom Notice"
        ));
        typeSelect.setValue("Hearing Date Notice");
        typeSelect.setMaxWidth(Double.MAX_VALUE);

        TextField nameField = new TextField();
        nameField.setPromptText("Advocate Full Name (e.g. Kamau Kuria)");
        
        if (c.getProsecutionCounsel() != null && !c.getProsecutionCounsel().isBlank()) {
            nameField.setText(c.getProsecutionCounsel());
        }

        TextField emailField = new TextField();
        emailField.setPromptText("Email (e.g. info@kamauadvocates.co.ke)");

        TextField phoneField = new TextField();
        phoneField.setPromptText("Phone Number (e.g. +254712345678)");

        ComboBox<String> deliverySelect = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(
            "Print", "Email", "SMS"
        ));
        deliverySelect.setValue("Email");
        deliverySelect.setMaxWidth(Double.MAX_VALUE);

        TextArea contentArea = new TextArea();
        contentArea.setPromptText("Notice content summary...");
        contentArea.setWrapText(true);
        contentArea.setPrefHeight(100);

        typeSelect.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                if (newV.contains("Hearing")) {
                    contentArea.setText("Please take notice that Case " + c.getCaseNumber() + " is scheduled for hearing on " + or(c.getHearingDates()) + ".");
                } else if (newV.contains("Compliance")) {
                    contentArea.setText("Take notice that you are required to comply with court directives in Case " + c.getCaseNumber() + " by filing responses.");
                } else {
                    contentArea.setText("Official legal notice in Case " + c.getCaseNumber() + ".");
                }
            }
        });
        typeSelect.setValue("Hearing Date Notice");

        box.getChildren().addAll(
            new Label("Notice Type:"), typeSelect,
            new Label("Advocate Name:"), nameField,
            new Label("Advocate Email:"), emailField,
            new Label("Advocate Phone:"), phoneField,
            new Label("Delivery Method:"), deliverySelect,
            new Label("Notice Content:"), contentArea
        );
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Dispatch Notice");

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                AdvocateNotice notice = new AdvocateNotice();
                notice.setNoticeId(UUID.randomUUID().toString());
                notice.setCaseId(c.getCaseId());
                notice.setAdvocateName(nameField.getText());
                notice.setAdvocateEmail(emailField.getText());
                notice.setAdvocatePhone(phoneField.getText());
                notice.setNoticeType(typeSelect.getValue());
                notice.setContent(contentArea.getText());
                notice.setDeliveryMethod(deliverySelect.getValue());
                notice.setStatus("Sent");
                notice.setSentDate(java.time.LocalDate.now());

                new Thread(() -> {
                    new AdvocateNoticeDao().insert(notice);
                    
                    if ("Email".equalsIgnoreCase(notice.getDeliveryMethod())) {
                        System.out.println("[DEMO EMAIL] Sent notice email to " + notice.getAdvocateEmail() + " content: " + notice.getContent());
                    } else if ("SMS".equalsIgnoreCase(notice.getDeliveryMethod())) {
                        System.out.println("[DEMO SMS] Sent notice SMS to " + notice.getAdvocatePhone() + " content: " + notice.getContent());
                    }
                    
                    Platform.runLater(() -> {
                        Toast.showSuccess("Notice dispatched via " + notice.getDeliveryMethod());
                        caseRepo.getById(c.getCaseId(), refreshed -> {
                            if (refreshed != null) {
                                Platform.runLater(() -> {
                                    root.getChildren().clear();
                                    populateUI(refreshed);
                                });
                            }
                        });
                    });
                }).start();
            }
        });
    }

    private VBox buildAppealTimelineCard(CourtCase c) {
        VBox card = buildCard("Appellate Lifecycle Tracker", Feather.SHIELD, tm.accentPurple());
        VBox list = new VBox(12);
        list.setPadding(new Insets(14, 16, 14, 16));
        card.getChildren().add(list);

        new Thread(() -> {
            AppealRecordDao appealDao = new AppealRecordDao();
            AppealRecord appeal = appealDao.findByCaseId(c.getCaseId());
            Platform.runLater(() -> {
                if (appeal == null) {
                    Label infoLbl = new Label("No active appeal has been registered for this case file.");
                    infoLbl.setWrapText(true);
                    infoLbl.setFont(Font.font("System", 12));
                    infoLbl.getStyleClass().add("text-muted");
                    
                    Button registerBtn = new Button("Register Appeal");
                    FontIcon bookIcon = new FontIcon(Feather.BOOK_OPEN);
                    bookIcon.setIconSize(11);
                    registerBtn.setGraphic(bookIcon);
                    registerBtn.setStyle(String.format("""
                        -fx-background-color: transparent;
                        -fx-text-fill: %s;
                        -fx-border-color: %s;
                        -fx-border-radius: 4;
                        -fx-background-radius: 4;
                        -fx-padding: 4 8;
                        -fx-cursor: hand;
                        -fx-font-size: 11px;
                    """, tm.accentPurple(), tm.accentPurple()));
                    registerBtn.setOnAction(e -> handleCreateAppealRecord(c));
                    
                    list.getChildren().addAll(infoLbl, registerBtn);
                } else {
                    VBox timeline = new VBox(4);
                    
                    String[] steps = {
                        "Judgment Delivered",
                        "Notice Filed",
                        "Records Requested by HC",
                        "Record Compiled",
                        "Sent to High Court",
                        "Returned from High Court",
                        "Appeal Determined"
                    };
                    java.time.LocalDate[] dates = {
                        appeal.getJudgmentDate(),
                        appeal.getNoticeOfAppealDate(),
                        appeal.getRecordsRequestedDate(),
                        appeal.getRecordCompiledDate(),
                        appeal.getRecordSentToHcDate(),
                        appeal.getProceedingsReturnedDate(),
                        appeal.getAppealDeterminationDate()
                    };

                    for (int i = 0; i < steps.length; i++) {
                        HBox stepRow = new HBox(8);
                        stepRow.setAlignment(Pos.CENTER_LEFT);
                        
                        FontIcon dotIcon = new FontIcon(dates[i] != null ? Feather.CHECK_CIRCLE : Feather.CIRCLE);
                        dotIcon.setIconSize(12);
                        dotIcon.setIconColor(Color.web(dates[i] != null ? tm.accentGreen() : tm.sidebarMuted()));
                        
                        Label stepLbl = new Label(steps[i]);
                        stepLbl.setFont(Font.font("System", dates[i] != null ? FontWeight.BOLD : FontWeight.NORMAL, 12));
                        if (dates[i] == null) {
                            stepLbl.getStyleClass().add("text-muted");
                        }
                        
                        Label dateLbl = new Label(dates[i] != null ? " (" + dates[i].format(DATE_FMT) + ")" : "");
                        dateLbl.setFont(Font.font("System", 10));
                        dateLbl.getStyleClass().add("text-muted");
                        
                        stepRow.getChildren().addAll(dotIcon, stepLbl, dateLbl);
                        timeline.getChildren().add(stepRow);
                    }
                    
                    Label locLbl = new Label("Current File Physical Location: " + (appeal.getCurrentFileLocation() != null ? appeal.getCurrentFileLocation() : "In Transit / Registry"));
                    locLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
                    locLbl.setPadding(new Insets(6, 0, 0, 0));
                    
                    Button editBtn = new Button("Update Appeal Stages");
                    FontIcon editIcon = new FontIcon(Feather.EDIT_2);
                    editIcon.setIconSize(11);
                    editBtn.setGraphic(editIcon);
                    editBtn.setStyle(String.format("""
                        -fx-background-color: transparent;
                        -fx-text-fill: %s;
                        -fx-border-color: %s;
                        -fx-border-radius: 4;
                        -fx-background-radius: 4;
                        -fx-padding: 4 8;
                        -fx-cursor: hand;
                        -fx-font-size: 11px;
                    """, tm.accentBlue(), tm.accentBlue()));
                    editBtn.setOnAction(e -> handleUpdateAppealRecord(c, appeal));

                    HBox actionsRow = new HBox(editBtn);
                    list.getChildren().addAll(timeline, locLbl, actionsRow);
                }
            });
        }).start();

        return card;
    }

    private void handleCreateAppealRecord(CourtCase c) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Register Appeal Record");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Create an appellate record to replace the manual register for case " + c.getCaseNumber());
        dialog.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(380);

        TextField hcNum = new TextField();
        hcNum.setPromptText("High Court Appeal Case No. (e.g. HCCA/12/2026)");

        TextField hcCourt = new TextField("Machakos High Court");
        hcCourt.setPromptText("Appellate Court Name");

        DatePicker jdDate = new DatePicker(c.getDateOfJudgment() != null ? c.getDateOfJudgment() : java.time.LocalDate.now());
        jdDate.setMaxWidth(Double.MAX_VALUE);

        DatePicker noticeDate = new DatePicker(java.time.LocalDate.now());
        noticeDate.setMaxWidth(Double.MAX_VALUE);

        box.getChildren().addAll(
            new Label("Appellate High Court:"), hcCourt,
            new Label("HC Appeal Case Number:"), hcNum,
            new Label("Lower Court Judgment Date:"), jdDate,
            new Label("Notice of Appeal Date Filed:"), noticeDate
        );
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Register Appeal");

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                AppealRecord ar = new AppealRecord();
                ar.setAppealId(UUID.randomUUID().toString());
                ar.setCaseId(c.getCaseId());
                ar.setAppealCourt(hcCourt.getText());
                ar.setAppealCaseNumber(hcNum.getText());
                ar.setJudgmentDate(jdDate.getValue());
                ar.setNoticeOfAppealDate(noticeDate.getValue());
                ar.setAppealOutcome("Pending");
                ar.setCurrentFileLocation("Registry");

                new Thread(() -> {
                    new AppealRecordDao().insert(ar);
                    caseRepo.transitionStatus(c.getCaseId(), "Appeal", "Case transitioned to Appeal: registered under " + ar.getAppealCaseNumber(), null);
                    Platform.runLater(() -> {
                        Toast.showSuccess("Appeal record created and case transitioned to Appeal stage.");
                        caseRepo.getById(c.getCaseId(), refreshed -> {
                            if (refreshed != null) {
                                Platform.runLater(() -> {
                                    root.getChildren().clear();
                                    populateUI(refreshed);
                                });
                            }
                        });
                    });
                }).start();
            }
        });
    }

    private void handleUpdateAppealRecord(CourtCase c, AppealRecord appeal) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Update Appellate Milestones");
        DialogHelper.style(dialog);
        dialog.setHeaderText("Log statutory milestone dates and file tracking for appeal " + appeal.getAppealCaseNumber());
        dialog.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox box = new VBox(8);
        box.setPadding(new Insets(16, 24, 16, 24));
        box.setPrefWidth(420);

        DatePicker jd = new DatePicker(appeal.getJudgmentDate());
        DatePicker notice = new DatePicker(appeal.getNoticeOfAppealDate());
        DatePicker requested = new DatePicker(appeal.getRecordsRequestedDate());
        DatePicker compiled = new DatePicker(appeal.getRecordCompiledDate());
        DatePicker sent = new DatePicker(appeal.getRecordSentToHcDate());
        DatePicker returned = new DatePicker(appeal.getProceedingsReturnedDate());
        DatePicker determined = new DatePicker(appeal.getAppealDeterminationDate());
        TextField loc = new TextField(appeal.getCurrentFileLocation());
        loc.setPromptText("Physical file location");

        ComboBox<String> outcomeSelect = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(
            "Pending", "Allowed", "Dismissed", "Remitted"
        ));
        outcomeSelect.setValue(appeal.getAppealOutcome());
        outcomeSelect.setMaxWidth(Double.MAX_VALUE);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        int r = 0;
        grid.add(new Label("1. Judgment Date:"), 0, r); grid.add(jd, 1, r++);
        grid.add(new Label("2. Notice Date:"), 0, r); grid.add(notice, 1, r++);
        grid.add(new Label("3. Records Requested:"), 0, r); grid.add(requested, 1, r++);
        grid.add(new Label("4. Compiled Record:"), 0, r); grid.add(compiled, 1, r++);
        grid.add(new Label("5. Sent to HC:"), 0, r); grid.add(sent, 1, r++);
        grid.add(new Label("6. Returned from HC:"), 0, r); grid.add(returned, 1, r++);
        grid.add(new Label("7. Determined Date:"), 0, r); grid.add(determined, 1, r++);

        box.getChildren().addAll(
            grid,
            new Label("Outcome:"), outcomeSelect,
            new Label("File Physical Location:"), loc
        );
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("accent");
        okBtn.setText("Save Milestone Changes");

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                appeal.setJudgmentDate(jd.getValue());
                appeal.setNoticeOfAppealDate(notice.getValue());
                appeal.setRecordsRequestedDate(requested.getValue());
                appeal.setRecordCompiledDate(compiled.getValue());
                appeal.setRecordSentToHcDate(sent.getValue());
                appeal.setProceedingsReturnedDate(returned.getValue());
                appeal.setAppealDeterminationDate(determined.getValue());
                appeal.setAppealOutcome(outcomeSelect.getValue());
                appeal.setCurrentFileLocation(loc.getText());

                new Thread(() -> {
                    new AppealRecordDao().update(appeal);
                    Platform.runLater(() -> {
                        Toast.showSuccess("Appeal milestones saved.");
                        caseRepo.getById(c.getCaseId(), refreshed -> {
                            if (refreshed != null) {
                                Platform.runLater(() -> {
                                    root.getChildren().clear();
                                    populateUI(refreshed);
                                });
                            }
                        });
                    });
                }).start();
            }
        });
    }

    private void triggerDetailStkSimulation(CaseInvoice inv, CourtCase c) {
        Dialog<Void> spinDialog = new Dialog<>();
        spinDialog.setTitle("M-Pesa STK Push Gateway");
        spinDialog.setHeaderText(null);
        spinDialog.initModality(Modality.APPLICATION_MODAL);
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

        Runnable onStart = () -> {
            statusLbl.setText("Sending STK Push request to " + inv.getPayerPhone() + "...");
            new Thread(() -> {
                try { Thread.sleep(1200); } catch (InterruptedException ignored) {}
                Platform.runLater(() -> statusLbl.setText("STK Push delivered. Awaiting customer PIN on handset..."));
            }).start();
        };

        Runnable onComplete = () -> Platform.runLater(() -> {
            spinDialog.close();
            // Refresh view
            caseRepo.getById(c.getCaseId(), refreshed -> {
                if (refreshed != null) {
                    Platform.runLater(() -> {
                        root.getChildren().clear();
                        populateUI(refreshed);
                    });
                }
            });
        });

        PaymentReconciliationService.getInstance().simulateStkPush(inv, onStart, onComplete);
        spinDialog.showAndWait();
    }

    private void openDetailElectronicReceipt(CaseInvoice inv) {
        Dialog<Void> receiptDialog = new Dialog<>();
        receiptDialog.setTitle("Judiciary Electronic Receipt");
        receiptDialog.setHeaderText(null);
        receiptDialog.initModality(Modality.APPLICATION_MODAL);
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
        addReceiptRow(detailsGrid, rowIdx++, "Payment Date", inv.getUpdatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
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

    public Parent getRoot() { return root; }
}
