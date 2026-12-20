package com.loanflow.scoring;

/**
 * Maps a raw signal onto [-1, 1] by linear interpolation between anchor points, clamping beyond
 * the first and last anchors. Anchors read as policy ("0 bounces = +1, 4 or more = -1"), which
 * keeps every point of the score explainable.
 */
public final class PiecewiseLinear {

    private final double[] xs;
    private final double[] ys;

    private PiecewiseLinear(double[] xs, double[] ys) {
        this.xs = xs;
        this.ys = ys;
    }

    /** @param points alternating x, y pairs with strictly increasing x */
    public static PiecewiseLinear of(double... points) {
        if (points.length < 4 || points.length % 2 != 0) {
            throw new IllegalArgumentException("Need at least two (x, y) anchor points");
        }
        int n = points.length / 2;
        double[] xs = new double[n];
        double[] ys = new double[n];
        for (int i = 0; i < n; i++) {
            xs[i] = points[2 * i];
            ys[i] = points[2 * i + 1];
            if (i > 0 && xs[i] <= xs[i - 1]) {
                throw new IllegalArgumentException("Anchor x values must be strictly increasing");
            }
        }
        return new PiecewiseLinear(xs, ys);
    }

    public double apply(double x) {
        if (x <= xs[0]) {
            return ys[0];
        }
        for (int i = 1; i < xs.length; i++) {
            if (x <= xs[i]) {
                double t = (x - xs[i - 1]) / (xs[i] - xs[i - 1]);
                return ys[i - 1] + t * (ys[i] - ys[i - 1]);
            }
        }
        return ys[ys.length - 1];
    }
}
