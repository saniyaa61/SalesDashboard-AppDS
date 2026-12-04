package com.appds.salesdashboard.ui;

import com.appds.salesdashboard.filter.SalesFilter;
import com.appds.salesdashboard.filter.WhatIfScenario;
import java.util.ArrayList;
import java.util.List;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * The left-hand panel. Every control is created in code from the data's
 * distinct values (run-time generated controls), then BOUND to SalesFilter /
 * WhatIfScenario. The panel holds no filter state of its own.
 */
public class FilterPanel extends VBox {

    private final SalesFilter filter;
    private final WhatIfScenario whatIf;

    private List<Integer> years = List.of();
    private List<String> regions = List.of();
    private List<String> vehicles = List.of();
    private ChangeListener<WhatIfScenario.Scope> scopeSync;

    public FilterPanel(SalesFilter filter, WhatIfScenario whatIf) {
        this.filter = filter;
        this.whatIf = whatIf;
        setSpacing(0);                        // spacing comes from the gap() regions between groups
        getChildren().add(new Label("Loading filters…"));
    }

    /** Called whenever the data changes; rebuilds only if the set of values changed. */
    public void updateChoices(List<Integer> years, List<String> regions, List<String> vehicles) {
        if (years.equals(this.years) && regions.equals(this.regions) && vehicles.equals(this.vehicles)) {
            return;                                   // same values -> keep the existing controls
        }
        this.years = years;
        this.regions = regions;
        this.vehicles = vehicles;
        rebuild();
    }

    private void rebuild() {
        List<Node> nodes = new ArrayList<>();

        // Each label sits with its control in a group; equal stretchy gaps go BETWEEN groups,
        // so the panel fills the full height of the window with even spacing
        nodes.add(heading("Filters"));
        nodes.add(gap());
        nodes.add(group(subheading("Years"), yearCheckBoxes()));
        nodes.add(gap());
        nodes.add(group(subheading("Regions"), regionToggles()));
        nodes.add(gap());
        nodes.add(group(subheading("Vehicle"), vehicleCombo()));
        nodes.add(gap());
        nodes.add(group(subheading("Quarters"), quarterRange()));
        nodes.add(gap());
        nodes.add(resetFiltersButton());

        nodes.add(gap());
        nodes.add(new Separator());
        nodes.add(gap());

        nodes.add(heading("What-if"));
        nodes.add(gap());
        nodes.add(group(growthControls().toArray(Node[]::new)));
        nodes.add(gap());
        nodes.add(group(subheading("Apply growth to"), scopeControls()));
        nodes.add(gap());
        nodes.add(clearWhatIfButton());

        getChildren().setAll(nodes);
    }

    private static VBox group(Node... children) {
        VBox box = new VBox(8, children);
        return box;
    }

    // A gap that grows with the window: at least 12 px, at most 32 px
    private static Region gap() {
        Region gap = new Region();
        gap.setMinHeight(12);
        gap.setPrefHeight(12);
        gap.setMaxHeight(32);
        VBox.setVgrow(gap, Priority.ALWAYS);
        return gap;
    }

    // --- Filters ----------------------------------------------------------

    // CheckBox per year: ticked = shown. Changing it edits the hidden-years SET.
    private Node yearCheckBoxes() {
        FlowPane pane = flow();
        for (Integer year : years) {
            CheckBox box = new CheckBox(String.valueOf(year));
            box.setSelected(!filter.getHiddenYears().contains(year));
            box.selectedProperty().addListener((obs, was, isOn) -> {
                if (isOn) filter.getHiddenYears().remove(year);
                else filter.getHiddenYears().add(year);
            });
            pane.getChildren().add(box);
        }
        return pane;
    }

    // ToggleButton "chips" per region: pressed = shown. No ToggleGroup, so several can be on.
    private Node regionToggles() {
        FlowPane pane = flow();
        for (String region : regions) {
            ToggleButton chip = new ToggleButton(region);
            chip.getStyleClass().add("chip");
            chip.setSelected(!filter.getHiddenRegions().contains(region));
            chip.selectedProperty().addListener((obs, was, isOn) -> {
                if (isOn) filter.getHiddenRegions().remove(region);
                else filter.getHiddenRegions().add(region);
            });
            pane.getChildren().add(chip);
        }
        return pane;
    }

    // ComboBox: "All vehicles" + one entry per vehicle, two-way bound to the filter
    private Node vehicleCombo() {
        ComboBox<String> combo = new ComboBox<>();
        combo.getItems().add(SalesFilter.ALL_VEHICLES);
        combo.getItems().addAll(vehicles);
        combo.setMaxWidth(Double.MAX_VALUE);
        combo.valueProperty().bindBidirectional(filter.vehicleProperty());
        return combo;
    }

    // Two Spinners whose limits are BOUND to each other: "from" can never pass "to"
    private Node quarterRange() {
        SpinnerValueFactory.IntegerSpinnerValueFactory fromFactory =
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 4, filter.fromQtrProperty().get());
        SpinnerValueFactory.IntegerSpinnerValueFactory toFactory =
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 4, filter.toQtrProperty().get());

        fromFactory.valueProperty().bindBidirectional(filter.fromQtrProperty());
        toFactory.valueProperty().bindBidirectional(filter.toQtrProperty());
        fromFactory.maxProperty().bind(filter.toQtrProperty());     // from ≤ to
        toFactory.minProperty().bind(filter.fromQtrProperty());     // to ≥ from

        Spinner<Integer> from = new Spinner<>(fromFactory);
        Spinner<Integer> to = new Spinner<>(toFactory);
        from.setPrefWidth(76);
        to.setPrefWidth(76);

        Label q = new Label("Q");
        Label toQ = new Label("to  Q");
        q.setMinWidth(Region.USE_PREF_SIZE);              // labels keep their text; the spinners shrink
        toQ.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(8, q, from, toQ, to);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private Node resetFiltersButton() {
        Button reset = new Button("Reset filters");
        reset.setMaxWidth(Double.MAX_VALUE);
        reset.disableProperty().bind(filter.activeProperty().not());   // nothing to reset -> disabled
        reset.setOnAction(e -> {
            filter.reset();
            rebuild();   // CheckBoxes / chips aren't bound to the sets, so redraw them ticked
        });
        return reset;
    }

    // --- What-if ----------------------------------------------------------

    // Slider and Spinner both two-way bound to ONE property, so they always agree
    private List<Node> growthControls() {
        Slider slider = new Slider(-50, 100, whatIf.growthPercentProperty().get());
        slider.setShowTickMarks(true);
        slider.setShowTickLabels(true);
        slider.setMajorTickUnit(25);
        slider.setMinorTickCount(4);          // a minor tick every 5%
        slider.setSnapToTicks(true);
        slider.setBlockIncrement(5);
        slider.valueProperty().bindBidirectional(whatIf.growthPercentProperty());
        slider.setTooltip(new Tooltip("Drag to project sales growth (or decline)"));

        SpinnerValueFactory.DoubleSpinnerValueFactory factory =
                new SpinnerValueFactory.DoubleSpinnerValueFactory(-50, 100, whatIf.growthPercentProperty().get(), 5);
        factory.setConverter(safePercent(factory));
        factory.valueProperty().bindBidirectional(whatIf.growthAsObjectProperty());
        Spinner<Double> spinner = new Spinner<>(factory);
        spinner.setEditable(true);
        spinner.setPrefWidth(84);

        // The label and the spinner share one row, so the panel fits a laptop screen without scrolling
        Label label = subheading("Sales growth");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Label percent = new Label("%");
        percent.setMinWidth(Region.USE_PREF_SIZE);
        HBox spinnerRow = new HBox(6, label, gap, spinner, percent);
        spinnerRow.setAlignment(Pos.CENTER_LEFT);
        return List.of(spinnerRow, slider);
    }

    // RadioButtons in a ToggleGroup (only one can be on); the vehicle ComboBox
    // is only enabled when "One vehicle" is chosen - a control active by context
    private Node scopeControls() {
        ToggleGroup group = new ToggleGroup();
        RadioButton all = new RadioButton("All vehicles");
        RadioButton one = new RadioButton("One vehicle:");
        all.setToggleGroup(group);
        one.setToggleGroup(group);
        all.setUserData(WhatIfScenario.Scope.ALL_VEHICLES);
        one.setUserData(WhatIfScenario.Scope.ONE_VEHICLE);
        (whatIf.scopeProperty().get() == WhatIfScenario.Scope.ONE_VEHICLE ? one : all).setSelected(true);

        // radio -> scenario, and scenario -> radio (e.g. when Clear what-if resets it)
        group.selectedToggleProperty().addListener((obs, was, now) -> {
            if (now != null) whatIf.scopeProperty().set((WhatIfScenario.Scope) now.getUserData());
        });
        // Remove the listener from the previous rebuild, or old radios would stay attached (a leak)
        if (scopeSync != null) {
            whatIf.scopeProperty().removeListener(scopeSync);
        }
        scopeSync = (obs, was, now) -> (now == WhatIfScenario.Scope.ONE_VEHICLE ? one : all).setSelected(true);
        whatIf.scopeProperty().addListener(scopeSync);

        ComboBox<String> target = new ComboBox<>();
        target.getItems().addAll(vehicles);
        if (whatIf.targetVehicleProperty().get() == null && !vehicles.isEmpty()) {
            whatIf.targetVehicleProperty().set(vehicles.get(0));
        }
        target.valueProperty().bindBidirectional(whatIf.targetVehicleProperty());
        target.disableProperty().bind(one.selectedProperty().not());
        target.setMaxWidth(Double.MAX_VALUE);

        HBox oneRow = new HBox(8, one, target);
        oneRow.setAlignment(Pos.CENTER_LEFT);
        return new VBox(6, all, oneRow);
    }

    private Node clearWhatIfButton() {
        Button clear = new Button("Clear what-if");
        clear.setMaxWidth(Double.MAX_VALUE);
        clear.disableProperty().bind(whatIf.activeProperty().not());
        clear.setOnAction(e -> whatIf.reset());
        return clear;
    }

    // --- Helpers -----------------------------------------------------------

    private static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("section-title");
        return label;
    }

    private static Label subheading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("filter-label");
        return label;
    }

    private static FlowPane flow() {
        FlowPane pane = new FlowPane(8, 8);
        pane.setPrefWrapLength(220);
        return pane;
    }

    // Typed text that isn't a number keeps the previous value instead of throwing
    private static StringConverter<Double> safePercent(SpinnerValueFactory<Double> factory) {
        return new StringConverter<>() {
            @Override public String toString(Double value) {
                return value == null ? "" : String.format("%.0f", value);
            }
            @Override public Double fromString(String text) {
                try {
                    return Double.valueOf(text.trim().replace("%", ""));
                } catch (NumberFormatException | NullPointerException e) {
                    return factory.getValue();
                }
            }
        };
    }
}
