package com.appds.salesdashboard.ui;

import com.appds.salesdashboard.analytics.SalesAnalytics;
import com.appds.salesdashboard.concurrent.LoadSalesService;
import com.appds.salesdashboard.data.LoadResult;
import com.appds.salesdashboard.data.OutageSimulatorSource;
import com.appds.salesdashboard.data.SalesCache;
import com.appds.salesdashboard.data.SalesRepository;
import com.appds.salesdashboard.data.WebSalesSource;
import com.appds.salesdashboard.filter.SalesFilter;
import com.appds.salesdashboard.filter.WhatIfScenario;
import com.appds.salesdashboard.model.Sale;
import com.appds.salesdashboard.model.SaleRecord;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.IntegerBinding;
import javafx.beans.binding.StringBinding;
import java.util.Comparator;
import javafx.scene.Node;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ChangeListener;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.TilePane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * Controller for dashboard.fxml: the "imperative" Java half of the UI.
 * Fields marked @FXML are injected by FXMLLoader using matching fx:id values.
 */
public class DashboardController {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DAY_TIME =
            DateTimeFormatter.ofPattern("d MMM HH:mm").withZone(ZoneId.systemDefault());
    private static final PseudoClass EDITED = PseudoClass.getPseudoClass("edited");

    // Header + status bar
    @FXML private Label statusLabel;
    @FXML private Label sourceBadge;
    @FXML private Button refreshButton;
    @FXML private Button cancelButton;
    @FXML private MenuButton testMenu;
    @FXML private CheckMenuItem slowNetworkItem;
    @FXML private CheckMenuItem offlineItem;
    @FXML private ProgressIndicator loadingIndicator;

    // Layout pieces moved around by AdaptiveLayout (Milestone 6b)
    @FXML private BorderPane rootPane;
    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label courseLabel;
    @FXML private ToggleButton phoneToggle;
    @FXML private ScrollPane filterScroll;
    @FXML private VBox desktopCenter;
    @FXML private TilePane kpiRow;
    @FXML private TabPane mainTabs;
    @FXML private GridPane dashboardGrid;
    @FXML private VBox bubbleCard;
    @FXML private VBox barCard;
    @FXML private VBox lineCard;
    @FXML private VBox pieCard;
    @FXML private VBox pivotCard;
    @FXML private Tab recordsTab;
    @FXML private VBox recordsCard;
    @FXML private HBox statusBar;

    // Filter panel host (Milestone 5)
    @FXML private VBox filterHost;

    // KPI tiles (Milestone 6)
    @FXML private Label totalUnitsLabel;
    @FXML private Label rowsLabel;
    @FXML private Label yoyLabel;
    @FXML private Label yoyCaption;
    @FXML private Label topRegionLabel;
    @FXML private Label topRegionCaption;
    @FXML private Label topVehicleLabel;
    @FXML private Label topVehicleCaption;
    @FXML private Label whatIfLabel;
    @FXML private Label whatIfCaption;

    // Dashboard tab (Milestone 6)
    @FXML private StackedBarChart<String, Number> barChart;
    @FXML private AreaChart<String, Number> lineChart;     // quarterly trend (area + dashed what-if)
    @FXML private DonutChart pieChart;                     // vehicle mix
    @FXML private VBox vehicleList;
    @FXML private RoundBubbleChart bubbleChart;            // growth bubbles (bonus chart)
    @FXML private Label bubbleNote;
    @FXML private Label bubbleHint;
    @FXML private TableView<ChartPresenter.PivotRow> pivotTable;
    @FXML private ToggleGroup stackGroup;
    @FXML private ToggleButton stackVehicleButton;

    // Records card
    @FXML private TableView<Sale> salesTable;
    @FXML private TableColumn<Sale, Integer> quantityColumn;
    @FXML private TableColumn<Sale, Integer> projectedColumn;
    @FXML private TextField searchField;
    @FXML private Button addButton;
    @FXML private Button deleteButton;
    @FXML private Button resetButton;
    @FXML private Label changeLabel;

    // Object graph built in ONE place: web source -> outage switch -> repository (+cache) -> service
    private final OutageSimulatorSource outage = new OutageSimulatorSource(new WebSalesSource());
    private final SalesRepository repository = new SalesRepository(outage, new SalesCache());
    private final LoadSalesService loadService = new LoadSalesService(repository);

    // --- The collections pipeline: sales -> filtered -> sorted -> table ---
    // The extractor makes the list fire "update" changes when a Sale's quantity changes
    private final ObservableList<Sale> sales = FXCollections.observableArrayList(Sale.extractor());
    private final FilteredList<Sale> filtered = new FilteredList<>(sales, s -> true);
    private final SortedList<Sale> sorted = new SortedList<>(filtered);

    // Milestone 5: filter + what-if STATE (the panel's controls are bound to these)
    private final SalesFilter filter = new SalesFilter();
    private final WhatIfScenario whatIf = new WhatIfScenario();
    private FilterPanel filterPanel;

    // Milestone 6: draws charts + pivot; redraws are coalesced into one per pulse
    private ChartPresenter chartPresenter;
    private boolean redrawQueued;

    private List<SaleRecord> baseline = List.of();                    // last download, for Reset
    private final IntegerProperty deletedCount = new SimpleIntegerProperty(0);

    // Status shown when nothing is loading (last result / error)
    private final StringProperty idleStatus = new SimpleStringProperty("Ready.");

    private long startedAt;

    // Called automatically by FXMLLoader once every @FXML field is injected
    @FXML
    private void initialize() {
        bindControlsToService();
        configureServiceHandlers();
        setUpCollections();
        setUpFilters();
        setUpTable();
        bindSummary();
        setUpCharts();
        bindCrudControls();
        setUpAdaptiveLayout();
        setBadge("Connecting", "badge-none");
        loadService.start();   // first load as soon as the dashboard opens
    }

    // =====================================================================
    //  Milestone 2-3: loading
    // =====================================================================

    private void bindControlsToService() {
        // Refresh / test menu only while idle; Cancel only while running (controls active by context)
        refreshButton.disableProperty().bind(loadService.runningProperty());
        testMenu.disableProperty().bind(loadService.runningProperty());
        cancelButton.disableProperty().bind(loadService.runningProperty().not());

        // Spinner visible + showing progress only while loading
        loadingIndicator.visibleProperty().bind(loadService.runningProperty());
        loadingIndicator.managedProperty().bind(loadService.runningProperty());   // no empty gap when hidden
        loadingIndicator.progressProperty().bind(loadService.progressProperty());

        // Status bar: live task message while running, otherwise the last result
        statusLabel.textProperty().bind(
                Bindings.when(loadService.runningProperty())
                        .then(loadService.messageProperty())
                        .otherwise(idleStatus));

        // Bi-directional: ticking the menu item changes the Service, and vice versa
        slowNetworkItem.selectedProperty().bindBidirectional(loadService.simulateSlowNetworkProperty());

        // Plain listener: OutageSimulatorSource isn't a JavaFX class, so we push the value across
        offlineItem.selectedProperty().addListener((obs, was, isNow) -> outage.setOffline(isNow));
    }

    // Event handlers: always run back on the FX thread, so UI updates are safe
    private void configureServiceHandlers() {
        loadService.setOnRunning(e -> startedAt = System.currentTimeMillis());

        loadService.setOnSucceeded(e -> showResult(loadService.getValue()));

        loadService.setOnFailed(e -> {
            Throwable error = loadService.getException();
            idleStatus.set("Load failed: " + SalesRepository.reason(error).replace('\n', ' '));
            if (sales.isEmpty()) {
                setBadge("No data", "badge-error");   // otherwise keep showing the last good data
            }
            showError("Could not load sales data", error);
        });

        loadService.setOnCancelled(e -> idleStatus.set("Load cancelled at " + TIME.format(Instant.now())));
    }

    private void showResult(LoadResult result) {
        baseline = result.records();
        replaceSales(baseline);
        int n = result.records().size();

        if (result.origin() == LoadResult.Origin.LIVE) {
            setBadge("Live", "badge-live");
            idleStatus.set(String.format("Live data · %d records at %s (%.1fs)%s",
                    n, TIME.format(result.dataTime()), elapsedSeconds(),
                    result.hasWarning() ? " · Warning: " + result.warning() : ""));
        } else {
            setBadge("Offline copy", "badge-cache");
            idleStatus.set(String.format("Offline copy · %d records saved %s (%s) · %s",
                    n, DAY_TIME.format(result.dataTime()), age(result.dataTime()), result.warning()));
        }
    }

    // DTOs from the network/cache -> property-based Sale objects (one setAll = one change event)
    private void replaceSales(List<SaleRecord> records) {
        sales.setAll(records.stream().map(Sale::fromRecord).toList());
        deletedCount.set(0);
    }

    @FXML
    private void handleRefresh() {
        if (hasChanges.get() && !confirm("Discard your edits?",
                "Refreshing replaces the table with fresh data, so your edits will be lost.")) {
            return;
        }
        loadService.restart();   // restart = reset + start a brand new Task
    }

    @FXML
    private void handleCancel() {
        loadService.cancel();    // interrupts the background thread
    }

    // =====================================================================
    //  Milestone 4: collections, bindings, CrUD
    // =====================================================================

    private void setUpCollections() {
        // All filter controls -> ONE predicate in SalesFilter -> the FilteredList (Milestone 5)
        filtered.predicateProperty().bind(filter.predicateProperty());
        searchField.textProperty().bindBidirectional(filter.searchTextProperty());

        // Clicking a column header changes the table's comparator; SortedList follows it
        sorted.comparatorProperty().bind(salesTable.comparatorProperty());
        salesTable.setItems(sorted);

        // ListChangeListener: describes WHAT changed in the source list
        sales.addListener((ListChangeListener<Sale>) change -> {
            while (change.next()) {
                if (change.wasUpdated()) {                       // only possible thanks to the extractor
                    Sale s = change.getList().get(change.getFrom());
                    changeLabel.setText("Updated " + s.getYear() + " Q" + s.getQtr() + " " + s.getRegion()
                            + " " + s.getVehicle() + ": " + s.getOriginalQuantity() + " → " + s.getQuantity());
                } else if (change.wasAdded() && change.getAddedSize() > 1) {   // setAll() after a load / reset
                    changeLabel.setText("Loaded " + change.getAddedSize() + " rows");
                } else if (change.wasAdded()) {
                    changeLabel.setText("Added " + change.getAddedSubList().get(0));
                } else if (change.wasRemoved()) {
                    changeLabel.setText("Deleted " + change.getRemoved().get(0));
                }
            }
        });
    }

    // =====================================================================
    //  Milestone 5: filtering controls + what-if
    // =====================================================================

    private void setUpFilters() {
        filterPanel = new FilterPanel(filter, whatIf);
        filterHost.getChildren().setAll(filterPanel);
        VBox.setVgrow(filterPanel, javafx.scene.layout.Priority.ALWAYS);   // the panel fills the card's full height
        filterPanel.disableProperty().bind(loadService.runningProperty());

        // Rebuild the controls when the data brings new values (e.g. a 2019 forecast row)
        sales.addListener((ListChangeListener<Sale>) change -> filterPanel.updateChoices(
                SalesAnalytics.distinct(sales, Sale::getYear),
                SalesAnalytics.distinct(sales, Sale::getRegion),
                SalesAnalytics.distinct(sales, Sale::getVehicle)));
    }

    private void setUpTable() {
        // Projected column: only visible while a what-if is active.
        // Each cell is a binding on that row's quantity AND the scenario, so both update it.
        projectedColumn.visibleProperty().bind(whatIf.activeProperty());
        projectedColumn.setCellValueFactory(cell -> {
            Sale sale = cell.getValue();
            List<javafx.beans.Observable> deps = new ArrayList<>(List.of(whatIf.dependencies()));
            deps.add(sale.quantityProperty());
            return Bindings.createObjectBinding(() -> whatIf.project(sale),
                    deps.toArray(javafx.beans.Observable[]::new));
        });

        // Quantity is editable: double-click, type, Enter. The converter rejects non-numbers.
        quantityColumn.setCellFactory(TextFieldTableCell.forTableColumn(SAFE_INTEGER));
        quantityColumn.setOnEditCommit(edit -> {
            Integer value = edit.getNewValue();
            if (value == null || value < 0) {
                idleStatus.set("Quantity must be a whole number of 0 or more - edit ignored.");
                salesTable.refresh();                  // redraw the old value
                return;
            }
            edit.getRowValue().setQuantity(value);     // property change -> extractor -> everything updates
        });

        // Row factory: highlight rows that differ from the download, using a CSS pseudo-class
        salesTable.setRowFactory(table -> new TableRow<>() {
            private final ChangeListener<Boolean> onEdited = (obs, was, isNow) -> pseudoClassStateChanged(EDITED, isNow);

            @Override
            protected void updateItem(Sale sale, boolean empty) {
                if (getItem() != null) {
                    getItem().editedProperty().removeListener(onEdited);   // rows are recycled: detach old item
                }
                super.updateItem(sale, empty);
                boolean edited = !empty && sale != null && sale.isEdited();
                pseudoClassStateChanged(EDITED, edited);
                if (!empty && sale != null) {
                    sale.editedProperty().addListener(onEdited);
                }
            }
        });
    }

    // Integer converter that returns null (instead of crashing) when the text isn't a number
    private static final StringConverter<Integer> SAFE_INTEGER = new StringConverter<>() {
        @Override public String toString(Integer value) {
            return value == null ? "" : value.toString();
        }
        @Override public Integer fromString(String text) {
            try {
                return Integer.valueOf(text.trim());
            } catch (NumberFormatException | NullPointerException e) {
                return null;
            }
        }
    };

    // =====================================================================
    //  Milestone 6: KPI tiles, charts, pivot
    // =====================================================================

    private static final PseudoClass DOWN = PseudoClass.getPseudoClass("down");

    private void bindSummary() {
        // Custom bindings: each lambda re-runs whenever 'filtered' changes
        // (including quantity edits, because of the extractor)
        totalUnitsLabel.textProperty().bind(Bindings.createStringBinding(
                () -> String.format("%,d", SalesAnalytics.total(filtered)), filtered));
        rowsLabel.textProperty().bind(Bindings.createStringBinding(
                () -> filtered.size() == sales.size()
                        ? sales.size() + " rows"
                        : filtered.size() + " of " + sales.size() + " rows",
                filtered, sales));

        // Year on year: an arrow AND a sign, so the meaning never depends on colour alone
        yoyLabel.textProperty().bind(Bindings.createStringBinding(() -> SalesAnalytics.yearOnYear(filtered)
                .map(y -> String.format("%s %.1f%%", y.percent() >= 0 ? "▲" : "▼", Math.abs(y.percent())))
                .orElse("–"), filtered));
        yoyCaption.textProperty().bind(Bindings.createStringBinding(() -> SalesAnalytics.yearOnYear(filtered)
                .map(y -> String.format("%d vs %d", y.year(), y.previousYear()))
                .orElse("Needs 2 years"), filtered));
        yoyLabel.textProperty().addListener((obs, was, now) -> yoyLabel.pseudoClassStateChanged(DOWN, now.startsWith("▼")));

        bindTopTile(topRegionLabel, topRegionCaption, Sale::getRegion);
        bindTopTile(topVehicleLabel, topVehicleCaption, Sale::getVehicle);

        // What-if tile: depends on the visible rows AND the scenario's properties
        List<javafx.beans.Observable> deps = new ArrayList<>(List.of(whatIf.dependencies()));
        deps.add(filtered);
        javafx.beans.Observable[] whatIfDeps = deps.toArray(javafx.beans.Observable[]::new);
        whatIfLabel.textProperty().bind(Bindings.createStringBinding(() -> whatIf.activeProperty().get()
                ? String.format("%,d", whatIf.projectedTotal(filtered))
                : "Off", whatIfDeps));
        whatIfCaption.textProperty().bind(Bindings.createStringBinding(() -> {
            if (!whatIf.activeProperty().get()) {
                return "Use the slider";
            }
            int diff = whatIf.projectedTotal(filtered) - SalesAnalytics.total(filtered);
            String scope = whatIf.scopeProperty().get() == WhatIfScenario.Scope.ONE_VEHICLE
                    ? whatIf.targetVehicleProperty().get() : "all";
            return String.format("%+,d · %s", diff, scope);
        }, whatIfDeps));
    }

    // "Top X" tile: the biggest group and its share of the visible total
    private void bindTopTile(Label value, Label caption, java.util.function.Function<Sale, String> key) {
        value.textProperty().bind(Bindings.createStringBinding(() ->
                SalesAnalytics.top(SalesAnalytics.totalsBy(filtered, key)).map(Map.Entry::getKey).orElse("–"), filtered));
        caption.textProperty().bind(Bindings.createStringBinding(() -> {
            int total = SalesAnalytics.total(filtered);
            return SalesAnalytics.top(SalesAnalytics.totalsBy(filtered, key))
                    .map(e -> String.format("%,d · %.0f%%", e.getValue(), total == 0 ? 0.0 : 100.0 * e.getValue() / total))
                    .orElse("");
        }, filtered));
    }

    private void setUpCharts() {
        // Clicking a donut slice, a vehicle row or a bubble sets (or clears) the vehicle filter -
        // the ComboBox follows via its binding
        chartPresenter = new ChartPresenter(barChart, lineChart, pieChart, vehicleList,
                bubbleChart, bubbleNote, bubbleHint, pivotTable, vehicle ->
                filter.vehicleProperty().set(vehicle.equals(filter.vehicleProperty().get())
                        ? SalesFilter.ALL_VEHICLES : vehicle));
        bindPeriodStamps();

        // Keep exactly one "Split by" toggle selected (clicking the active one would deselect it)
        stackGroup.selectedToggleProperty().addListener((obs, was, now) -> {
            if (now == null) {
                was.setSelected(true);
            } else {
                requestRedraw();
            }
        });

        // Redraw whenever anything the charts depend on changes
        filtered.addListener((ListChangeListener<Sale>) c -> requestRedraw());   // filters, edits, add, delete
        sales.addListener((ListChangeListener<Sale>) c -> requestRedraw());      // the pie also sees vehicle-hidden rows
        filter.vehicleProperty().addListener((obs, was, now) -> requestRedraw()); // pie highlight
        whatIf.growthPercentProperty().addListener((obs, was, now) -> requestRedraw());
        whatIf.scopeProperty().addListener((obs, was, now) -> requestRedraw());
        whatIf.targetVehicleProperty().addListener((obs, was, now) -> requestRedraw());
    }

    // The period the visible rows cover, e.g. "2016 Q1 – 2018 Q4" (a field, so it lives as long as the controller)
    private StringBinding periodText;

    // Design signature: every card carries a small stamp of the period its numbers cover.
    // One binding feeds them all, so a filter changes every stamp at once.
    private void bindPeriodStamps() {
        Comparator<Sale> byPeriod = Comparator.comparingInt(Sale::getYear).thenComparingInt(Sale::getQtr);
        periodText = Bindings.createStringBinding(() -> {
            Optional<Sale> first = filtered.stream().min(byPeriod);
            Optional<Sale> last = filtered.stream().max(byPeriod);
            return first.isEmpty() ? "No data"
                    : SalesAnalytics.period(first.get()) + " – " + SalesAnalytics.period(last.get());
        }, filtered);
        for (Node stamp : dashboardGrid.lookupAll(".stamp")) {    // finds the cards' stamp labels by CSS class
            ((Label) stamp).textProperty().bind(periodText);
        }
        subtitleLabel.textProperty().bind(Bindings.createStringBinding(() -> "Units sold · " + periodText.get()
                + " · " + count(SalesAnalytics.distinct(filtered, Sale::getRegion).size(), "region")
                + " · " + count(SalesAnalytics.distinct(filtered, Sale::getVehicle).size(), "vehicle"),
                periodText, filtered));
    }

    private static String count(int n, String noun) {      // "1 vehicle", "3 vehicles"
        return n + " " + noun + (n == 1 ? "" : "s");
    }

    // =====================================================================
    //  Milestone 6b: mobile-style adaptive layout
    // =====================================================================

    private void setUpAdaptiveLayout() {
        AdaptiveLayout layout = new AdaptiveLayout(rootPane, filterScroll, desktopCenter, kpiRow, mainTabs,
                dashboardGrid, List.of(bubbleCard, pieCard, lineCard, barCard, pivotCard),
                recordsTab, recordsCard, statusBar);
        layout.desktopOnly(subtitleLabel, testMenu, courseLabel);   // too wide for a phone screen
        refreshButton.setGraphic(Icons.of(Icons.REFRESH));           // line icons; text hidden on a phone
        cancelButton.setGraphic(Icons.of(Icons.CLOSE));
        layout.shortTextWhenCompact(refreshButton, "");
        layout.shortTextWhenCompact(cancelButton, "");
        layout.attachPhoneToggle(phoneToggle);
        phoneToggle.textProperty().bind(Bindings.createStringBinding(() -> {
            String word = phoneToggle.isSelected() ? "Desktop" : "Phone";
            return layout.compactProperty().get() ? word : word + " view";
        }, phoneToggle.selectedProperty(), layout.compactProperty()));


        // Shorter table headers on a phone, so none is cut down to "Quan…"
        salesTable.getColumns().get(1).textProperty().bind(
                Bindings.when(layout.compactProperty()).then("Qtr").otherwise("Quarter"));
        quantityColumn.textProperty().bind(
                Bindings.when(layout.compactProperty()).then("Qty ✎").otherwise("Quantity ✎"));
    }

    // One user action can fire several of the listeners above; Platform.runLater
    // collapses them into a single redraw on the next pulse instead of 3-4 redraws.
    private void requestRedraw() {
        if (!redrawQueued) {
            redrawQueued = true;
            Platform.runLater(() -> {
                redrawQueued = false;
                List<Sale> pieRows = sales.stream().filter(filter.predicateIgnoringVehicleProperty().get()).toList();
                ChartPresenter.StackBy stackBy = stackGroup.getSelectedToggle() == stackVehicleButton
                        ? ChartPresenter.StackBy.VEHICLE : ChartPresenter.StackBy.REGION;
                chartPresenter.update(sales, filtered, pieRows, stackBy, whatIf, filter.vehicleProperty().get());
            });
        }
    }
    // Edited rows counted live; together with deletions this says "is there anything to reset?"
    private IntegerBinding editedCount;
    private BooleanBinding hasChanges;

    private void bindCrudControls() {
        editedCount = Bindings.createIntegerBinding(
                () -> (int) sales.stream().filter(Sale::isEdited).count(), sales);
        hasChanges = editedCount.greaterThan(0).or(deletedCount.greaterThan(0));

        // Controls active only in the right context
        addButton.disableProperty().bind(loadService.runningProperty().or(Bindings.isEmpty(sales)));
        deleteButton.disableProperty().bind(
                salesTable.getSelectionModel().selectedItemProperty().isNull().or(loadService.runningProperty()));
        resetButton.disableProperty().bind(hasChanges.not().or(loadService.runningProperty()));

        // Button text follows the number of changes
        resetButton.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = editedCount.get() + deletedCount.get();
            return n == 0 ? "Reset edits" : "Reset " + n + (n == 1 ? " edit" : " edits");
        }, editedCount, deletedCount));
    }

    @FXML
    private void handleAddRow() {
        List<Integer> years = new ArrayList<>(SalesAnalytics.distinct(sales, Sale::getYear));
        years.add(years.get(years.size() - 1) + 1);          // allow a forecast for next year
        AddSaleDialog dialog = new AddSaleDialog(years,
                SalesAnalytics.distinct(sales, Sale::getRegion),
                SalesAnalytics.distinct(sales, Sale::getVehicle));

        Optional<Sale> created = dialog.showAndWait();     // waits here until OK / Cancel
        created.ifPresent(sale -> {
            sales.add(sale);
            searchField.clear();                           // the search is the most likely thing hiding it
            if (filtered.contains(sale)) {
                salesTable.getSelectionModel().select(sale);
                salesTable.scrollTo(sale);
            } else {
                idleStatus.set("Row added, but your filters hide it - press Reset filters to see it.");
            }
        });
    }

    @FXML
    private void handleDeleteRow() {
        Sale selected = salesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        sales.remove(selected);                            // remove from the SOURCE; views follow
        if (!selected.isAdded()) {
            deletedCount.set(deletedCount.get() + 1);      // deleting your own added row isn't a change
        }
    }

    @FXML
    private void handleResetEdits() {
        replaceSales(baseline);
        changeLabel.setText("All edits undone - back to the downloaded data");
    }

    // =====================================================================
    //  Test modes menu (Milestone 3)
    // =====================================================================

    @FXML
    private void handleCorruptCache() {
        try {
            repository.getCache().corruptForTesting();   // tiny file, so OK on the FX thread
            idleStatus.set("Offline copy deliberately damaged. Tick 'Simulate offline', then Refresh.");
        } catch (IOException ex) {
            showError("Could not modify the offline copy", ex);
        }
    }

    @FXML
    private void handleDeleteCache() {
        try {
            boolean deleted = repository.getCache().delete();
            idleStatus.set(deleted ? "Offline copy deleted." : "There was no offline copy to delete.");
        } catch (IOException ex) {
            showError("Could not delete the offline copy", ex);
        }
    }

    @FXML
    private void handleShowCacheLocation() {
        SalesCache cache = repository.getCache();
        Alert info = new Alert(Alert.AlertType.INFORMATION);
        info.setTitle("Sales Dashboard");
        info.setHeaderText("Offline copy location");
        info.setContentText(cache.getFile() + (cache.exists() ? "" : "\n\n(not saved yet)"));
        info.show();
    }

    // =====================================================================
    //  Small helpers
    // =====================================================================

    private void setBadge(String text, String styleClass) {
        sourceBadge.setText("● " + text);
        sourceBadge.getStyleClass().removeAll("badge-live", "badge-cache", "badge-error", "badge-none");
        sourceBadge.getStyleClass().add(styleClass);
    }

    private static String age(Instant then) {
        long minutes = Duration.between(then, Instant.now()).toMinutes();
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + " min ago";
        if (minutes < 48 * 60) return (minutes / 60) + " h ago";
        return (minutes / (60 * 24)) + " days ago";
    }

    private double elapsedSeconds() {
        return (System.currentTimeMillis() - startedAt) / 1000.0;
    }

    private static boolean confirm(String header, String text) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        alert.setTitle("Sales Dashboard");
        alert.setHeaderText(header);
        return alert.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    private void showError(String header, Throwable error) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Sales Dashboard");
        alert.setHeaderText(header);
        alert.setContentText(SalesRepository.reason(error) + "\n\nCheck your internet connection, then press Refresh.");
        alert.show();   // show() doesn't wait, so the dashboard keeps working behind the dialog
    }
}
