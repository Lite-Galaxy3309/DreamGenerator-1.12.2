package com.github.barteks2x.b173gen.generator;

import com.github.barteks2x.b173gen.BukkitSimpleWorldImpl;
import com.github.barteks2x.b173gen.Generator;
import com.github.barteks2x.b173gen.ISimpleWorld;
import com.github.barteks2x.b173gen.config.WorldConfig;
import com.github.barteks2x.b173gen.oldgen.MapGenCavesHellOld;
import com.github.barteks2x.b173gen.oldgen.WorldChunkManagerOld;
import com.github.barteks2x.b173gen.oldgen.WorldGenFireOld;
import com.github.barteks2x.b173gen.oldgen.WorldGenHellLavaOld;
import com.github.barteks2x.b173gen.oldgen.WorldGenHellMushroomOld;
import com.github.barteks2x.b173gen.oldgen.WorldGenLightStone1Old;
import com.github.barteks2x.b173gen.oldgen.WorldGenLightStone2Old;
import com.github.barteks2x.b173gen.oldnoisegen.NoiseGeneratorOctaves3D;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.bukkit.Material.AIR;
import static org.bukkit.Material.BEDROCK;
import static org.bukkit.Material.BROWN_MUSHROOM;
import static org.bukkit.Material.GRAVEL;
import static org.bukkit.Material.LAVA;
import static org.bukkit.Material.NETHERRACK;
import static org.bukkit.Material.RED_MUSHROOM;
import static org.bukkit.Material.SOUL_SAND;
import static org.bukkit.Material.STATIONARY_LAVA;

/**
 * Alpha 1.2.3_02 nether ("hell") terrain generator for the 1.12.2 chunk API.
 *
 * <p>Port of {@code ChunkProviderHell} (Alpha 1.2.3_02) / {@code ChunkProviderHell173} (1.20.1
 * build). Everything below is kept numerically identical to the original; only the block access
 * layer changed (Beta {@code byte[]} indices -&gt; {@link ChunkGenerator.ChunkData}).</p>
 *
 * <h2>Terrain</h2>
 * <ul>
 *   <li>density grid: 4 x 4 cells horizontally, 17 vertically, 5 x 5 x 17 samples, each cell
 *       interpolated to 4 x 4 x 8 blocks;</li>
 *   <li>7 noise generators, in construction order 16 / 16 / 8 / 4 / 4 / 10 / 16 octaves (the seed
 *       sequence matters, so the order is not cosmetic);</li>
 *   <li>noise scales 684.412 / 2053.236; the four samplings use (1,0,1), (100,0,100),
 *       (684.412/80, 2053.236/60, 684.412/80) and (684.412, 2053.236, 684.412) twice;</li>
 *   <li>cosine taper {@code cos(i * PI * 6 / lenY) * 2}, folded back above {@code lenY / 2}, and
 *       pushed down by {@code (4 - i)^3 * 10} below i=4;</li>
 *   <li>{@code y < 32} is a lava sea, above that netherrack wherever the density is positive.</li>
 * </ul>
 *
 * <h2>Surface</h2>
 * <ul>
 *   <li>{@code b0 = 64}: the soul sand / gravel band is {@code y in [b0-4, b0+1]} i.e. 60..65;</li>
 *   <li>below {@code b0}, a column that would become air becomes lava instead;</li>
 *   <li>bedrock roof {@code y >= 127 - nextInt(5)} and floor {@code y <= 0 + nextInt(5)}.</li>
 * </ul>
 *
 * <h2>Decoration order (random consumption must stay exactly like this)</h2>
 * <ol>
 *   <li>8 x lava falls, y = {@code nextInt(120) + 4}</li>
 *   <li>1..10 x fire, same y range</li>
 *   <li>0..9 x glowstone cluster 1, same y range</li>
 *   <li>10 x glowstone cluster 2, y = {@code nextInt(128)}</li>
 *   <li>brown mushroom, y = {@code nextInt(128)}</li>
 *   <li>red mushroom, y = {@code nextInt(128)}</li>
 * </ol>
 *
 * <h2>Routing</h2>
 * <p>The provider is used for every world whose environment is {@link World.Environment#NETHER},
 * no matter which generator id {@code bukkit.yml} asked for; {@link Generator#initWorld(World)}
 * performs that switch. It can also be selected explicitly with the ids {@code hell} /
 * {@code nether}. See {@link #ensureInitialized(World)} for how a provider that was created before
 * the {@link World} existed gets initialised.</p>
 */
public class ChunkProviderHell extends ChunkProviderGenerate {

    /** Alpha {@code byte var4 = 4}: horizontal density cells per chunk. */
    private static final int HORIZONTAL_CELLS = 4;
    /** Alpha {@code byte var5 = 32}: everything below this y is lava. */
    private static final int LAVA_LEVEL = 32;
    /** Alpha {@code byte var4 = 64} of {@code func_4058_b}: soul sand / gravel band centre. */
    private static final int SURFACE_LEVEL = 64;
    /** The Beta chunk format is 16 x 16 x 128. */
    private static final int CHUNK_HEIGHT = 128;

    private Random random;

    /** Octave construction order: 16, 16, 8, 4, 4, 10, 16 (Alpha field_4169_i .. field_4176_b). */
    private NoiseGeneratorOctaves3D terrainNoise2Generator;
    private NoiseGeneratorOctaves3D terrainNoise3Generator;
    private NoiseGeneratorOctaves3D terrainNoise1Generator;
    private NoiseGeneratorOctaves3D sandAndGravelNoiseGenerator;
    private NoiseGeneratorOctaves3D heightNoiseGenerator;
    private NoiseGeneratorOctaves3D terrainNoise4Generator;
    private NoiseGeneratorOctaves3D terrainNoise5Generator;

    private World world;
    private ISimpleWorld simpleWorld;

    private double[] terrainNoise;
    private double[] soulSandNoise = new double[256];
    private double[] gravelNoise = new double[256];
    private double[] heightNoise = new double[256];
    private double[] terrainNoise1;
    private double[] terrainNoise2;
    private double[] terrainNoise3;
    private double[] terrainNoise4;
    private double[] terrainNoise5;

    private final MapGenCavesHellOld caveGenerator = new MapGenCavesHellOld();

    private List<BlockPopulator> populators = Collections.emptyList();
    private boolean initialized;

    public ChunkProviderHell(WorldConfig config, Generator plugin) {
        super(config, plugin);
    }

    @Override
    public void init(World world, WorldChunkManagerOld wcm) {
        this.world = world;
        this.wcm = wcm;
        this.simpleWorld = new BukkitSimpleWorldImpl(world);

        this.prepare(new Random(world.getSeed()), this.getConfig().nofarlands);

        List<BlockPopulator> list = new ArrayList<BlockPopulator>(1);
        list.add(new HellPopulator());
        this.populators = list;

        this.initialized = true;
    }

    /**
     * Creates the seven noise generators, in the same order as the Alpha constructor (16, 16, 8, 4,
     * 4, 10, 16 - the seed sequence matters, so the order is not cosmetic).
     *
     * <p>Split out from {@link #init} so the terrain maths can be exercised without a {@link World}
     * (see {@code probe/probe/HellProbe.java}).</p>
     */
    public void prepare(Random random, boolean nofarlands) {
        this.random = random;
        this.terrainNoise2Generator = new NoiseGeneratorOctaves3D(random, 16, nofarlands);
        this.terrainNoise3Generator = new NoiseGeneratorOctaves3D(random, 16, nofarlands);
        this.terrainNoise1Generator = new NoiseGeneratorOctaves3D(random, 8, nofarlands);
        this.sandAndGravelNoiseGenerator = new NoiseGeneratorOctaves3D(random, 4, nofarlands);
        this.heightNoiseGenerator = new NoiseGeneratorOctaves3D(random, 4, nofarlands);
        this.terrainNoise4Generator = new NoiseGeneratorOctaves3D(random, 10, nofarlands);
        this.terrainNoise5Generator = new NoiseGeneratorOctaves3D(random, 16, nofarlands);
    }

    /**
     * Makes sure this provider is set up, no matter which entry point came first.
     *
     * <p>Two ways to get here:</p>
     * <ol>
     *   <li>the provider was returned by {@code getDefaultWorldGenerator} for a nether world and
     *       {@link Generator#initWorld(World)} already called {@link #init};</li>
     *   <li>the provider was created directly for the generator id {@code hell} and nobody called
     *       {@code init} yet - then {@code initWorld} is asked to do it, and if that does not know
     *       the world (non-plugin world) a fixed HELL chunk manager is used directly.</li>
     * </ol>
     */
    private void ensureInitialized(World world) {
        if (this.initialized) {
            return;
        }
        Generator plugin = this.getPlugin();
        if (plugin != null) {
            plugin.initWorld(world);
        }
        if (!this.initialized) {
            this.init(world, Generator.createHellChunkManager(world));
        }
    }

    /** The decoration chain, exposed for the routing wrapper in {@link ChunkProviderGenerate}. */
    public List<BlockPopulator> getPopulators() {
        return Collections.unmodifiableList(this.populators);
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World w) {
        this.ensureInitialized(w);
        return this.getPopulators();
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
        this.ensureInitialized(world);

        ChunkData terrain = this.createChunkData(world);

        this.generateTerrain(chunkX, chunkZ, terrain);
        // The cave carver re-seeds its own random from the world seed, exactly like MapGenBase.
        this.caveGenerator.generate(world, chunkX, chunkZ, terrain);

        for (int z = 0; z < 16; ++z) {
            for (int x = 0; x < 16; ++x) {
                biomeGrid.setBiome(x, z, Biome.HELL);
            }
        }

        return terrain;
    }

    /**
     * Bare terrain plus surface, no caves. Also the entry point of the offline probe, which is why
     * it does not need a {@link World}.
     */
    public void generateTerrain(int chunkX, int chunkZ, ChunkData terrain) {
        // Alpha: this.field_4170_h.setSeed(chunkX * 341873128712L + chunkZ * 132897987541L)
        this.random.setSeed((long) chunkX * 341873128712L + (long) chunkZ * 132897987541L);

        this.generateBareTerrain(chunkX, chunkZ, terrain);
        this.generateBiomeTerrain(chunkX, chunkZ, terrain);
    }

    /** Diagnostic accessor: the raw density field of the last chunk. */
    public double[] lastDensityField() {
        return this.terrainNoise;
    }

    /** {@code ChunkProviderHell.func_4059_a}: density field to lava / netherrack. */
    private void generateBareTerrain(int chunkX, int chunkZ, ChunkData chunkData) {
        final int xCells = HORIZONTAL_CELLS;
        final int yCells = 17;
        final int xLen = xCells + 1;
        final int zLen = xCells + 1;

        this.terrainNoise = this.generateTerrainNoise(this.terrainNoise,
                chunkX * xCells, 0, chunkZ * xCells, xLen, yCells, zLen);

        for (int xCell = 0; xCell < xCells; ++xCell) {
            for (int zCell = 0; zCell < xCells; ++zCell) {
                for (int yCell = 0; yCell < 16; ++yCell) {
                    final double d0 = 0.125D;
                    double d1 = this.terrainNoise[((xCell + 0) * zLen + zCell + 0) * yCells + yCell + 0];
                    double d2 = this.terrainNoise[((xCell + 0) * zLen + zCell + 1) * yCells + yCell + 0];
                    double d3 = this.terrainNoise[((xCell + 1) * zLen + zCell + 0) * yCells + yCell + 0];
                    double d4 = this.terrainNoise[((xCell + 1) * zLen + zCell + 1) * yCells + yCell + 0];
                    double d5 = (this.terrainNoise[((xCell + 0) * zLen + zCell + 0) * yCells + yCell + 1] - d1) * d0;
                    double d6 = (this.terrainNoise[((xCell + 0) * zLen + zCell + 1) * yCells + yCell + 1] - d2) * d0;
                    double d7 = (this.terrainNoise[((xCell + 1) * zLen + zCell + 0) * yCells + yCell + 1] - d3) * d0;
                    double d8 = (this.terrainNoise[((xCell + 1) * zLen + zCell + 1) * yCells + yCell + 1] - d4) * d0;

                    for (int yStep = 0; yStep < 8; ++yStep) {
                        final double d9 = 0.25D;
                        double d10 = d1;
                        double d11 = d2;
                        double d12 = (d3 - d1) * d9;
                        double d13 = (d4 - d2) * d9;

                        for (int xStep = 0; xStep < 4; ++xStep) {
                            int index = xStep + xCell * 4 << 11 | 0 + zCell * 4 << 7 | yCell * 8 + yStep;
                            final int zStride = 128;
                            final double d14 = 0.25D;
                            double d15 = d10;
                            double d16 = (d11 - d10) * d14;

                            for (int zStep = 0; zStep < 4; ++zStep) {
                                Material material = AIR;

                                if (yCell * 8 + yStep < LAVA_LEVEL) {
                                    // Alpha uses Block.lavaMoving (Material.LAVA) and the 1.20.1
                                    // port uses SOURCE_LAVA. 1.12.2 still has both ids, and the
                                    // flowing one can decay when it is not connected to a source,
                                    // so the stable source variant is used here - same visible
                                    // result as the modern single LAVA block, and the same
                                    // convention the b173 overworld uses for its oceans.
                                    material = STATIONARY_LAVA;
                                }

                                if (d15 > 0.0D) {
                                    material = NETHERRACK;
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

    /** {@code ChunkProviderHell.func_4058_b}: bedrock shell, soul sand / gravel band, lava fill. */
    private void generateBiomeTerrain(int chunkX, int chunkZ, ChunkData chunkData) {
        final double d0 = 0.03125D;

        this.soulSandNoise = this.sandAndGravelNoiseGenerator.generateNoiseArray(this.soulSandNoise,
                (double) (chunkX * 16), (double) (chunkZ * 16), 0.0D, 16, 16, 1, d0, d0, 1.0D);
        // Alpha really does pass chunkZ*16 as X and chunkX*16 as Z on this line - the opposite of
        // the soul sand line above. The 1.20.1 port keeps that order, so this does too.
        this.gravelNoise = this.sandAndGravelNoiseGenerator.generateNoiseArray(this.gravelNoise,
                (double) (chunkZ * 16), 109.0134D, (double) (chunkX * 16), 16, 1, 16, d0, 1.0D, d0);
        this.heightNoise = this.heightNoiseGenerator.generateNoiseArray(this.heightNoise,
                (double) (chunkX * 16), (double) (chunkZ * 16), 0.0D, 16, 16, 1, d0 * 2.0D, d0 * 2.0D, d0 * 2.0D);

        for (int k = 0; k < 16; ++k) {
            for (int l = 0; l < 16; ++l) {
                boolean soulSand = this.soulSandNoise[k + l * 16] + this.random.nextDouble() * 0.2D > 0.0D;
                boolean gravel = this.gravelNoise[k + l * 16] + this.random.nextDouble() * 0.2D > 0.0D;
                int depth = (int) (this.heightNoise[k + l * 16] / 3.0D + 3.0D
                        + this.random.nextDouble() * 0.25D);
                int remaining = -1;
                Material top = NETHERRACK;
                Material filler = NETHERRACK;

                for (int y = CHUNK_HEIGHT - 1; y >= 0; --y) {
                    int index = (l * 16 + k) * 128 + y;

                    if (y >= CHUNK_HEIGHT - 1 - this.random.nextInt(5)) {
                        setBlock(chunkData, index, BEDROCK);
                    } else if (y <= 0 + this.random.nextInt(5)) {
                        setBlock(chunkData, index, BEDROCK);
                    } else {
                        Material current = getBlock(chunkData, index);

                        if (current == AIR) {
                            remaining = -1;
                        } else if (current == NETHERRACK) {
                            if (remaining == -1) {
                                if (depth <= 0) {
                                    top = AIR;
                                    filler = NETHERRACK;
                                } else if (y >= SURFACE_LEVEL - 4 && y <= SURFACE_LEVEL + 1) {
                                    top = NETHERRACK;
                                    filler = NETHERRACK;

                                    if (gravel) {
                                        top = GRAVEL;
                                    }

                                    if (gravel) {
                                        filler = NETHERRACK;
                                    }

                                    if (soulSand) {
                                        top = SOUL_SAND;
                                    }

                                    if (soulSand) {
                                        filler = SOUL_SAND;
                                    }
                                }

                                if (y < SURFACE_LEVEL && top == AIR) {
                                    // Same reasoning as the y < 32 fill above.
                                    top = STATIONARY_LAVA;
                                }

                                remaining = depth;

                                if (y >= SURFACE_LEVEL - 1) {
                                    setBlock(chunkData, index, top);
                                } else {
                                    setBlock(chunkData, index, filler);
                                }
                            } else if (remaining > 0) {
                                --remaining;
                                setBlock(chunkData, index, filler);
                            }
                        }
                    }
                }
            }
        }
    }

    /** {@code ChunkProviderHell.func_4057_a}. */
    private double[] generateTerrainNoise(double[] noise, int startX, int startY, int startZ,
                                          int lenX, int lenY, int lenZ) {
        if (noise == null) {
            noise = new double[lenX * lenY * lenZ];
        }

        final double d0 = 684.412D;
        final double d1 = 2053.236D;

        this.terrainNoise4 = this.terrainNoise4Generator.generateNoiseArray(this.terrainNoise4,
                (double) startX, (double) startY, (double) startZ, lenX, 1, lenZ,
                1.0D, 0.0D, 1.0D);
        this.terrainNoise5 = this.terrainNoise5Generator.generateNoiseArray(this.terrainNoise5,
                (double) startX, (double) startY, (double) startZ, lenX, 1, lenZ,
                100.0D, 0.0D, 100.0D);
        this.terrainNoise1 = this.terrainNoise1Generator.generateNoiseArray(this.terrainNoise1,
                (double) startX, (double) startY, (double) startZ, lenX, lenY, lenZ,
                d0 / 80.0D, d1 / 60.0D, d0 / 80.0D);
        this.terrainNoise2 = this.terrainNoise2Generator.generateNoiseArray(this.terrainNoise2,
                (double) startX, (double) startY, (double) startZ, lenX, lenY, lenZ,
                d0, d1, d0);
        this.terrainNoise3 = this.terrainNoise3Generator.generateNoiseArray(this.terrainNoise3,
                (double) startX, (double) startY, (double) startZ, lenX, lenY, lenZ,
                d0, d1, d0);

        int densityIndex = 0;
        int horizontalIndex = 0;
        double[] cosine = new double[lenY];

        int i;
        for (i = 0; i < lenY; ++i) {
            cosine[i] = Math.cos((double) i * Math.PI * 6.0D / (double) lenY) * 2.0D;
            double folded = (double) i;

            if (i > lenY / 2) {
                folded = (double) (lenY - 1 - i);
            }

            if (folded < 4.0D) {
                folded = 4.0D - folded;
                cosine[i] -= folded * folded * folded * 10.0D;
            }
        }

        for (i = 0; i < lenX; ++i) {
            for (int k = 0; k < lenZ; ++k) {
                double d3 = (this.terrainNoise4[horizontalIndex] + 256.0D) / 512.0D;

                if (d3 > 1.0D) {
                    d3 = 1.0D;
                }

                // Alpha declares this as 0.0 and never assigns it; the loop below that uses it is
                // dead code in the original as well. Kept so the structure stays recognisable.
                double d4 = 0.0D;
                double d5 = this.terrainNoise5[horizontalIndex] / 8000.0D;

                if (d5 < 0.0D) {
                    d5 = -d5;
                }

                d5 = d5 * 3.0D - 3.0D;

                if (d5 < 0.0D) {
                    d5 /= 2.0D;

                    if (d5 < -1.0D) {
                        d5 = -1.0D;
                    }

                    d5 /= 1.4D;
                    d5 /= 2.0D;
                    d3 = 0.0D;
                } else {
                    if (d5 > 1.0D) {
                        d5 = 1.0D;
                    }

                    d5 /= 6.0D;
                }

                d3 += 0.5D;
                d5 = d5 * (double) lenY / 16.0D;
                ++horizontalIndex;

                for (int k2 = 0; k2 < lenY; ++k2) {
                    double d6 = 0.0D;
                    double d7 = cosine[k2];
                    double d8 = this.terrainNoise2[densityIndex] / 512.0D;
                    double d9 = this.terrainNoise3[densityIndex] / 512.0D;
                    double d10 = (this.terrainNoise1[densityIndex] / 10.0D + 1.0D) / 2.0D;

                    if (d10 < 0.0D) {
                        d6 = d8;
                    } else if (d10 > 1.0D) {
                        d6 = d9;
                    } else {
                        d6 = d8 + (d9 - d8) * d10;
                    }

                    d6 -= d7;

                    double d11;
                    if (k2 > lenY - 4) {
                        d11 = (double) ((float) (k2 - (lenY - 4)) / 3.0F);
                        d6 = d6 * (1.0D - d11) + -10.0D * d11;
                    }

                    if ((double) k2 < d4) {
                        d11 = (d4 - (double) k2) / 4.0D;

                        if (d11 < 0.0D) {
                            d11 = 0.0D;
                        }

                        if (d11 > 1.0D) {
                            d11 = 1.0D;
                        }

                        d6 = d6 * (1.0D - d11) + -10.0D * d11;
                    }

                    noise[densityIndex] = d6;
                    ++densityIndex;
                }
            }
        }

        return noise;
    }

    /**
     * The nether has no sand at y &gt;= 63 to find, so the inherited spawn search would spin
     * forever. The real spawn comes from {@link #getFixedSpawnLocation(World, Random)}.
     */
    @Override
    public boolean canSpawn(World world, int x, int z) {
        return true;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        // The automatic "highest block" search would land on the bedrock roof (y ~127), so look for
        // the first standable spot below it - the same scan the 1.20.1 build does. At this point the
        // world is fully constructed (the server calls this right before generating the spawn
        // chunks), so reading blocks is safe.
        for (int y = 100; y > 8; --y) {
            Material floor = world.getBlockAt(0, y - 1, 0).getType();

            if (floor != AIR && floor != LAVA && floor != STATIONARY_LAVA && floor != BEDROCK
                    && world.getBlockAt(0, y, 0).isEmpty()
                    && world.getBlockAt(0, y + 1, 0).isEmpty()) {
                return new Location(world, 0.5D, y, 0.5D);
            }
        }

        // Fallback for the rare column that is all lava / bedrock: a mid-height spawn, the vanilla
        // spawn correction takes it from there.
        return new Location(world, 0.5D, 48.0D, 0.5D);
    }

    /**
     * The Alpha {@code populate()} chain for one chunk, in the original order.
     *
     * <p>Public so the offline probe can drive it; the production caller is
     * {@link HellPopulator}. Alpha used the provider's single {@code Random} without re-seeding it,
     * so its output was not reproducible; {@link HellPopulator} therefore passes a per-chunk
     * re-seeded random, but the number of draws below is exactly the original one.</p>
     */
    public void decorate(ISimpleWorld blocks, Random random, int chunkX, int chunkZ) {
        int baseX = chunkX * 16;
        int baseZ = chunkZ * 16;

        int count;
        int x;
        int y;
        int z;

        // 8 lava falls. Material.STATIONARY_LAVA is Alpha's Block.lavaStill.
        for (count = 0; count < 8; ++count) {
            x = baseX + random.nextInt(16) + 8;
            y = random.nextInt(120) + 4;
            z = baseZ + random.nextInt(16) + 8;
            (new WorldGenHellLavaOld(STATIONARY_LAVA)).generate(blocks, random, x, y, z);
        }

        count = random.nextInt(random.nextInt(10) + 1) + 1;

        for (int i = 0; i < count; ++i) {
            x = baseX + random.nextInt(16) + 8;
            y = random.nextInt(120) + 4;
            z = baseZ + random.nextInt(16) + 8;
            (new WorldGenFireOld()).generate(blocks, random, x, y, z);
        }

        count = random.nextInt(random.nextInt(10) + 1);

        for (int i = 0; i < count; ++i) {
            x = baseX + random.nextInt(16) + 8;
            y = random.nextInt(120) + 4;
            z = baseZ + random.nextInt(16) + 8;
            // Alpha calls WorldGenLightStone1 here and WorldGenLightStone2 in the fixed loop
            // below; the two classes are identical, so this is nominal only.
            (new WorldGenLightStone1Old()).generate(blocks, random, x, y, z);
        }

        for (int i = 0; i < 10; ++i) {
            x = baseX + random.nextInt(16) + 8;
            y = random.nextInt(128);
            z = baseZ + random.nextInt(16) + 8;
            (new WorldGenLightStone2Old()).generate(blocks, random, x, y, z);
        }

        if (random.nextInt(1) == 0) {
            x = baseX + random.nextInt(16) + 8;
            y = random.nextInt(128);
            z = baseZ + random.nextInt(16) + 8;
            (new WorldGenHellMushroomOld(BROWN_MUSHROOM)).generate(blocks, random, x, y, z);
        }

        if (random.nextInt(1) == 0) {
            x = baseX + random.nextInt(16) + 8;
            y = random.nextInt(128);
            z = baseZ + random.nextInt(16) + 8;
            (new WorldGenHellMushroomOld(RED_MUSHROOM)).generate(blocks, random, x, y, z);
        }
    }

    /**
     * The whole Alpha nether decoration chain in one {@link BlockPopulator}.
     *
     * <p>Alpha used the provider's single {@code Random} without re-seeding it, so its output was
     * not reproducible; like the 1.20.1 build, this re-seeds per chunk with the standard
     * {@code worldSeed / chunkX / chunkZ} formula (the same one
     * {@link PopulatorState#forChunk} uses) and then runs {@link #decorate}.</p>
     */
    private final class HellPopulator extends BlockPopulator {

        private int lastKnownX = Integer.MIN_VALUE;
        private int lastKnownZ = Integer.MAX_VALUE;

        @Override
        public void populate(World world, Random ignoreRandom, Chunk chunk) {
            // Bukkit may call a populator again for the same chunk; do not run the chain twice.
            if (chunk.getX() == this.lastKnownX && chunk.getZ() == this.lastKnownZ) {
                return;
            }
            this.lastKnownX = chunk.getX();
            this.lastKnownZ = chunk.getZ();

            Random random = new Random(world.getSeed());
            long randX = (random.nextLong() / 2L) * 2L + 1L;
            long randZ = (random.nextLong() / 2L) * 2L + 1L;
            random.setSeed((long) chunk.getX() * randX + (long) chunk.getZ() * randZ ^ world.getSeed());

            ChunkProviderHell.this.decorate(ChunkProviderHell.this.simpleWorld, random,
                    chunk.getX(), chunk.getZ());
        }

        @Override
        public String toString() {
            return "AlphaNetherPopulator";
        }
    }
}
