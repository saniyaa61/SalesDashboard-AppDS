/**
 * Module descriptor: declares which modules we depend on ("requires")
 * and which of our packages other modules may look inside ("opens").
 * More packages are added here as we build each milestone.
 */
module com.appds.salesdashboard {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.net.http;          // HttpClient (Milestone 2)
    requires com.google.gson;        // JSON <-> objects

    // FXMLLoader uses reflection to inject @FXML fields into the controller
    opens com.appds.salesdashboard.ui to javafx.fxml;

    // Gson fills private fields by reflection; PropertyValueFactory reads getters
    opens com.appds.salesdashboard.model to com.google.gson, javafx.base;

    exports com.appds.salesdashboard;
}
