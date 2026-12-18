package com.github.barteks2x.b173gen.generator;

import com.github.barteks2x.b173gen.Generator;
import com.github.barteks2x.b173gen.config.WorldConfig;
import com.github.barteks2x.b173gen.oldgen.WorldChunkManagerOld;
import com.github.barteks2x.b173gen.oldnoisegen.NoiseGeneratorOctaves3D;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.ChunkGenerator;

/**
 * Beta 1.7.3 sky dimension ("skylands") terrain generator.
 *
 * <p>This is a port of {@code ChunkProviderSky173} from Spottedleaf's OldGenerator
 * onto this plugin's 1.12.2 {@link Material} based API. The terrain maths are kept
 * byte for byte identical; only the block access layer changed.
 *
 * <p>The Beta sky dimension uses a constant {@code SKY} biome, whose top block is
 * grass and whose filler block is dirt, so those are inlined here rather than
 * going through {@code BiomeOld} (this plugin has no {@code SKY} beta biome).
 *
 * <p>Population (ores, trees, lakes, dungeons, snow, ...) is inherited unchanged
 * from {@link ChunkProviderGenerate#getDefaultPopulators(World)}.
 */
public class ChunkProviderSky extends ChunkProviderGenerate {

    /** Top block of the sky biome (Beta {@code BiomeGenSky}), 1.12 name. */
    private static final Material SKY_TOP = Material.GRASS;
    /** Filler block of the sky biome, 1.12 name. */
    private static final Material SKY_FILLER = Material.DIRT;

    private Random random;

    private NoiseGeneratorOctaves3D terrainNoise2Generator;
    private NoiseGeneratorOctaves3D terrainNoise3Generator;
    private NoiseGeneratorOctaves3D terrainNoise1Generator;
    private NoiseGeneratorOctaves3D sandAndGravelNoiseGenerator;
    private NoiseGeneratorOctaves3D stoneNoiseGenerator;

    private double[] terrainNoise;
    private double[] sandNoise = new double[256];
    private double[] gravelNoise = new double[256];
    private double[] stoneNoise = new double[256];
    private double[] terrainNoise1;
    private double[] terrainNoise2;
    private double[] terrainNoise3;

    public ChunkProviderSky(WorldConfig config, Generator plugin) {
        super(config, plugin);
    }

    @Override
    public void init(World world, WorldChunkManagerOld wcm) {
        // Sets up the populator manager / cave generator that we inherit.
        super.init(world, wcm);
        this.prepare(new Random(world.getSeed()), getConfig().nofarlands);
    }

    /**
     * Creates the noise generators.
     *
     * <p>Same generators, same order, same octave counts as the Beta 1.7.3
     * ChunkProviderSky constructor so the noise seeds line up.
     *
     * <p>Split out from {@link #init} so the terrain maths can be exercised
     * without a {@link World}.
     */
    public void prepare(Random random, boolean nofarlands) {
        this.random = random;
        this.terrainNoise2Generator = new NoiseGeneratorOctaves3D(random, 16, nofarlands);
        this.terrainNoise3Generator = new NoiseGeneratorOctaves3D(random, 16, nofarlands);
        this.terrainNoise1Generator = new NoiseGeneratorOctaves3D(random, 8, nofarlands);
        this.sandAndGravelNoiseGenerator = new NoiseGeneratorOctaves3D(random, 4, nofarlands);
        this.stoneNoiseGenerator = new NoiseGeneratorOctaves3D(random, 4, nofarlands);
    }

    private static void setBlock(ChunkGenerator.ChunkData data, int index, Material material) {
        // index encoding is the Beta one: x << 11 | z << 7 | y
        data.setBlock(index >>> 11, index & 127, (index >>> 7) & 15, material);
    }

    private static Material getBlock(ChunkGenerator.ChunkData data, int index) {
        return data.getType(index >>> 11, index & 127, (index >>> 7) & 15);
    }

    @Override
    public ChunkData generateChunkData(World world, Random ignoreSeed, int chunkX, int chunkZ, BiomeGrid biomeGrid) {
        // A world with the NETHER environment always gets the Alpha nether generator, whatever id
        // this provider was created with (see Generator#initWorld).
        this.ensureEnvironmentRouting(world);
        ChunkProviderHell hell = this.getHellProvider();
        if (hell != null) {
            return hell.generateChunkData(world, ignoreSeed, chunkX, chunkZ, biomeGrid);
        }

        ChunkData terrain = this.createChunkData(world);

        for (int z = 0; z < 16; ++z) {
            for (int x = 0; x < 16; ++x) {
                biomeGrid.setBiome(x, z, Biome.SKY);
            }
        }

        this.generateTerrain(chunkX, chunkZ, terrain);

        // Inherited: runs the Beta cave carver over this ChunkData.
        this.generateCaves(chunkX, chunkZ, terrain);

        return terrain;
    }

    /** Bare terrain plus biome surface only - no caves, no populators. */
    public void generateTerrain(int chunkX, int chunkZ, ChunkData terrain) {
        this.random.setSeed((long) chunkX * 341873128712L + (long) chunkZ * 132897987541L);
        this.generateBareTerrain(chunkX, chunkZ, terrain);
        this.generateBiomeTerrain(chunkX, chunkZ, terrain);
    }

    /** Diagnostic accessor for the offline probe: the raw density field. */
    public double[] lastDensityField() {
        return this.terrainNoise;
    }

    /**
     * Generates the floating island density field and turns it into stone/air.
     *
     * <p>2 x 2 noise columns, 32 cells of 4 blocks each in Y -> 16 x 16 x 128 blocks.
     */
    private void generateBareTerrain(int chunkX, int chunkZ, ChunkData chunkData) {
        final int horizontalCells = 2;
        final int xLen = horizontalCells + 1;
        final int yLen = 33;
        final int zLen = horizontalCells + 1;

        this.terrainNoise = this.generateTerrainNoise(this.terrainNoise,
                chunkX * horizontalCells, 0, chunkZ * horizontalCells, xLen, yLen, zLen);

        for (int i1 = 0; i1 < horizontalCells; ++i1) {
            for (int j1 = 0; j1 < horizontalCells; ++j1) {
                for (int k1 = 0; k1 < 32; ++k1) {
                    final double d0 = 0.25D;
                    double d1 = this.terrainNoise[((i1 + 0) * zLen + j1 + 0) * yLen + k1 + 0];
                    double d2 = this.terrainNoise[((i1 + 0) * zLen + j1 + 1) * yLen + k1 + 0];
                    double d3 = this.terrainNoise[((i1 + 1) * zLen + j1 + 0) * yLen + k1 + 0];
                    double d4 = this.terrainNoise[((i1 + 1) * zLen + j1 + 1) * yLen + k1 + 0];
                    double d5 = (this.terrainNoise[((i1 + 0) * zLen + j1 + 0) * yLen + k1 + 1] - d1) * d0;
                    double d6 = (this.terrainNoise[((i1 + 0) * zLen + j1 + 1) * yLen + k1 + 1] - d2) * d0;
                    double d7 = (this.terrainNoise[((i1 + 1) * zLen + j1 + 0) * yLen + k1 + 1] - d3) * d0;
                    double d8 = (this.terrainNoise[((i1 + 1) * zLen + j1 + 1) * yLen + k1 + 1] - d4) * d0;

                    for (int l1 = 0; l1 < 4; ++l1) {
                        final double d9 = 0.125D;
                        double d10 = d1;
                        double d11 = d2;
                        double d12 = (d3 - d1) * d9;
                        double d13 = (d4 - d2) * d9;

                        for (int i2 = 0; i2 < 8; ++i2) {
                            // x = i1 * 8 + i2, z = j1 * 8 + (step below), y = k1 * 4 + l1
                            int index = i2 + i1 * 8 << 11 | 0 + j1 * 8 << 7 | k1 * 4 + l1;
                            final int zStride = 128;
                            final double d14 = 0.125D;
                            double d15 = d10;
                            double d16 = (d11 - d10) * d14;

                            for (int k2 = 0; k2 < 8; ++k2) {
                                Material material = Material.AIR;
                                if (d15 > 0.0D) {
                                    material = Material.STONE;
                                }
                                setBlock(chunkData, index, material);
                                index += zStride;
                                d15 += d16;
                            }

                            d10 += d12;
                            d11 += d13;
                        }

                        d1 += d5;
                        d2 += d6;
                        d3 += d7;
                        d4 += d8;
                    }
                }
            }
        }
    }

    /**
     * Turns the base stone into the biome dependent surface (grass over dirt).
     *
     * <p>NOTE: in the index maths below the X and Z coordinates come out swapped.
     * That is what Beta 1.7.3 did and it is intentional - do not "fix" it.
     */
    private void generateBiomeTerrain(int chunkX, int chunkZ, ChunkData chunkData) {
        final double d0 = 0.03125D;

        this.sandNoise = this.sandAndGravelNoiseGenerator.generateNoiseArray(this.sandNoise,
                (double) (chunkX * 16), (double) (chunkZ * 16), 0.0D, 16, 16, 1, d0, d0, 1.0D);
        this.gravelNoise = this.sandAndGravelNoiseGenerator.generateNoiseArray(this.gravelNoise,
                (double) (chunkX * 16), 109.0134D, (double) (chunkZ * 16), 16, 1, 16, d0, 1.0D, d0);
        this.stoneNoise = this.stoneNoiseGenerator.generateNoiseArray(this.stoneNoise,
                (double) (chunkX * 16), (double) (chunkZ * 16), 0.0D, 16, 16, 1, d0 * 2.0D, d0 * 2.0D, d0 * 2.0D);

        for (int k = 0; k < 16; ++k) {
            for (int l = 0; l < 16; ++l) {
                int depth = (int) (this.stoneNoise[k + l * 16] / 3.0D + 3.0D + this.random.nextDouble() * 0.25D);
                int remaining = -1;
                Material top = SKY_TOP;
                Material filler = SKY_FILLER;

                for (int y = 127; y >= 0; --y) {
                    int index = (l * 16 + k) * 128 + y;
                    Material current = getBlock(chunkData, index);

                    if (current == Material.AIR) {
                        remaining = -1;
                    } else if (current == Material.STONE) {
                        if (remaining == -1) {
                            if (depth <= 0) {
                                top = Material.AIR;
                                filler = Material.STONE;
                            }
                            remaining = depth;
                            setBlock(chunkData, index, top);
                        } else if (remaining > 0) {
                            --remaining;
                            setBlock(chunkData, index, filler);
                            if (remaining == 0 && filler == Material.SAND) {
                                remaining = this.random.nextInt(4);
                                filler = Material.SANDSTONE;
                            }
                        }
                    }
                }
            }
        }
    }

    private double[] generateTerrainNoise(double[] noise, int fromX, int fromY, int fromZ,
                                          int xLen, int yLen, int zLen) {
        if (noise == null) {
            noise = new double[xLen * yLen * zLen];
        }

        final double scale = 684.412D;
        final double verticalScale = 684.412D;
        // Beta doubled the horizontal scale before sampling the main terrain noise.
        final double horizontalScale = scale * 2.0D;

        this.terrainNoise1 = this.terrainNoise1Generator.generateNoiseArray(this.terrainNoise1,
                (double) fromX, (double) fromY, (double) fromZ, xLen, yLen, zLen,
                horizontalScale / 80.0D, verticalScale / 160.0D, horizontalScale / 80.0D);
        this.terrainNoise2 = this.terrainNoise2Generator.generateNoiseArray(this.terrainNoise2,
                (double) fromX, (double) fromY, (double) fromZ, xLen, yLen, zLen,
                horizontalScale, verticalScale, horizontalScale);
        this.terrainNoise3 = this.terrainNoise3Generator.generateNoiseArray(this.terrainNoise3,
                (double) fromX, (double) fromY, (double) fromZ, xLen, yLen, zLen,
                horizontalScale, verticalScale, horizontalScale);

        int index = 0;
        for (int x = 0; x < xLen; ++x) {
            for (int z = 0; z < zLen; ++z) {
                for (int y = 0; y < yLen; ++y) {
                    double density;
                    double low = this.terrainNoise2[index] / 512.0D;
                    double high = this.terrainNoise3[index] / 512.0D;
                    double blend = (this.terrainNoise1[index] / 10.0D + 1.0D) / 2.0D;

                    if (blend < 0.0D) {
                        density = low;
                    } else if (blend > 1.0D) {
                        density = high;
                    } else {
                        density = low + (high - low) * blend;
                    }

                    // OldGenerator's sky port subtracts a flat constant here where
                    // the overworld provider subtracts the vertical gradient, which
                    // is what produces blob shaped floating islands. Kept verbatim
                    // on purpose: the offline probe confirms it yields islands at a
                    // consistent density, and a vertical gradient collapses them
                    // into one uniform slab.
                    density -= 8.0D;

                    int taper = 32;
                    if (y > yLen - taper) {
                        double t = (double) ((float) (y - (yLen - taper)) / ((float) taper - 1.0F));
                        density = density * (1.0D - t) + -30.0D * t;
                    }

                    taper = 8;
                    if (y < taper) {
                        double t = (double) ((float) (taper - y) / ((float) taper - 1.0F));
                        density = density * (1.0D - t) + -30.0D * t;
                    }

                    noise[index] = density;
                    ++index;
                }
            }
        }

        return noise;
    }

    /**
     * The sky dimension has no sand at y &gt;= 63 to find, so the inherited
     * implementation would spin forever. Let the server pick the spawn instead.
     */
    @Override
    public boolean canSpawn(World world, int x, int z) {
        this.ensureEnvironmentRouting(world);
        ChunkProviderHell hell = this.getHellProvider();
        return hell != null ? hell.canSpawn(world, x, z) : true;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        this.ensureEnvironmentRouting(world);
        ChunkProviderHell hell = this.getHellProvider();
        return hell != null ? hell.getFixedSpawnLocation(world, random) : null;
    }
}
