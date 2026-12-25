package dev.terraforge.core.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * Loads and validates {@code terraforge.yml}.
 *
 * <p>Shared by the plugin and the CLI so both interpret the configuration identically.
 * Validation is strict and fails fast: a world generated with an invalid vertical scale is worse
 * than a server that refuses to start.
 */
public final class ConfigLoader {

    private final ObjectMapper mapper;

    public ConfigLoader() {
        this.mapper = new ObjectMapper(new YAMLFactory())
                .setPropertyNamingStrategy(PropertyNamingStrategies.KEBAB_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .configure(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY, true);
    }

    /** Loads from a file, falling back to defaults when the file does not exist. */
    public TerraForgeConfig load(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return TerraForgeConfig.defaults();
        }
        try (InputStream in = Files.newInputStream(file)) {
            return validate(read(in));
        }
    }

    public TerraForgeConfig read(InputStream in) throws IOException {
        TerraForgeConfig config = mapper.readValue(in, TerraForgeConfig.class);
        return config == null ? TerraForgeConfig.defaults() : config;
    }

    public void write(TerraForgeConfig config, Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        mapper.writeValue(file.toFile(), config);
    }

    /**
     * Rejects configurations that would produce a broken world.
     *
     * @throws ConfigException with a message aimed at a server admin, not a developer
     */
    public TerraForgeConfig validate(TerraForgeConfig config) {
        require(config.world() != null && config.world().name() != null && !config.world().name().isBlank(),
                "world.name must be set");
        require(config.scale() != null && config.scale().blocksPerKm() > 0.0,
                "scale.blocks-per-km must be greater than 0");
        require(config.earth() != null && config.earth().origin() != null,
                "earth.origin must be set");
        require(Math.abs(config.earth().origin().latitude()) <= 90.0,
                "earth.origin.latitude must be between -90 and 90");
        require(Math.abs(config.earth().origin().longitude()) <= 180.0,
                "earth.origin.longitude must be between -180 and 180");

        TerraForgeConfig.TerrainSection terrain = config.terrain();
        require(terrain != null, "terrain section must be present");
        require(terrain.minY() < terrain.maxY(), "terrain.min-y must be below terrain.max-y");
        require(terrain.seaLevel() > terrain.minY() && terrain.seaLevel() < terrain.maxY(),
                "terrain.sea-level must lie between terrain.min-y and terrain.max-y");
        require(terrain.verticalExaggeration() > 0.0, "terrain.vertical-exaggeration must be greater than 0");
        require(terrain.metersPerBlock() > 0.0, "terrain.meters-per-block must be greater than 0");
        require(terrain.bedrockThickness() >= 0, "terrain.bedrock-thickness must not be negative");
        require(terrain.smoothing() >= 1.0 && Double.isFinite(terrain.smoothing()),
                "terrain.smoothing must be at least 1.0 (1.0 averages only the block's own ground)");
        require(terrain.generatedMinY() >= terrain.minY() && terrain.generatedMaxY() <= terrain.maxY()
                        && terrain.generatedMinY() < terrain.generatedMaxY(),
                "terrain.generated-min-y..generated-max-y must lie inside terrain.min-y..max-y");
        require(terrain.seaLevel() > terrain.generatedMinY() && terrain.seaLevel() < terrain.generatedMaxY(),
                "terrain.sea-level must lie between terrain.generated-min-y and terrain.generated-max-y");
        require(terrain.detail() >= 0.0 && terrain.detail() <= 3.0,
                "terrain.detail must be between 0 and 3 (0 keeps the averaged DEM surface)");
        require(terrain.reliefCurveMeters() >= 0.0 && Double.isFinite(terrain.reliefCurveMeters()),
                "terrain.relief-curve-meters must not be negative (0 keeps the vertical scale linear)");

        require(config.biomes() != null && config.biomes().edgeNoise() >= 0 && config.biomes().edgeNoise() <= 1,
                "biomes.edge-noise must be between 0 and 1");
        require(config.water().minLakeDepthBlocks() >= 1 && config.water().minRiverDepthBlocks() >= 1
                        && config.water().minOceanDepthBlocks() >= 1,
                "water.min-*-depth-blocks must be at least 1");
        require(config.water().shoreBlendBlocks() >= 0 && config.water().shoreBlendBlocks() <= 16,
                "water.shore-blend-blocks must be between 0 and 16");
        require(config.generation() != null, "generation section must be present");
        require(config.generation().workerThreads() >= 1, "generation.worker-threads must be at least 1");
        require(config.generation().vegetation().density() >= 0.0
                        && Double.isFinite(config.generation().vegetation().density()),
                "generation.vegetation.density must not be negative");
        double farmlandShare = config.generation().vegetation().farmlandShare();
        require(farmlandShare >= 0.0 && farmlandShare <= 1.0,
                "generation.vegetation.farmland-share must be between 0 and 1");
        double reedDensity = config.generation().vegetation().reedDensity();
        require(reedDensity >= 0.0 && reedDensity <= 1.0,
                "generation.vegetation.reed-density must be between 0 and 1");
        double deadBushDensity = config.generation().vegetation().deadBushDensity();
        require(deadBushDensity >= 0.0 && deadBushDensity <= 1.0,
                "generation.vegetation.dead-bush-density must be between 0 and 1");
        TerraForgeConfig.VegetationSection vegetation = config.generation().vegetation();
        require(vegetation.darkOak().temperateRainforest() >= 0.0
                        && Double.isFinite(vegetation.darkOak().temperateRainforest())
                        && vegetation.darkOak().temperateForest() >= 0.0
                        && Double.isFinite(vegetation.darkOak().temperateForest()),
                "generation.vegetation.dark-oak densities must not be negative");
        require(vegetation.cocoa().treeChance() >= 0.0 && vegetation.cocoa().treeChance() <= 1.0
                        && vegetation.cocoa().sideChance() >= 0.0 && vegetation.cocoa().sideChance() <= 1.0,
                "generation.vegetation.cocoa chances must be between 0 and 1");
        TerraForgeConfig.KelpSection kelp = vegetation.kelp();
        require(kelp.patchesPerChunk() >= 0.0 && Double.isFinite(kelp.patchesPerChunk()),
                "generation.vegetation.kelp.patches-per-chunk must not be negative");
        require(kelp.columnsPerPatch() >= 1, "generation.vegetation.kelp.columns-per-patch must be at least 1");
        require(kelp.patchRadius() >= 0 && kelp.patchRadius() <= 7,
                "generation.vegetation.kelp.patch-radius must be between 0 and 7");
        require(kelp.surfaceGapMin() >= 0 && kelp.surfaceGapMax() >= kelp.surfaceGapMin(),
                "generation.vegetation.kelp.surface-gap-min/max must form a non-negative range");
        require(kelp.lengthFraction() > 0.0 && kelp.lengthFraction() <= 1.0,
                "generation.vegetation.kelp.length-fraction must be above 0 and at most 1");
        require(kelp.maxHeight() >= 0, "generation.vegetation.kelp.max-height must not be negative");
        double riverWidth = config.water().riverMinWidthBlocks();
        require(riverWidth >= 1.0 && riverWidth <= 8.0, "water.river-min-width-blocks must be between 1 and 8");
        TerraForgeConfig.StructuresSection structures = config.generation().structures();
        require(structures.spacingChunks() >= 3, "generation.structures.spacing-chunks must be at least 3");
        require(structures.chance() >= 0.0 && structures.chance() <= 1.0,
                "generation.structures.chance must be between 0 and 1");
        TerraForgeConfig.UndergroundSection underground = config.generation().underground();
        require(underground.oreMultiplier() >= 0.0 && Double.isFinite(underground.oreMultiplier()),
                "generation.underground.ore-multiplier must not be negative");
        require(underground.caveRarity() >= 1.0 && Double.isFinite(underground.caveRarity()),
                "generation.underground.cave-rarity must be at least 1");
        require(underground.caveEntrances() >= 0.0 && underground.caveEntrances() <= 1.0,
                "generation.underground.cave-entrances must be between 0 and 1");
        require(underground.emeraldMultiplier() >= 0.0 && Double.isFinite(underground.emeraldMultiplier()),
                "generation.underground.emerald-multiplier must not be negative");

        TerraForgeConfig.PregenerationSection pregeneration = config.pregeneration();
        require(pregeneration != null, "pregeneration section must be present");
        require(pregeneration.maxInFlight() >= 1, "pregeneration.max-in-flight must be at least 1");
        require(pregeneration.minimumTps() >= 0.0 && pregeneration.minimumTps() <= 20.0,
                "pregeneration.minimum-tps must be between 0 and 20");
        require(pregeneration.maximumMspt() > 0.0 && Double.isFinite(pregeneration.maximumMspt()),
                "pregeneration.maximum-mspt must be greater than 0");
        require(pregeneration.stableResumeSeconds() >= 0,
                "pregeneration.stable-resume-seconds must not be negative");
        require(pregeneration.minimumFreeDiskGb() >= 0,
                "pregeneration.minimum-free-disk-gb must not be negative");
        require(pregeneration.checkpointEveryChunks() >= 1,
                "pregeneration.checkpoint-every-chunks must be at least 1");

        TerraForgeConfig.WaterSection water = config.water();
        require(water != null, "water section must be present");
        require(water.defaultOceanDepth() >= 0.0, "water.default-ocean-depth must not be negative");
        require(water.minVisibleRiverDischargeCms() >= 0.0,
                "water.min-visible-river-discharge-cms must not be negative");

        require(config.cache() != null && config.cache().memoryLimitMb() > 0,
                "cache.memory-limit-mb must be greater than 0");
        require(config.cache().demTileCacheEntries() > 0, "cache.dem-tile-cache-entries must be greater than 0");
        require(config.cache().landcoverGridCacheEntries() > 0,
                "cache.landcover-grid-cache-entries must be greater than 0");
        require(config.cache().waterFeatureCacheEntries() > 0,
                "cache.water-feature-cache-entries must be greater than 0");

        TerraForgeConfig.DataSection data = config.data();
        require(data != null, "data section must be present");
        requireRelativePath(data.dataDirectory(), "data.data-directory");
        requireRelativePath(data.cacheDirectory(), "data.cache-directory");
        requireRelativePath(data.databaseFile(), "data.database-file");

        // Infrastructure generation is not implemented by design; refuse to pretend otherwise.
        if (config.infrastructure() != null && config.infrastructure().anyEnabled()) {
            throw new ConfigException("infrastructure.* must all be false -- TerraForge generates "
                    + "natural terrain only; settlements are built by players");
        }

        TerraForgeConfig.TestRegionSection region = config.testRegion();
        if (region != null) {
            require(region.latitudeMin() < region.latitudeMax(),
                    "test-region.latitude-min must be below test-region.latitude-max");
            require(region.longitudeMin() < region.longitudeMax(),
                    "test-region.longitude-min must be below test-region.longitude-max");
        }
        return config;
    }

    private static void requireRelativePath(String value, String setting) {
        require(value != null && !value.isBlank(), setting + " must be set");
        try {
            Path path = Path.of(value).normalize();
            require(!path.isAbsolute() && !path.startsWith(".."),
                    setting + " must stay inside the TerraForge plugin directory");
        } catch (InvalidPathException exception) {
            throw new ConfigException(setting + " is not a valid path");
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new ConfigException(message);
        }
    }

    /** Thrown when {@code terraforge.yml} is not usable. */
    public static final class ConfigException extends RuntimeException {
        public ConfigException(String message) {
            super(message);
        }
    }
}
