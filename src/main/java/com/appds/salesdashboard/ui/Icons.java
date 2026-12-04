package com.appds.salesdashboard.ui;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/**
 * Line icons drawn as SVGPath shapes (no image files, no emoji).
 * Path data from the Lucide icon set (lucide.dev, ISC licence), drawn on a 24 x 24 grid.
 * Colour and stroke come from CSS (.icon), so an icon follows its button's state.
 */
public final class Icons {

    public static final String HOME = "M3 10 L12 3 L21 10 V20 a1 1 0 0 1 -1 1 H4 a1 1 0 0 1 -1 -1 Z M9 21 V13 h6 v8";
    public static final String CHART = "M3 3 v16 a2 2 0 0 0 2 2 h16 M8 17 v-3 M13 17 V5 M18 17 V9";
    public static final String LIST = "M8 6 h13 M8 12 h13 M8 18 h13 M3 6 h.01 M3 12 h.01 M3 18 h.01";
    public static final String SLIDERS = "M21 4 h-7 M10 4 H3 M21 12 h-9 M8 12 H3 M21 20 h-5 M12 20 H3 M14 2 v4 M8 10 v4 M16 18 v4";
    public static final String REFRESH = "M21 12 a9 9 0 1 1 -9 -9 c2.52 0 4.93 1 6.74 2.74 L21 8 M21 3 v5 h-5";
    public static final String CLOSE = "M18 6 L6 18 M6 6 l12 12";

    private static final double SIZE = 18;

    private Icons() {
    }

    /** An 18 x 18 px icon. Every icon gets the same box, so labels under or beside them line up. */
    public static Node of(String pathData) {
        SVGPath path = new SVGPath();
        path.setContent(pathData);
        path.getStyleClass().add("icon");
        path.setScaleX(SIZE / 24);
        path.setScaleY(SIZE / 24);
        StackPane box = new StackPane(path);
        box.setMinSize(SIZE, SIZE);
        box.setPrefSize(SIZE, SIZE);
        box.setMaxSize(SIZE, SIZE);
        return box;
    }
}
