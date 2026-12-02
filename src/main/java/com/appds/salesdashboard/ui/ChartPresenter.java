package com.appds.salesdashboard.ui;

import com.appds.salesdashboard.analytics.SalesAnalytics;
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
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/**
 * Turns sales into the three charts and the pivot table.
 * Holds no data of its own: the controller calls update(...) with the current rows.
 *
 * Colour rule: series are ALWAYS created for every region / vehicle in the full data,
 * in the same order, so a filter never repaints the survivors (JavaFX colours by position).
 */
public class ChartPresenter {

    public enum StackBy { REGION, VEHICLE }

    /** One row of the pivot table. */
    public record PivotRow(String label, Map<Integer, Integer> byYear, int total, int projected, boolean isTotal) { }

    private static final PseudoClass TOTAL_ROW = PseudoClass.getPseudoClass("total");

    private final StackedBarChart<String, Number> barChart;
    private final CategoryAxis barXAxis;
    private final LineChart<String, Number> lineChart;
    private final CategoryAxis lineXAxis;
    private final PieChart pieChart;
    private final TableView<PivotRow> pivotTable;
    private final Consumer<String> onSliceClicked;
    private List<String> pieVehicles = List.of();   // vehicles the current slices belong to

    public ChartPresenter(StackedBarChart<String, Number> barChart, LineChart<String, Number> lineChart,
                          PieChart pieChart, TableView<PivotRow> pivotTable, Consumer<String> onSliceClicked) {
        this.barChart = barChart;
        this.barXAxis = (CategoryAxis) barChart.getXAxis();
        this.lineChart = lineChart;
        this.lineXAxis = (CategoryAxis) lineChart.getXAxis();
        this.pieChart = pieChart;
        this.pivotTable = pivotTable;
        this.onSliceClicked = onSliceClicked;

        // Data is replaced on every filter change; animations would make charts "bounce"
        barChart.setAnimated(false);
        lineChart.setAnimated(false);
        pieChart.setAnimated(false);
        pieChart.setLabelLineLength(8);    // short label lines leave more room for the pie itself
        barXAxis.setAutoRanging(false);    // we supply the categories ourselves, in order
        lineXAxis.setAutoRanging(false);

        // Bold "Total" row in the pivot table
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
     * @param pieRows  rows passing all filters EXCEPT the vehicle one (the pie is the vehicle filter)
     */
    public void update(List<Sale> all, List<Sale> visible, List<Sale> pieRows, StackBy stackBy,
                       WhatIfScenario whatIf, String selectedVehicle) {
        Function<Sale, String> stackKey = stackBy == StackBy.REGION ? Sale::getRegion : Sale::getVehicle;
        String stackName = stackBy == StackBy.REGION ? "Region" : "Vehicle";

        updateBarChart(all, visible, stackKey, stackName);
        updateLineChart(visible, whatIf);
        updatePieChart(all, pieRows, selectedVehicle);
        updatePivot(visible, stackKey, stackName, whatIf);
    }

    // --- Stacked bar: units per year, split by region or vehicle ----------------

    private void updateBarChart(List<Sale> all, List<Sale> visible, Function<Sale, String> stackKey, String stackName) {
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
        barChart.setTitle("Units by year and " + stackName.toLowerCase());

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

    // --- Line: quarterly trend, actual vs what-if -------------------------------

    private void updateLineChart(List<Sale> visible, WhatIfScenario whatIf) {
        List<String> periods = SalesAnalytics.distinct(visible, SalesAnalytics::period);
        Map<String, Integer> actual = SalesAnalytics.totalsBy(visible, SalesAnalytics::period);
        Map<String, Integer> projected = SalesAnalytics.sumBy(visible, SalesAnalytics::period, whatIf::project);
        boolean whatIfOn = whatIf.activeProperty().get();

        XYChart.Series<String, Number> actualSeries = new XYChart.Series<>();
        actualSeries.setName("Actual");
        // Always present (2nd colour, dashed in CSS) so colours never swap; empty when off
        XYChart.Series<String, Number> whatIfSeries = new XYChart.Series<>();
        whatIfSeries.setName(whatIfOn
                ? String.format("What-if (%+.0f%%)", whatIf.growthPercentProperty().get())
                : "What-if (off)");

        for (String p : periods) {
            actualSeries.getData().add(new XYChart.Data<>(p, actual.get(p)));
            if (whatIfOn) {
                whatIfSeries.getData().add(new XYChart.Data<>(p, projected.get(p)));
            }
        }

        lineChart.getData().clear();
        lineXAxis.setCategories(FXCollections.observableArrayList(periods));
        lineChart.getData().setAll(List.of(actualSeries, whatIfSeries));

        for (XYChart.Data<String, Number> d : actualSeries.getData()) {
            tooltip(d.getNode(), String.format("%s%nActual: %,d units", d.getXValue(), d.getYValue().intValue()));
        }
        for (XYChart.Data<String, Number> d : whatIfSeries.getData()) {
            int diff = d.getYValue().intValue() - actual.get(d.getXValue());
            tooltip(d.getNode(), String.format("%s%nWhat-if: %,d units (%+,d)", d.getXValue(), d.getYValue().intValue(), diff));
        }
    }

    // --- Pie: vehicle share; clicking a slice filters the whole dashboard ------

    private void updatePieChart(List<Sale> all, List<Sale> pieRows, String selectedVehicle) {
        List<String> vehicles = SalesAnalytics.distinct(all, Sale::getVehicle);
        Map<String, Integer> byVehicle = SalesAnalytics.totalsBy(pieRows, Sale::getVehicle);
        int total = SalesAnalytics.total(pieRows);

        // KNOWN ISSUE (JavaFX PieChart): replacing every slice with setAll() while animation is off
        // leaves the new labels un-positioned - they pile up in the top-left corner. Original code kept:
        //
        //   List<PieChart.Data> slices = new ArrayList<>();
        //   for (String v : vehicles) slices.add(new PieChart.Data(label(v), units(v)));
        //   pieChart.getData().setAll(slices);
        //
        // Work-around: update the existing slices IN PLACE; only rebuild when the vehicles change.
        boolean sameSlices = vehicles.equals(pieVehicles);
        if (!sameSlices) {
            pieVehicles = vehicles;
            List<PieChart.Data> fresh = new ArrayList<>();
            vehicles.forEach(v -> fresh.add(new PieChart.Data(v, 0)));
            pieChart.getData().setAll(fresh);
        }
        List<PieChart.Data> slices = pieChart.getData();
        for (int i = 0; i < vehicles.size(); i++) {
            int units = byVehicle.getOrDefault(vehicles.get(i), 0);
            slices.get(i).setPieValue(units);
            slices.get(i).setName(units == 0 ? "" : String.format("%s %.0f%%", vehicles.get(i),
                    total == 0 ? 0.0 : 100.0 * units / total));
        }

        boolean oneSelected = selectedVehicle != null && vehicles.contains(selectedVehicle);
        for (int i = 0; i < vehicles.size(); i++) {
            String vehicle = vehicles.get(i);
            Node slice = slices.get(i).getNode();
            int units = byVehicle.getOrDefault(vehicle, 0);
            slice.setCursor(Cursor.HAND);
            slice.setOnMouseClicked(e -> onSliceClicked.accept(vehicle));
            slice.setOpacity(oneSelected && !vehicle.equals(selectedVehicle) ? 0.3 : 1.0);   // highlight selection
            tooltip(slice, String.format("%s: %,d units%nClick to %s", vehicle, units,
                    vehicle.equals(selectedVehicle) ? "show all vehicles" : "filter to " + vehicle));
        }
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
    }

    private static TableColumn<PivotRow, String> column(String title, Function<PivotRow, String> value, boolean numeric) {
        TableColumn<PivotRow, String> col = new TableColumn<>(title);
        col.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        col.setSortable(false);          // keeps the Total row at the bottom
        col.setReorderable(false);
        if (numeric) {
            col.setStyle("-fx-alignment: CENTER-RIGHT;");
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
