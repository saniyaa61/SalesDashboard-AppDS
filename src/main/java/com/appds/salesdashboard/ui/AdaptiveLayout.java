package com.appds.salesdashboard.ui;

import java.util.List;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Mobile-style adaptive layout: one set of controls, two arrangements (desktop / phone).
 *
 * FXML describes the DESKTOP layout. FXML has no "media queries", so this class
 * watches the window width and, below COMPACT_BELOW pixels, moves the very same
 * cards into a phone layout: one page at a time, a bottom tab bar, and the filter
 * panel in a slide-in drawer. No control is duplicated - nodes are re-parented,
 * so every binding and listener keeps working in both layouts.
 */
public class AdaptiveLayout {

    public static final double COMPACT_BELOW = 760;
    // iPhone 16 Pro Max screen: 440 x 956 points (JavaFX sizes are in points, so this is 1:1)
    private static final double PHONE_WIDTH = 440;
    private static final double PHONE_HEIGHT = 956;
    private static final double DRAWER_WIDTH = 300;
    private static final PseudoClass COMPACT = PseudoClass.getPseudoClass("compact");

    private enum Page { OVERVIEW, CHARTS, TABLE }

    // Desktop pieces (from FXML)
    private final BorderPane root;
    private final Node filterPane;
    private final VBox desktopCenter;
    private final TilePane kpiRow;
    private final Node tabs;
    private final GridPane grid;
    private final List<Node> gridCards;        // bubble, donut, trend, bar, pivot
    private final Tab recordsTab;
    private final Node recordsCard;
    private final Node statusBar;

    // Phone pieces (built here, in code)
    private final VBox overviewPage = page();
    private final VBox chartsPage = page();
    private final VBox tablePage = page();
    private final ScrollPane overviewScroll = scroll(overviewPage);   // created once, reused
    private final ScrollPane chartsScroll = scroll(chartsPage);
    private final StackPane pageHost = new StackPane();
    private final StackPane compactCenter;
    private final StackPane drawerLayer;
    private final VBox drawer;
    private final Region scrim = new Region();
    private final VBox drawerBody = new VBox();
    private final VBox compactBottom;
    private final ToggleGroup navGroup = new ToggleGroup();
    private final ToggleButton overviewTab = navButton(Icons.HOME, "Overview", Page.OVERVIEW);
    private final ToggleButton chartsTab = navButton(Icons.CHART, "Charts", Page.CHARTS);
    private final ToggleButton tableTab = navButton(Icons.LIST, "Table", Page.TABLE);

    private final BooleanProperty compact = new SimpleBooleanProperty(false);
    private boolean drawerOpen;
    private double savedWidth;
    private double savedHeight;
    private boolean savedMaximized;

    public AdaptiveLayout(BorderPane root, Node filterPane, VBox desktopCenter, TilePane kpiRow, Node tabs,
                          GridPane grid, List<Node> gridCards, Tab recordsTab, Node recordsCard, Node statusBar) {
        this.root = root;
        this.filterPane = filterPane;
        this.desktopCenter = desktopCenter;
        this.kpiRow = kpiRow;
        this.tabs = tabs;
        this.grid = grid;
        this.gridCards = gridCards;
        this.recordsTab = recordsTab;
        this.recordsCard = recordsCard;
        this.statusBar = statusBar;

        // --- Drawer: dimmed scrim + panel that slides in from the left ---
        Label drawerTitle = new Label("Filters & what-if");
        drawerTitle.getStyleClass().add("drawer-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button close = new Button("", Icons.of(Icons.CLOSE));
        close.setOnAction(e -> closeDrawer());
        HBox drawerHeader = new HBox(8, drawerTitle, spacer, close);
        drawerHeader.setAlignment(Pos.CENTER_LEFT);
        drawerHeader.setPadding(new Insets(12, 12, 4, 16));
        VBox.setVgrow(drawerBody, Priority.ALWAYS);
        drawer = new VBox(drawerHeader, drawerBody);
        drawer.getStyleClass().add("drawer");
        drawer.setMaxWidth(DRAWER_WIDTH);
        drawer.setPrefWidth(DRAWER_WIDTH);

        scrim.getStyleClass().add("scrim");
        scrim.setOnMouseClicked(e -> closeDrawer());    // tap outside to close
        drawerLayer = new StackPane(scrim, drawer);
        StackPane.setAlignment(drawer, Pos.CENTER_LEFT);
        drawerLayer.setVisible(false);

        compactCenter = new StackPane(pageHost, drawerLayer);

        // --- Bottom tab bar: three pages + a Filters button that opens the drawer ---
        Button filtersTab = new Button("Filters", Icons.of(Icons.SLIDERS));
        filtersTab.setContentDisplay(ContentDisplay.TOP);
        filtersTab.getStyleClass().add("nav-button");
        filtersTab.setOnAction(e -> openDrawer());
        HBox nav = new HBox(overviewTab, chartsTab, tableTab, filtersTab);
        nav.getStyleClass().add("bottom-nav");
        for (Node n : nav.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
            ((Region) n).setMaxWidth(Double.MAX_VALUE);
        }
        overviewTab.setSelected(true);
        navGroup.selectedToggleProperty().addListener((obs, was, now) -> {
            if (now == null) {
                was.setSelected(true);                       // always keep one page selected
            } else {
                closeDrawer();
                showPage((Page) now.getUserData());
            }
        });
        compactBottom = new VBox(nav);   // status bar is added in front when compact

        root.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE && drawerOpen) {
                closeDrawer();
            }
        });

        // KPI tiles: equal widths that exactly fill the row (5 columns, or 2 on a phone)
        kpiRow.prefTileWidthProperty().bind(Bindings.createDoubleBinding(() -> {
            int columns = compact.get() ? 2 : 5;
            double free = kpiRow.getWidth() - kpiRow.getHgap() * (columns - 1);
            return Math.max(120, Math.floor(free / columns) - 1);
        }, kpiRow.widthProperty(), compact));

        // THE switch: a binding on the window width, plus a listener that rearranges
        // (width > 0: before the window is shown its width is 0, which isn't "narrow")
        compact.bind(root.widthProperty().greaterThan(0).and(root.widthProperty().lessThan(COMPACT_BELOW)));
        compact.addListener((obs, was, isCompact) -> apply(isCompact));
    }

    public ReadOnlyBooleanProperty compactProperty() {
        return compact;
    }

    /** Hides nodes that only make sense on a wide screen (managed=false so they leave no gap). */
    public void desktopOnly(Node... nodes) {
        for (Node n : nodes) {
            n.visibleProperty().bind(compact.not());
            n.managedProperty().bind(compact.not());
        }
    }

    /** Swaps a control's text for a shorter one (e.g. an icon) while compact. */
    public void shortTextWhenCompact(Labeled control, String shortText) {
        String longText = control.getText();
        control.textProperty().bind(Bindings.when(compact).then(shortText).otherwise(longText));
    }

    /** "Phone view": resize the real window to phone proportions, and back. */
    public void attachPhoneToggle(ToggleButton toggle) {
        toggle.selectedProperty().addListener((obs, was, phone) -> {
            Stage stage = (Stage) root.getScene().getWindow();
            if (phone) {
                savedMaximized = stage.isMaximized();
                stage.setMaximized(false);                  // a maximized window ignores setWidth
                savedWidth = stage.getWidth();
                savedHeight = stage.getHeight();
                // The window frame is extra: size the SCENE (the content) to the phone screen
                double frameW = stage.getWidth() - root.getScene().getWidth();
                double frameH = stage.getHeight() - root.getScene().getHeight();
                Rectangle2D screen = Screen.getPrimary().getVisualBounds();
                stage.setWidth(PHONE_WIDTH + frameW);
                stage.setHeight(Math.min(PHONE_HEIGHT + frameH, screen.getHeight()));   // shorter only if the monitor is
            } else {
                stage.setWidth(savedWidth);
                stage.setHeight(savedHeight);
                stage.setMaximized(savedMaximized);
            }
            stage.centerOnScreen();
        });
    }

    // --- Re-parenting between the two layouts --------------------------------

    private void apply(boolean isCompact) {
        root.pseudoClassStateChanged(COMPACT, isCompact);   // lets CSS enlarge touch targets
        closeDrawerNow();

        if (isCompact) {
            root.setLeft(null);                              // detach before moving
            recordsTab.setContent(null);
            drawerBody.getChildren().setAll(filterPane);
            VBox.setVgrow(filterPane, Priority.ALWAYS);
            overviewPage.getChildren().setAll(kpiRow, gridCards.get(1), gridCards.get(4));   // tiles, donut, pivot
            chartsPage.getChildren().setAll(gridCards.get(0), gridCards.get(2), gridCards.get(3));   // bubble, trend, bar
            tablePage.getChildren().setAll(recordsCard);
            VBox.setVgrow(recordsCard, Priority.ALWAYS);
            root.setCenter(compactCenter);
            root.setBottom(null);
            compactBottom.getChildren().add(0, statusBar);
            root.setBottom(compactBottom);
            showPage((Page) navGroup.getSelectedToggle().getUserData());
        } else {
            compactBottom.getChildren().remove(statusBar);
            root.setBottom(statusBar);
            drawerBody.getChildren().clear();
            root.setLeft(filterPane);
            grid.getChildren().setAll(gridCards);            // GridPane row/column are still stored on each card
            recordsTab.setContent(recordsCard);
            desktopCenter.getChildren().setAll(kpiRow, tabs);
            root.setCenter(desktopCenter);
        }
    }

    private void showPage(Page page) {
        if (!compact.get()) {
            return;
        }
        Node content = switch (page) {
            case OVERVIEW -> overviewScroll;
            case CHARTS -> chartsScroll;
            case TABLE -> tablePage;                         // the table scrolls by itself
        };
        pageHost.getChildren().setAll(content);
    }

    // --- Drawer animation: slide + fade together -------------------------------

    private void openDrawer() {
        drawerOpen = true;
        drawerLayer.setVisible(true);
        TranslateTransition slide = new TranslateTransition(Duration.millis(220), drawer);
        slide.setFromX(-DRAWER_WIDTH);
        slide.setToX(0);
        FadeTransition fade = new FadeTransition(Duration.millis(220), scrim);
        fade.setFromValue(0);
        fade.setToValue(1);
        new ParallelTransition(slide, fade).play();
    }

    private void closeDrawer() {
        if (!drawerOpen) {
            return;
        }
        drawerOpen = false;
        TranslateTransition slide = new TranslateTransition(Duration.millis(180), drawer);
        slide.setToX(-DRAWER_WIDTH);
        FadeTransition fade = new FadeTransition(Duration.millis(180), scrim);
        fade.setToValue(0);
        ParallelTransition both = new ParallelTransition(slide, fade);
        both.setOnFinished(e -> drawerLayer.setVisible(false));
        both.play();
    }

    private void closeDrawerNow() {
        drawerOpen = false;
        drawerLayer.setVisible(false);
        drawer.setTranslateX(-DRAWER_WIDTH);
    }

    // --- Small builders ----------------------------------------------------------

    private static VBox page() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12));
        return box;
    }

    private static ScrollPane scroll(VBox content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("page-scroll");
        return sp;
    }

    private ToggleButton navButton(String iconPath, String text, Page page) {
        ToggleButton b = new ToggleButton(text, Icons.of(iconPath));
        b.setContentDisplay(ContentDisplay.TOP);          // icon above the word
        b.setUserData(page);
        b.setToggleGroup(navGroup);
        b.getStyleClass().add("nav-button");
        return b;
    }
}
