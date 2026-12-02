package com.appds.salesdashboard.ui;

import com.appds.salesdashboard.model.Sale;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.GridPane;

/**
 * The "C" of CrUD: a small form that returns a new Sale (or nothing if cancelled).
 * The choices are passed in, taken from the data at run time - nothing hard-coded.
 */
public class AddSaleDialog extends Dialog<Sale> {

    public AddSaleDialog(List<Integer> years, List<String> regions, List<String> vehicles) {
        setTitle("Add a sales row");
        setHeaderText("Add a what-if row (e.g. a forecast for next year)");

        ComboBox<Integer> yearBox = new ComboBox<>();
        yearBox.getItems().addAll(years);
        ComboBox<Integer> qtrBox = new ComboBox<>();
        qtrBox.getItems().addAll(1, 2, 3, 4);
        ComboBox<String> regionBox = new ComboBox<>();
        regionBox.getItems().addAll(regions);
        ComboBox<String> vehicleBox = new ComboBox<>();
        vehicleBox.getItems().addAll(vehicles);
        Spinner<Integer> quantitySpinner = new Spinner<>(0, 10_000, 50, 5);   // min, max, start, step
        quantitySpinner.setEditable(true);

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(8);
        form.addRow(0, new Label("Year"), yearBox);
        form.addRow(1, new Label("Quarter"), qtrBox);
        form.addRow(2, new Label("Region"), regionBox);
        form.addRow(3, new Label("Vehicle"), vehicleBox);
        form.addRow(4, new Label("Quantity"), quantitySpinner);
        getDialogPane().setContent(form);

        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        // Binding: OK stays disabled until every drop-down has a value
        Node okButton = getDialogPane().lookupButton(ButtonType.OK);
        okButton.disableProperty().bind(
                yearBox.valueProperty().isNull()
                        .or(qtrBox.valueProperty().isNull())
                        .or(regionBox.valueProperty().isNull())
                        .or(vehicleBox.valueProperty().isNull()));

        // Turns the clicked button into the dialog's result
        setResultConverter(button -> button == ButtonType.OK
                ? new Sale(yearBox.getValue(), qtrBox.getValue(), regionBox.getValue(),
                           vehicleBox.getValue(), typedQuantity(quantitySpinner), true)
                : null);
    }

    // A typed number is only committed on Enter, so read the editor text ourselves
    private static int typedQuantity(Spinner<Integer> spinner) {
        try {
            return Math.max(0, Integer.parseInt(spinner.getEditor().getText().trim()));
        } catch (NumberFormatException e) {
            return spinner.getValue();   // not a number -> keep the last valid value
        }
    }
}
