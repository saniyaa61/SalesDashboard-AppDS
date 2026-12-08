package com.appds.salesdashboard.filter;

import com.appds.salesdashboard.model.Sale;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;

/**
 * The filter STATE, separate from the controls that edit it (S of SOLID).
 * Controls bind to these properties; the FilteredList binds to predicateProperty().
 *
 * Years and regions store what is HIDDEN, not what is shown, so a brand-new
 * value (e.g. a 2019 forecast row) is visible by default.
 */
public class SalesFilter {

    public static final String ALL_VEHICLES = "All vehicles";

    private final ObservableSet<Integer> hiddenYears = FXCollections.observableSet();
    private final ObservableSet<String> hiddenRegions = FXCollections.observableSet();
    private final StringProperty vehicle = new SimpleStringProperty(ALL_VEHICLES);
    private final ObjectProperty<Integer> fromQtr = new SimpleObjectProperty<>(1);   // Object type so a
    private final ObjectProperty<Integer> toQtr = new SimpleObjectProperty<>(4);     // Spinner can bind to it
    private final StringProperty searchText = new SimpleStringProperty("");

    // Recomputed whenever ANY of the dependencies changes
    private final ObjectBinding<Predicate<Sale>> predicate;
    private final ObjectBinding<Predicate<Sale>> predicateIgnoringVehicle;   // for the donut and bubble charts
    private final BooleanBinding active;

    public SalesFilter() {
        Observable[] deps = { hiddenYears, hiddenRegions, vehicle, fromQtr, toQtr, searchText };
        predicate = Bindings.createObjectBinding(() -> buildPredicate(true), deps);
        predicateIgnoringVehicle = Bindings.createObjectBinding(() -> buildPredicate(false), deps);
        active = Bindings.createBooleanBinding(() ->
                !hiddenYears.isEmpty() || !hiddenRegions.isEmpty()
                        || !ALL_VEHICLES.equals(vehicle.get())
                        || fromQtr.get() != 1 || toQtr.get() != 4
                        || !searchText.get().isBlank(), deps);
    }

    // Snapshot the current choices into one lambda; the FilteredList calls it for every row.
    // The pie chart IS the vehicle filter, so it uses the version that ignores the vehicle choice.
    private Predicate<Sale> buildPredicate(boolean applyVehicle) {
        Set<Integer> noYears = Set.copyOf(hiddenYears);
        Set<String> noRegions = Set.copyOf(hiddenRegions);
        String v = vehicle.get();
        int from = fromQtr.get();
        int to = toQtr.get();
        String q = searchText.get() == null ? "" : searchText.get().trim().toLowerCase(Locale.ROOT);

        return s -> !noYears.contains(s.getYear())
                && !noRegions.contains(s.getRegion())
                && (!applyVehicle || ALL_VEHICLES.equals(v) || v == null || v.equals(s.getVehicle()))
                && s.getQtr() >= from && s.getQtr() <= to
                && (q.isEmpty() || matchesText(s, q));
    }

    // Free-text search across every dimension, e.g. "asia", "2017", "q3", "evora"
    private static boolean matchesText(Sale s, String q) {
        return s.getRegion().toLowerCase(Locale.ROOT).contains(q)
                || s.getVehicle().toLowerCase(Locale.ROOT).contains(q)
                || String.valueOf(s.getYear()).contains(q)
                || ("q" + s.getQtr()).equals(q);
    }

    /** Back to "show everything". */
    public void reset() {
        hiddenYears.clear();
        hiddenRegions.clear();
        vehicle.set(ALL_VEHICLES);
        fromQtr.set(1);
        toQtr.set(4);
        searchText.set("");
    }

    public ObservableSet<Integer> getHiddenYears() { return hiddenYears; }
    public ObservableSet<String> getHiddenRegions() { return hiddenRegions; }
    public StringProperty vehicleProperty() { return vehicle; }
    public ObjectProperty<Integer> fromQtrProperty() { return fromQtr; }
    public ObjectProperty<Integer> toQtrProperty() { return toQtr; }
    public StringProperty searchTextProperty() { return searchText; }
    public ObjectBinding<Predicate<Sale>> predicateProperty() { return predicate; }
    public ObjectBinding<Predicate<Sale>> predicateIgnoringVehicleProperty() { return predicateIgnoringVehicle; }
    public BooleanBinding activeProperty() { return active; }
}
