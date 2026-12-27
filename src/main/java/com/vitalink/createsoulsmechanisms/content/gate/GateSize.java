package com.vitalink.createsoulsmechanisms.content.gate;

/** Physical dimensions are shared by placement, persistence, and rendering. */
public enum GateSize {
    LARGE(6, 8, .5), SMALL(3, 4, .25);

    private final int width;
    private final int height;
    private final double thickness;
    GateSize(int width, int height, double thickness) {
        this.width = width; this.height = height; this.thickness = thickness;
    }
    public int width() { return width; }
    public int height() { return height; }
    public double thickness() { return thickness; }
    public double centerOffset() { return (width - 1) / 2.0; }
    public float modelScale() { return width / 6f; }
}
