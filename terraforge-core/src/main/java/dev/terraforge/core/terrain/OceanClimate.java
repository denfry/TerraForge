package dev.terraforge.core.terrain;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Annual surface temperature, NOAA World Ocean Atlas 2023, 1991-2020, 1 degree.
 * See tools/prepare_woa.py for provenance and format. Loaded once, never fetched at runtime.
 */
final class OceanClimate {
    private static final int WIDTH = 360;
    private static final int HEIGHT = 180;
    private static final short[] GRID = load();

    private OceanClimate() {}

    private static short[] load() {
        var resource = OceanClimate.class.getResourceAsStream("/woa23-sst.bin");
        if (resource == null) throw new IllegalStateException("Missing woa23-sst.bin");
        try (var in = new DataInputStream(new java.io.BufferedInputStream(resource))) {
            short[] data = new short[WIDTH * HEIGHT];
            for (int i = 0; i < data.length; i++) data[i] = in.readShort();
            if (in.read() != -1) throw new IOException("Unexpected WOA23 grid length");
            return data;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Cell centres start at 89.5 S, 179.5 W. Land and missing observations carry no weight. */
    static double temperature(double lat, double lon) {
        double x = lon + 179.5;
        double y = Math.clamp(lat + 89.5, 0, HEIGHT - 1);
        int west = (int) Math.floor(x);
        int south = (int) y;
        double fx = x - west;
        double fy = y - south;
        west = Math.floorMod(west, WIDTH);
        int east = (west + 1) % WIDTH;
        double sum = 0;
        double weight = 0;
        for (int row = 0; row < 2; row++) {
            double wy = row == 0 ? 1 - fy : fy;
            if (wy == 0) continue;
            int offset = (south + row) * WIDTH;
            short left = GRID[offset + west];
            short right = GRID[offset + east];
            if (left != Short.MIN_VALUE) {
                weight += wy * (1 - fx);
                sum += left * wy * (1 - fx);
            }
            if (right != Short.MIN_VALUE) {
                weight += wy * fx;
                sum += right * wy * fx;
            }
        }
        return weight > 0 ? sum / (weight * 1000) : Double.NaN;
    }

    /**
     * Map Celsius to the existing Minecraft variant scale. These cutoffs are a gameplay
     * convention. In particular, the coldest class is a proxy for ice, not a seasonal ice mask.
     */
    static double equivalentLatitude(double celsius) {
        if (celsius <= -1) return 66.5 + (-1 - celsius) * 10;
        if (celsius <= 5) return 60 + (5 - celsius) * (6.5 / 6);
        if (celsius <= 16) return 40 + (16 - celsius) * (20.0 / 11);
        if (celsius <= 24) return 23.5 + (24 - celsius) * (16.5 / 8);
        return Math.max(0, 23.5 - (celsius - 24) * 3);
    }
}
