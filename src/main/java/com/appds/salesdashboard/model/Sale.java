package com.appds.salesdashboard.model;

import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.util.Callback;

/**
 * One sale as the dashboard works with it: JavaFX PROPERTIES instead of plain fields,
 * so tables, bindings and listeners are told the moment a value changes.
 *
 * SaleRecord (DTO) = shape of the JSON.  Sale (model) = shape the UI needs.
 */
public class Sale {

    // Dimensions never change after creation -> read-only to the outside world
    private final ReadOnlyIntegerWrapper year;
    private final ReadOnlyIntegerWrapper qtr;
    private final ReadOnlyStringWrapper region;
    private final ReadOnlyStringWrapper vehicle;

    // The fact (measure) is editable - this is what what-if analysis changes
    private final IntegerProperty quantity;

    private final int originalQuantity;   // value as downloaded, for "edited?" and Reset
    private final boolean added;          // created by the user, not by the web service
    private final BooleanBinding edited;  // true when this row differs from the download

    public Sale(int year, int qtr, String region, String vehicle, int quantity, boolean added) {
        this.year = new ReadOnlyIntegerWrapper(this, "year", year);
        this.qtr = new ReadOnlyIntegerWrapper(this, "qtr", qtr);
        this.region = new ReadOnlyStringWrapper(this, "region", region);
        this.vehicle = new ReadOnlyStringWrapper(this, "vehicle", vehicle);
        this.quantity = new SimpleIntegerProperty(this, "quantity", quantity);
        this.originalQuantity = quantity;
        this.added = added;

        // A binding recalculates itself whenever quantity changes
        this.edited = added
                ? Bindings.createBooleanBinding(() -> true)
                : this.quantity.isNotEqualTo(originalQuantity);
    }

    /** DTO -> model, used after every download. */
    public static Sale fromRecord(SaleRecord r) {
        return new Sale(r.getYear(), r.getQtr(), r.getRegion(), r.getVehicle(), r.getQuantity(), false);
    }

    /**
     * EXTRACTOR: tells an ObservableList which properties of each element to watch.
     * Without it the list only reports add/remove; with it, editing a quantity fires an
     * "update" change, so every listener and binding on the list recalculates.
     * Only quantity can change (dimensions are read-only), so only quantity is watched.
     */
    public static Callback<Sale, Observable[]> extractor() {
        return sale -> new Observable[] { sale.quantity };
    }

    // JavaFX property naming pattern: getX() / setX() / xProperty()
    public int getYear() { return year.get(); }
    public ReadOnlyIntegerProperty yearProperty() { return year.getReadOnlyProperty(); }

    public int getQtr() { return qtr.get(); }
    public ReadOnlyIntegerProperty qtrProperty() { return qtr.getReadOnlyProperty(); }

    public String getRegion() { return region.get(); }
    public ReadOnlyStringProperty regionProperty() { return region.getReadOnlyProperty(); }

    public String getVehicle() { return vehicle.get(); }
    public ReadOnlyStringProperty vehicleProperty() { return vehicle.getReadOnlyProperty(); }

    public int getQuantity() { return quantity.get(); }
    public void setQuantity(int value) { quantity.set(value); }
    public IntegerProperty quantityProperty() { return quantity; }

    public int getOriginalQuantity() { return originalQuantity; }
    public boolean isAdded() { return added; }
    public boolean isEdited() { return edited.get(); }
    public BooleanBinding editedProperty() { return edited; }

    @Override
    public String toString() {
        return String.format("%d Q%d %s %s = %d", getYear(), getQtr(), getRegion(), getVehicle(), getQuantity());
    }
}
