package com.github.barteks2x.b173gen.oldgen;

import com.github.barteks2x.b173gen.biome.BetaBiome;

/**
 * Biome source for the Alpha 1.1.x "snow world" ({@code alpha_winter}).
 *
 * <h2>What this is</h2>
 * <p>Alpha 1.1.x had a bug that made the temperature data read as almost 0, so nearly every
 * biome degenerated into the coldest ones and the whole world was covered in snow. This class
 * reproduces that <b>visually</b>: the biome is forced to tundra / taiga and the snow layer
 * ends up everywhere.</p>
 *
 * <h2>What this is deliberately NOT</h2>
 * <p>The original bug also fed the temperature into the terrain shaping noise
 * ({@code ChunkProviderGenerate#initNoiseField} reads {@code WorldChunkManagerOld#temperatures}).
 * Here the temperature noise is left completely alone, so the terrain is byte for byte the same as
 * {@code b173} - exactly like {@code WorldChunkManagerAlphaWinter173} in the 1.20.1 build, which
 * also only takes over the biome choice plus the snow decision.</p>
 *
 * <p>Two hooks are used:</p>
 * <ol>
 *   <li>{@link #getBiomeFor(double, double)} - humidity above the threshold gives taiga (snowy
 *       conifers, the old screenshots show whole spruce forests), otherwise tundra.</li>
 *   <li>{@link #getSnowTemperatures(double[])} - returns a zero filled copy, so
 *       {@code SnowPopulator} sees {@code temp < 0.5} on every column. In the 1.20.1 build the
 *       same effect is achieved by flattening the separate "snow noise" to 0; this project uses
 *       the temperature directly for that decision, so that is the array to flatten.</li>
 * </ol>
 */
public class WorldChunkManagerAlphaWinterOld extends WorldChunkManagerOld {

    /** Humidity above this value gets taiga instead of tundra. */
    private static final double TAIGA_RAIN_THRESHOLD = 0.5D;

    public WorldChunkManagerAlphaWinterOld(long seed) {
        super(seed);
    }

    @Override
    protected BetaBiome getBiomeFor(double temperature, double humidity) {
        return humidity > TAIGA_RAIN_THRESHOLD ? BetaBiome.TAIGA : BetaBiome.TUNDRA;
    }

    /**
     * A fresh zero filled array: {@code SnowPopulator} lays a snow layer wherever
     * {@code temperature - (y - 64) / 64 * 0.3 < 0.5}. With 0 as the base value that holds for
     * every y in 0..127 (the altitude term maxes out at 0.3), i.e. snow everywhere.
     *
     * <p>A copy is returned on purpose: the array handed in here is the live
     * {@link WorldChunkManagerOld#temperatures} used by the terrain noise.</p>
     */
    @Override
    public double[] getSnowTemperatures(double[] temperatures) {
        return new double[temperatures.length];
    }
}
