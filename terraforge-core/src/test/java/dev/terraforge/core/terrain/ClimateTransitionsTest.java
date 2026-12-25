package dev.terraforge.core.terrain;

import dev.terraforge.core.data.LandcoverProvider.LandcoverClass;
import dev.terraforge.core.data.WaterProvider.WaterType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClimateTransitionsTest {
    private final ClimateBiomeResolver resolver = new ClimateBiomeResolver();

    @Test
    void seaIceDoesNotFollowThePolarCircles() {
        for (double latitude : new double[]{66.5, -66.5}) {
            assertMixedRegions(latitude, -3500, WaterType.OCEAN, ClimateBiome.FROZEN_OCEAN);
        }
    }

    @Test
    void forestTransitionsAreRegional() {
        assertMixedRegions(55, 80, WaterType.NONE, ClimateBiome.BOREAL_FOREST);
        assertMixedRegions(66.5, 80, WaterType.NONE, ClimateBiome.TUNDRA);
    }

    @Test
    void disabledVariationAndMissingLongitudeKeepTableValues() {
        var fixed = new ClimateBiomeResolver(0);
        for (int lon = -180; lon <= 180; lon++) {
            assertThat(fixed.resolveColumn(55, lon, 80, WaterType.NONE, LandcoverClass.TREE_COVER))
                    .isEqualTo(new ClimateBiomeResolver.Resolution(ClimateBiome.BOREAL_FOREST, 55));
            assertThat(fixed.resolve(45, lon, -1000, WaterType.OCEAN, LandcoverClass.UNKNOWN))
                    .isEqualTo(ClimateBiome.OCEAN);
        }
        assertThat(latitude(66.5, Double.NaN)).isEqualTo(66.5);
    }

    @Test
    void dateLineIsContinuousForClimateAndLocalThresholds() {
        for (int lat = -89; lat <= 89; lat++) {
            assertThat(latitude(lat, -180)).isCloseTo(latitude(lat, 180), within(1e-10));
            assertThat(latitude(lat, -179.99999)).isCloseTo(latitude(lat, 179.99999), within(0.001));
            assertThat(GeoNoise.at(lat, -179.99999, 0.3, 42))
                    .isCloseTo(GeoNoise.at(lat, 179.99999, 0.3, 42), within(0.001));
        }
    }

    @Test
    void oceanTemperatureChangesRegionallyWithoutReversingAlongMeridians() {
        for (double boundary : new double[]{-60, -40, 40, 60}) {
            double min = 90;
            double max = -90;
            for (int lon = -180; lon < 180; lon++) {
                double value = latitude(boundary, lon);
                min = Math.min(min, value);
                max = Math.max(max, value);
                double last = latitude(boundary - 8, lon);
                for (int i = -79; i <= 80; i++) {
                    double current = latitude(boundary + i * 0.1, lon);
                    assertTrue(current > last);
                    last = current;
                }
            }
            assertThat(max - min).isGreaterThan(5);
        }
    }

    private double latitude(double lat, double lon) {
        return resolver.resolveColumn(lat, lon, -3500, WaterType.OCEAN, LandcoverClass.UNKNOWN).climateLatitude();
    }

    private void assertMixedRegions(double lat, double elevation, WaterType water, ClimateBiome target) {
        int hits = 0;
        int changes = 0;
        boolean previous = false;
        for (int i = 0; i < 3600; i++) {
            boolean here = resolver.resolve(lat, i / 10.0 - 180, elevation, water, LandcoverClass.TREE_COVER) == target;
            if (here) hits++;
            if (i > 0 && here != previous) changes++;
            previous = here;
        }
        assertTrue(hits > 360 && hits < 3240, target + " covers " + hits + "/3600");
        assertTrue(changes >= 4 && changes < 150, target + " has " + changes + " transitions");
    }
}
