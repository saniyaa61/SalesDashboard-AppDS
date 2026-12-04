package com.appds.salesdashboard.ui;

import com.appds.salesdashboard.analytics.SalesAnalytics;
import com.appds.salesdashboard.analytics.SalesAnalytics.GrowthPoint;
import com.appds.salesdashboard.filter.WhatIfScenario;
import com.appds.salesdashboard.model.Sale;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

/**
 * Turns sales into the charts and the pivot table.
 * Holds no data of its own: the controller calls update(...) with the current rows.
 *
 * Colour rule: series are ALWAYS created for every region / vehicle in the full data,
 * in the same order, so a filter never repaints the survivors (JavaFX colours by position).
 * Vehicles keep the same colour in the donut, its list and the bubble chart.
 */
public class ChartPresenter {

    public enum StackBy { REGION, VEHICLE }

    /** One row of the pivot table. */
    public record PivotRow(String label, Map<Integer, Integer> byYear, int total, int projected, boolean isTotal) { }

    private static final PseudoClass TOTAL_ROW = PseudoClass.getPseudoClass("total");
    private static final double PIVOT_ROW_HEIGHT = 32;
    private static final double DIMMED = 0.3;            // opacity of vehicles that are not selected

    private final StackedBarChart<String, Number> barChart;
    private final CategoryAxis barXAxis;
    private final AreaChart<String, Number> trendChart;
    private final CategoryAxis trendXAxis;
    private final DonutChart donut;
    private final VBox vehicleList;
    private final RoundBubbleChart bubbleChart;
    private final NumberAxis bubbleXAxis;
    private final NumberAxis bubbleYAxis;
    private final Label bubbleNote;
    private final Label bubbleHint;
    private final TableView<PivotRow> pivotTable;
    private final Consumer<String> onVehicleClicked;
    private List<String> pieVehicles = List.of();   // vehicles the current slices belong to

    public ChartPresenter(StackedBarChart<String, Number> barChart, AreaChart<String, Number> trendChart,
                          DonutChart donut, VBox vehicleList,
                          RoundBubbleChart bubbleChart, Label bubbleNote, Label bubbleHint,
                          TableView<PivotRow> pivotTable, Consumer<String> onVehicleClicked) {
        this.barChart = barChart;
        this.barXAxis = (CategoryAxis) barChart.getXAxis();
        this.trendChart = trendChart;
        this.trendXAxis = (CategoryAxis) trendChart.getXAxis();
        this.donut = donut;
        this.vehicleList = vehicleList;
        this.bubbleChart = bubbleChart;
        this.bubbleXAxis = (NumberAxis) bubbleChart.getXAxis();
        this.bubbleYAxis = (NumberAxis) bubbleChart.getYAxis();
        this.bubbleNote = bubbleNote;
        this.bubbleHint = bubbleHint;
        this.pivotTable = pivotTable;
        this.onVehicleClicked = onVehicleClicked;

        // Data is replaced on every filter change; animations would make charts "bounce"
        barChart.setAnimated(false);
        trendChart.setAnimated(false);
        donut.setAnimated(false);
        bubbleChart.setAnimated(false);
        barXAxis.setAutoRanging(false);    // we supply the categories ourselves, in order
        trendXAxis.setAutoRanging(false);
        bubbleXAxis.setAutoRanging(false); // ranges are worked out in updateBubbleChart
        bubbleYAxis.setAutoRanging(false);
        bubbleXAxis.setTickLabelFormatter(new NumberAxis.DefaultFormatter(bubbleXAxis, null, "%"));
        bubbleYAxis.setTickLabelFormatter(new StringConverter<>() {      // +20%, 0%, -20%
            @Override public String toString(Number n) {
                return n.doubleValue() == 0 ? "0%" : String.format("%+.0f%%", n.doubleValue());
            }
            @Override public Number fromString(String s) {
                return null;                                              // never typed in
            }
        });

        // Bold "Total" row in the pivot table; fixed row height so the table can fit its rows
        pivotTable.setFixedCellSize(PIVOT_ROW_HEIGHT);
        pivotTable.setRowFactory(t -> new TableRow<>() {
            @Override protected void updateItem(PivotRow row, boolean empty) {
                super.updateItem(row, empty);
                pseudoClassStateChanged(TOTAL_ROW, !empty && row != null && row.isTotal());
            }
        });
    }

    /**
     * @param all      every row (fixes the series list + colours)
     * @param visible  rows passing all filters
     * @param pieRows  rows passing all filters EXCEPT the vehicle one (the donut and bubbles ARE the vehicle filter)
     */
    public void update(List<Sale> all, List<Sale> visible, List<Sale> pieRows, StackBy stackBy,
                       WhatIfScenario whatIf, String selectedVehicle) {
        Function<Sale, String> stackKey = stackBy == StackBy.REGION ? Sale::getRegion : Sale::getVehicle;
        String stackName = stackBy == StackBy.REGION ? "Region" : "Vehicle";

        updateBarChart(all, visible, stackKey);
        updateTrendChart(visible, whatIf);
        updateDonut(all, pieRows, selectedVehicle);
        updateBubbleChart(all, pieRows, whatIf, selectedVehicle);
        updatePivot(visible, stackKey, stackName, whatIf);
    }

    // --- Stacked bar: units per year, split by region or vehicle ----------------

    private void updateBarChart(List<Sale> all, List<Sale> visible, Function<Sale, String> stackKey) {
        List<String> stacks = SalesAnalytics.distinct(all, stackKey);         // ALL values -> stable colours
        List<Integer> years = SalesAnalytics.distinct(visible, Sale::getYear);
        Map<String, Map<Integer, Integer>> pivot = SalesAnalytics.pivot(visible, stackKey, Sale::getYear);
        Map<Integer, Integer> yearTotals = SalesAnalytics.totalsBy(visible, Sale::getYear);

        List<XYChart.Series<String, Number>> seriesList = new ArrayList<>();
        for (String stack : stacks) {
            XYChart.Series<String, Number> series = new XYChart.Series<>();
            series.setName(stack);
            for (Integer year : years) {
                int units = pivot.getOrDefault(stack, Map.of()).getOrDefault(year, 0);
                series.getData().add(new XYChart.Data<>(String.valueOf(year), units));
            }
            seriesList.add(series);
        }

        barChart.getData().clear();
        barXAxis.setCategories(FXCollections.observableArrayList(years.stream().map(String::valueOf).toList()));
        barChart.getData().setAll(seriesList);

        // Tooltips need the bar's Node, which only exists once the data is in the chart
        for (XYChart.Series<String, Number> series : seriesList) {
            for (XYChart.Data<String, Number> d : series.getData()) {
                int units = d.getYValue().intValue();
                int yearTotal = yearTotals.getOrDefault(Integer.valueOf(d.getXValue()), 0);
                tooltip(d.getNode(), String.format("%s · %s%n%,d units (%.0f%% of %s)", series.getName(), d.getXValue(),
                        units, yearTotal == 0 ? 0.0 : 100.0 * units / yearTotal, d.getXValue()));
            }
        }
    }

    // --- Area: quarterly trend, actual vs what-if -------------------------------

    private void updateTrendChart(List<Sale> visible, WhatIfScenario whatIf) {
        List<String> periods = SalesAnalytics.distinct(visible, SalesAnalytics::period);
        Map<String, Integer> actual = SalesAnalytics.totalsBy(visible, SalesAnalytics::period);
        Map<String, Integer> projected = SalesAnalytics.sumBy(visible, SalesAnalytics::period, whatIf::project);
        boolean whatIfOn = whatIf.activeProperty().get();

        XYChart.Series<String, Number> actualSeries = new XYChart.Series<>();
        actualSeries.setName("Actual");
        // Always present (2nd series, dashed wine line in CSS) so colours never swap; empty when off
        XYChart.Series<String, Number> whatIfSeries = new XYChart.Series<>();
        whatIfSeries.setName(whatIfOn
                ? String.format("What-if %+.0f%%", whatIf.growthPercentProperty().get())
                : "What-if (off)");

        for (String p : periods) {
            actualSeries.getData().add(new XYChart.Data<>(p, actual.get(p)));
            if (whatIfOn) {
                whatIfSeries.getData().add(new XYChart.Data<>(p, projected.get(p)));
            }
        }

        trendChart.getData().clear();
        trendXAxis.setCategories(FXCollections.observableArrayList(periods));
        trendChart.getData().setAll(List.of(actualSeries, whatIfSeries));

        for (XYChart.Data<String, Number> d : actualSeries.getData()) {
            tooltip(d.getNode(), String.format("%s%nActual: %,d units", d.getXValue(), d.getYValue().intValue()));
        }
        for (XYChart.Data<String, Number> d : whatIfSeries.getData()) {
            int diff = d.getYValue().intValue() - actual.get(d.getXValue());
            tooltip(d.getNode(), String.format("%s%nWhat-if: %,d units (%+,d)", d.getXValue(), d.getYValue().intValue(), diff));
        }
    }

    // --- Donut + list: vehicle mix; clicking a slice or a row filters the dashboard ---

    private void updateDonut(List<Sale> all, List<Sale> pieRows, String selectedVehicle) {
        List<String> vehicles = SalesAnalytics.distinct(all, Sale::getVehicle);
        Map<String, Integer> byVehicle = SalesAnalytics.totalsBy(pieRows, Sale::getVehicle);
        int total = SalesAnalytics.total(pieRows);
        boolean oneSelected = selectedVehicle != null && vehicles.contains(selectedVehicle);

        // KNOWN ISSUE (JavaFX PieChart): replacing every slice with setAll() while animation is off
        // leaves the new labels un-positioned - they pile up in the top-left corner. Original code kept:
        //
        //   List<PieChart.Data> slices = new ArrayList<>();
        //   for (String v : vehicles) slices.add(new PieChart.Data(label(v), units(v)));
        //   pieChart.getData().setAll(slices);
        //
        // Work-around: update the existing slices IN PLACE; only rebuild when the vehicles change.
        // (The donut now shows its labels in the list beside it, but in-place updates are kept.)
        if (!vehicles.equals(pieVehicles)) {
            pieVehicles = vehicles;
            List<PieChart.Data> fresh = new ArrayList<>();
            vehicles.forEach(v -> fresh.add(new PieChart.Data(v, 0)));
            donut.getData().setAll(fresh);
        }

        List<Node> rows = new ArrayList<>();
        for (int i = 0; i < vehicles.size(); i++) {
            String vehicle = vehicles.get(i);
            int units = byVehicle.getOrDefault(vehicle, 0);
            double share = total == 0 ? 0 : (double) units / total;
            double opacity = oneSelected && !vehicle.equals(selectedVehicle) ? DIMMED : 1.0;
            String hint = vehicle.equals(selectedVehicle) ? "show all vehicles" : "filter to " + vehicle;

            PieChart.Data slice = donut.getData().get(i);
            slice.setPieValue(units);
            slice.setName(vehicle);
            Node node = slice.getNode();
            node.setCursor(Cursor.HAND);
            node.setOnMouseClicked(e -> onVehicleClicked.accept(vehicle));
            node.setOpacity(opacity);
            tooltip(node, String.format("%s: %,d units (%.0f%%)%nClick to %s", vehicle, units, 100 * share, hint));

            rows.add(vehicleRow(i, vehicle, units, share, opacity, hint));
        }
        vehicleList.getChildren().setAll(rows);

        if (oneSelected) {
            donut.setCentreText(String.format("%,d", byVehicle.getOrDefault(selectedVehicle, 0)), selectedVehicle);
        } else {
            donut.setCentreText(String.format("%,d", total), "units");
        }
    }

    // A legend row: colour dot, name, units, share, and a thin bar showing the share
    private Node vehicleRow(int index, String vehicle, int units, double share, double opacity, String hint) {
        Region dot = new Region();
        dot.getStyleClass().addAll("legend-dot", "series-" + index);
        Label name = new Label(vehicle);
        name.getStyleClass().add("vehicle-name");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Label unitsLabel = new Label(String.format("%,d", units));
        unitsLabel.getStyleClass().add("figure");
        Label shareLabel = new Label(String.format("%.0f%%", 100 * share));
        shareLabel.getStyleClass().addAll("figure", "muted");
        shareLabel.setMinWidth(40);
        shareLabel.setAlignment(Pos.CENTER_RIGHT);
        HBox top = new HBox(8, dot, name, gap, unitsLabel, shareLabel);
        top.setAlignment(Pos.CENTER_LEFT);

        ProgressBar bar = new ProgressBar(share);      // a thin bar: share of the visible total
        bar.getStyleClass().addAll("share-bar", "series-" + index);
        bar.setMaxWidth(Double.MAX_VALUE);

        VBox row = new VBox(6, top, bar);
        row.getStyleClass().add("vehicle-row");
        row.setOpacity(opacity);
        row.setCursor(Cursor.HAND);
        row.setOnMouseClicked(e -> onVehicleClicked.accept(vehicle));
        tooltip(row, "Click to " + hint);
        return row;
    }

    // --- Bubble: share of region (across) x growth (up) x units (size) -------------

    private void updateBubbleChart(List<Sale> all, List<Sale> pieRows, WhatIfScenario whatIf, String selectedVehicle) {
        List<String> vehicles = SalesAnalytics.distinct(all, Sale::getVehicle);
        // whatIf::project returns the plain quantity while the what-if is off
        List<GrowthPoint> points = SalesAnalytics.growthByRegionAndVehicle(pieRows, whatIf::project);
        boolean oneSelected = selectedVehicle != null && vehicles.contains(selectedVehicle);

        bubbleChart.getData().clear();
        bubbleHint.setVisible(points.isEmpty());
        if (points.isEmpty()) {
            bubbleNote.setText("Growth needs at least two years");
            return;
        }

        int year = points.get(0).year();
        int previous = points.get(0).previousYear();
        bubbleXAxis.setLabel("Share of its region, " + year);           // short: must fit a phone
        bubbleYAxis.setLabel("Growth vs " + previous);
        bubbleNote.setText("Size = units sold in " + year
                + (whatIf.activeProperty().get()
                        ? String.format(" · includes what-if %+.0f%%", whatIf.growthPercentProperty().get()) : ""));
        setRange(bubbleXAxis, points.stream().mapToDouble(GrowthPoint::sharePercent).toArray(), 0, 100);
        setRange(bubbleYAxis, points.stream().mapToDouble(GrowthPoint::growthPercent).toArray(), -100, Double.MAX_VALUE);

        // One series per vehicle (always all of them, so colours match the donut)
        List<XYChart.Series<Number, Number>> seriesList = new ArrayList<>();
        for (String vehicle : vehicles) {
            XYChart.Series<Number, Number> series = new XYChart.Series<>();
            series.setName(vehicle);
            double opacity = oneSelected && !vehicle.equals(selectedVehicle) ? DIMMED : 1.0;
            for (GrowthPoint p : points) {
                if (p.vehicle().equals(vehicle)) {
                    XYChart.Data<Number, Number> d = new XYChart.Data<>(p.sharePercent(), p.growthPercent(), p.units());
                    d.setNode(bubble(p, opacity, vehicle.equals(selectedVehicle)));   // our own node: shows the region name
                    series.getData().add(d);
                }
            }
            seriesList.add(series);
        }
        bubbleChart.getData().setAll(seriesList);
    }

    private Node bubble(GrowthPoint p, double opacity, boolean selected) {
        Label name = new Label(p.region());
        name.getStyleClass().add("bubble-label");
        name.setMinWidth(Region.USE_PREF_SIZE);  // never "Amer..."
        StackPane node = new StackPane(name);    // BubbleChart styles it (.chart-bubble) and RoundBubbleChart sizes it
        node.setOpacity(opacity);
        node.setCursor(Cursor.HAND);
        node.setOnMouseClicked(e -> onVehicleClicked.accept(p.vehicle()));
        tooltip(node, String.format("%s · %s%n%,d units in %d (%,d in %d)%nGrowth %+.1f%% · %.0f%% of %s's sales%nClick to %s",
                p.vehicle(), p.region(), p.units(), p.year(), p.previousUnits(), p.previousYear(),
                p.growthPercent(), p.sharePercent(), p.region(),
                selected ? "show all vehicles" : "filter to " + p.vehicle()));
        return node;
    }

    // Axis range with room around the bubbles, rounded to tidy tick steps
    private static void setRange(NumberAxis axis, double[] values, double floor, double ceiling) {
        double min = java.util.Arrays.stream(values).min().orElse(0);
        double max = java.util.Arrays.stream(values).max().orElse(0);
        double pad = Math.max(5, (max - min) * 0.2);
        double range = max - min + 2 * pad;
        double step = range > 120 ? 50 : range > 60 ? 20 : 10;    // about 4-6 ticks, so labels never crowd
        axis.setLowerBound(Math.max(floor, Math.floor((min - pad) / step) * step));
        axis.setUpperBound(Math.min(ceiling, Math.ceil((max + pad) / step) * step));
        axis.setTickUnit(step);
    }

    // --- Pivot table: rows x years, with totals --------------------------------

    private void updatePivot(List<Sale> visible, Function<Sale, String> rowKey, String rowName, WhatIfScenario whatIf) {
        List<Integer> years = SalesAnalytics.distinct(visible, Sale::getYear);
        Map<String, Map<Integer, Integer>> pivot = SalesAnalytics.pivot(visible, rowKey, Sale::getYear);
        Map<String, Integer> projectedByRow = SalesAnalytics.sumBy(visible, rowKey, whatIf::project);
        int grandTotal = SalesAnalytics.total(visible);
        boolean whatIfOn = whatIf.activeProperty().get();

        // Rows: one per region/vehicle, then a Total row
        List<PivotRow> rows = new ArrayList<>();
        pivot.forEach((label, byYear) -> rows.add(new PivotRow(label, byYear,
                byYear.values().stream().mapToInt(Integer::intValue).sum(), projectedByRow.get(label), false)));
        rows.add(new PivotRow("Total", SalesAnalytics.totalsBy(visible, Sale::getYear), grandTotal,
                whatIf.projectedTotal(visible), true));

        // Columns are generated at run time: one per year actually present
        List<TableColumn<PivotRow, String>> columns = new ArrayList<>();
        columns.add(column(rowName, r -> r.label(), false));
        for (Integer year : years) {
            columns.add(column(String.valueOf(year), r -> String.format("%,d", r.byYear().getOrDefault(year, 0)), true));
        }
        columns.add(column("Total", r -> String.format("%,d", r.total()), true));
        columns.add(column("Share", r -> grandTotal == 0 ? "–" : String.format("%.0f%%", 100.0 * r.total() / grandTotal), true));
        if (whatIfOn) {
            columns.add(column("What-if", r -> String.format("%,d", r.projected()), true));
        }

        pivotTable.getColumns().setAll(columns);
        pivotTable.getItems().setAll(rows);
        // Exactly as tall as its rows (+ the header), so no empty striped rows underneath
        double height = (rows.size() + 1) * PIVOT_ROW_HEIGHT + 4;
        pivotTable.setPrefHeight(height);
        pivotTable.setMinHeight(height);
        pivotTable.setMaxHeight(height);
    }

    private static TableColumn<PivotRow, String> column(String title, Function<PivotRow, String> value, boolean numeric) {
        TableColumn<PivotRow, String> col = new TableColumn<>(title);
        col.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        col.setSortable(false);          // keeps the Total row at the bottom
        col.setReorderable(false);
        if (numeric) {
            col.getStyleClass().add("numeric");   // right-aligned, tabular figures (CSS)
        }
        return col;
    }

    private static void tooltip(Node node, String text) {
        if (node != null) {
            Tooltip tip = new Tooltip(text);
            tip.setShowDelay(Duration.millis(150));
            Tooltip.install(node, tip);
        }
    }
}
