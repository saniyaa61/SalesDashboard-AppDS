package com.appds.salesdashboard.ui;

import javafx.beans.NamedArg;
import javafx.scene.Node;
import javafx.scene.chart.Axis;
import javafx.scene.chart.BubbleChart;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;

/**
 * A BubbleChart whose bubbles are always round, sized in PIXELS by their value.
 *
 * KNOWN ISSUE (JavaFX BubbleChart): the bubble radius (the "extra value") is measured in
 * axis units, horizontally in x units and vertically in y units. When the two axes have
 * different scales (here: share % across, growth % up) every bubble becomes a squashed ellipse,
 * and the axes stretch to fit radii they don't understand. The built-in layout is replaced
 * below: radius = MAX_RADIUS * sqrt(value / largest value), so bubble AREA follows the value.
 * The axes are set by hand (setAutoRanging(false)) in ChartPresenter.
 */
public class RoundBubbleChart extends BubbleChart<Number, Number> {

    private static final double MIN_RADIUS = 24;      // room for a region name inside

    // @NamedArg lets FXML pass <xAxis> and <yAxis> to this constructor
    public RoundBubbleChart(@NamedArg("xAxis") Axis<Number> xAxis, @NamedArg("yAxis") Axis<Number> yAxis) {
        super(xAxis, yAxis);
    }

    @Override
    protected void layoutPlotChildren() {
        double largest = getData().stream()
                .flatMap(series -> series.getData().stream())
                .mapToDouble(d -> d.getExtraValue() instanceof Number n ? n.doubleValue() : 0)
                .max().orElse(1);
        // The biggest bubble is about a seventh of the plot's shorter side
        double maxRadius = Math.max(MIN_RADIUS + 6, Math.min(getXAxis().getWidth(), getYAxis().getHeight()) * 0.15);

        for (Series<Number, Number> series : getData()) {
            for (Data<Number, Number> d : series.getData()) {
                Node node = d.getNode();
                if (!(node instanceof StackPane bubble)) {
                    continue;
                }
                double value = d.getExtraValue() instanceof Number n ? n.doubleValue() : 0;
                double radius = Math.max(MIN_RADIUS, maxRadius * Math.sqrt(value / largest));
                double x = getXAxis().getDisplayPosition(d.getXValue());
                double y = getYAxis().getDisplayPosition(d.getYValue());

                bubble.setShape(new Circle(radius));   // a circle, not an ellipse
                bubble.setScaleShape(false);
                bubble.setCenterShape(true);
                bubble.resizeRelocate(x - radius, y - radius, radius * 2, radius * 2);
            }
        }
    }
}
