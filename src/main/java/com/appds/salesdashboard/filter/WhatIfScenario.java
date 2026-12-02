package com.appds.salesdashboard.filter;

import com.appds.salesdashboard.model.Sale;
import java.util.Collection;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * What-if analysis: "what if sales grew by X%?" - for every vehicle, or just one.
 * It never changes the real data; it projects new values on top of it.
 */
public class WhatIfScenario {

    public enum Scope { ALL_VEHICLES, ONE_VEHICLE }

    private final DoubleProperty growthPercent = new SimpleDoubleProperty(0);

    // Spinner<Double> needs an ObjectProperty<Double>. asObject() makes a two-way linked copy.
    // Kept in a FIELD: bidirectional bindings hold only weak references, so an unreferenced
    // asObject() result could be garbage-collected and the link would silently stop working.
    private final ObjectProperty<Double> growthAsObject = growthPercent.asObject();

    private final ObjectProperty<Scope> scope = new SimpleObjectProperty<>(Scope.ALL_VEHICLES);
    private final StringProperty targetVehicle = new SimpleStringProperty();

    private final BooleanBinding active = growthPercent.isNotEqualTo(0, 0.0001);

    /** Everything a projection depends on - handy for building bindings elsewhere. */
    public Observable[] dependencies() {
        return new Observable[] { growthPercent, scope, targetVehicle };
    }

    /** The quantity this sale WOULD have under the scenario. */
    public int project(Sale s) {
        boolean applies = scope.get() == Scope.ALL_VEHICLES
                || (targetVehicle.get() != null && targetVehicle.get().equals(s.getVehicle()));
        return applies ? (int) Math.round(s.getQuantity() * (1 + growthPercent.get() / 100.0)) : s.getQuantity();
    }

    public int projectedTotal(Collection<Sale> sales) {
        return sales.stream().mapToInt(this::project).sum();
    }

    public void reset() {
        growthPercent.set(0);
        scope.set(Scope.ALL_VEHICLES);
    }

    public DoubleProperty growthPercentProperty() { return growthPercent; }
    public ObjectProperty<Double> growthAsObjectProperty() { return growthAsObject; }
    public ObjectProperty<Scope> scopeProperty() { return scope; }
    public StringProperty targetVehicleProperty() { return targetVehicle; }
    public BooleanBinding activeProperty() { return active; }
}
