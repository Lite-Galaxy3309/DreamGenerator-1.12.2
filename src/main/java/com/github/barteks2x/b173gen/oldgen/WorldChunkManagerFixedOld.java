package com.github.barteks2x.b173gen.oldgen;

import com.github.barteks2x.b173gen.biome.BetaBiome;

import java.util.Arrays;

/**
 * A chunk manager that reports the same biome / temperature / humidity everywhere.
 *
 * <p>Used by the {@code infdev} world: InfDev 20100227 predates biomes, so there is exactly one
 * biome. In the 1.20.1 build the equivalent is {@code WorldChunkManagerHell173(BiomeBase.PLAINS,
 * 0.8, 0.4)}. The nether provider uses the same class with {@code HELL} / 1.0 / 0.0, matching
 * {@code WorldChunkManagerHell173(BiomeBase173.HELL, 1.0D, 0.0D)}.</p>
 *
 * <p>Temperature 0.8 matters for two things in this code base:</p>
 * <ul>
 *   <li>{@code SnowPopulator} only snows below 0.5, so this world never snows;</li>
 *   <li>{@code BetaBiome#getTreesPerChunk} for plains subtracts 20, so the tree populator does
 *       nothing (InfDev had no trees).</li>
 * </ul>
 */
public class WorldChunkManagerFixedOld extends WorldChunkManagerOld {

    private final BetaBiome biome;
    private final double temperature;
    private final double humidity;

    public WorldChunkManagerFixedOld(long seed, BetaBiome biome, double temperature, double humidity) {
        super(seed);
        this.biome = biome;
        this.temperature = temperature;
        this.humidity = humidity;
    }

    @Override
    public BetaBiome getBiome(int i, int j) {
        return this.biome;
    }

    @Override
    public BetaBiome[] getBiomeBlock(BetaBiome biomes[], int x, int z, int xSize, int zSize) {
        if (biomes == null || biomes.length < xSize * zSize) {
            biomes = new BetaBiome[xSize * zSize];
        }
        this.temperatures = fill(this.temperatures, xSize * zSize, this.temperature);
        this.rain = fill(this.rain, xSize * zSize, this.humidity);
        for (int i = 0; i < xSize * zSize; i++) {
            biomes[i] = this.biome;
        }
        return biomes;
    }

    @Override
    public BetaBiome[] getBiomes(BetaBiome biomes[], int x, int z, int xSize, int zSize) {
        return getBiomeBlock(biomes, x, z, xSize, zSize);
    }

    @Override
    public double[] getTemperatures(double[] ad, int i, int j, int k, int l) {
        ad = fill(ad, k * l, this.temperature);
        this.temperatures = ad;
        return ad;
    }

    private static double[] fill(double[] array, int length, double value) {
        if (array == null || array.length < length) {
            array = new double[length];
        }
        Arrays.fill(array, value);
        return array;
    }
}
