package com.gridweaver.simulator.device;

/**
 * City zone definitions aligned with the frontend Leaflet map ({@code A}, {@code B}, {@code C}, {@code D})
 * meeting at {@code (12.97, 77.59)}.
 */
public enum CityZone {
    A(12.97, 12.99, 77.57, 77.59),
    B(12.97, 12.99, 77.59, 77.61),
    C(12.95, 12.97, 77.57, 77.59),
    D(12.95, 12.97, 77.59, 77.61);

    private final double minLat;
    private final double maxLat;
    private final double minLng;
    private final double maxLng;

    CityZone(double minLat, double maxLat, double minLng, double maxLng) {
        this.minLat = minLat;
        this.maxLat = maxLat;
        this.minLng = minLng;
        this.maxLng = maxLng;
    }

    public double getMinLat() {
        return minLat;
    }

    public double getMaxLat() {
        return maxLat;
    }

    public double getMinLng() {
        return minLng;
    }

    public double getMaxLng() {
        return maxLng;
    }

    /**
     * Computes a deterministic coordinate inside this zone for a device index.
     */
    public double[] coordinateForIndex(int index) {
        int row = (index % 6) + 1;
        int col = ((index / 6) % 6) + 1;
        double lat = minLat + ((maxLat - minLat) * row / 7.0);
        double lng = minLng + ((maxLng - minLng) * col / 7.0);
        return new double[] {
            Math.round(lat * 100000.0) / 100000.0,
            Math.round(lng * 100000.0) / 100000.0
        };
    }
}
