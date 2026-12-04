package com.appds.salesdashboard.ui;

import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

/**
 * A PieChart with a hole in the middle, and a value + caption written in the hole.
 * JavaFX has no donut chart, so after the pie lays out its slices we lay a circle
 * (painted in the card colour by CSS) over the centre.
 */
public class DonutChart extends PieChart {

    private final Circle hole = new Circle();
    private final Label value = new Label();
    private final Label caption = new Label();
    private final VBox centre = new VBox(value, caption);

    public DonutChart() {
        hole.getStyleClass().add("donut-hole");
        value.getStyleClass().add("donut-value");
        caption.getStyleClass().add("donut-caption");
        centre.setAlignment(Pos.CENTER);
        hole.setMouseTransparent(true);      // clicks go through to the slices
        centre.setMouseTransparent(true);
    }

    /** Text shown in the hole, e.g. "4,824" over "units". */
    public void setCentreText(String valueText, String captionText) {
        value.setText(valueText);
        caption.setText(captionText);
    }

    @Override
    protected void layoutChartChildren(double top, double left, double contentWidth, double contentHeight) {
        super.layoutChartChildren(top, left, contentWidth, contentHeight);
        if (!getChartChildren().contains(hole)) {
            getChartChildren().addAll(hole, centre);
        }

        // The slices together cover the whole circle, so the union of their bounds IS the pie
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (Data d : getData()) {
            if (d.getNode() == null || d.getPieValue() <= 0) {
                continue;
            }
            Bounds b = d.getNode().getBoundsInParent();
            minX = Math.min(minX, b.getMinX());
            minY = Math.min(minY, b.getMinY());
            maxX = Math.max(maxX, b.getMaxX());
            maxY = Math.max(maxY, b.getMaxY());
        }
        boolean hasPie = minX < maxX;
        hole.setVisible(hasPie);
        centre.setVisible(hasPie);
        if (!hasPie) {
            return;
        }

        double radius = Math.max(maxX - minX, maxY - minY) / 2;
        double cx = (minX + maxX) / 2;
        double cy = (minY + maxY) / 2;
        hole.setCenterX(cx);
        hole.setCenterY(cy);
        hole.setRadius(radius * 0.62);       // ring thickness = 38% of the radius

        double w = centre.prefWidth(-1);
        double h = centre.prefHeight(-1);
        centre.resizeRelocate(cx - w / 2, cy - h / 2, w, h);
        hole.toFront();                      // slices added later would otherwise cover the hole
        centre.toFront();
    }
}
