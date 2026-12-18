package com.github.barteks2x.b173gen.generator;

import com.github.barteks2x.b173gen.Generator;
import com.github.barteks2x.b173gen.config.WorldConfig;
import com.github.barteks2x.b173gen.oldgen.WorldChunkManagerOld;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.ChunkGenerator;

import java.util.Random;

/**
 * InfDev 20100227-1433 terrain for the 1.12.2 generator API.
 *
 * <p>Port of {@code ChunkProviderInfdev173} from the 1.20.1 build. The algorithm is height map
 * driven: every column gets one height {@code h} from {@link InfdevHeightmap}, then blocks are
 * filled bottom to top.</p>
 *
 * <h2>Aligned with the reference implementation</h2>
 * <ul>
 *   <li>six noise generators 16 / 16 / 8 / 4 / 4 / 5 in the order primary / secondary / high /
 *       low / selector / detail</li>
 *   <li>{@code base = (primary(x*32) - secondary(x*64)) / 512 / 4}</li>
 *   <li>{@code selector = noise(x/4, z/4)}, {@code detail = noise(x/8, z/8) / 8}</li>
 *   <li>selector &gt; 0 takes {@code high(x/3.888889*2) * detail / 4}, otherwise
 *       {@code low(x/3.888889) * detail}</li>
 *   <li>{@code h = (int)(base + 64 + added)}; if {@code selector(x, z) < 0} then
 *       {@code h = h/2<<1}, and {@code +1} if {@code selector(x/5, z/5) < 0}</li>
 *   <li>fill: obsidian border wall, 2% dandelion, grass, stone below {@code h-1}, dirt for the two
 *       surface blocks, water up to y=64</li>
 *   <li><b>no bedrock layer at all</b> - the original has none</li>
 *   <li>pyramids: one per 1024 block region, top face {@code 127 - max(|dx|, |dz|)}, brick only
 *       where the terrain is air or water</li>
 *   <li>single biome (plains), temperature 0.8: no trees, no snow</li>
 * </ul>
 *
 * <h2>Deliberate deviations (same set as the reference)</h2>
 * <ol>
 *   <li><b>Seeding</b> - the original used {@code new Random()} internally and did not seed from the
 *       world, so terrain was different every launch. A modern server needs reproducible chunks, so
 *       every noise generator and the decor/pyramid random are seeded from the world seed.</li>
 *   <li><b>Flowers</b> - the original used global {@code Math.random()}; here the per-chunk decor
 *       random is used instead.</li>
 *   <li><b>Region index</b> - the original used {@code x / 1024} (truncating), which only works in
 *       the positive quadrant; {@link Math#floorDiv(int, int)} is used so the negative half also
 *       gets pyramids.</li>
 *   <li><b>Caves and decoration</b> - 20100227 only has terrain. This provider still runs the
 *       inherited b173 cave carver and the inherited populator chain (ores, lakes, dungeons,
 *       grass, flowers, ...), otherwise the world would be unplayable. Trees do not generate
 *       because the fixed plains biome subtracts 20 from the tree count.</li>
 * </ol>
 *
 * <h2>1.12.2 specifics</h2>
 * <p>Chunk data only covers y 0..127 here, so unlike the 1.20.1 version (which fills y &lt; 0 with
 * lava) there is simply nothing below y=0. Also, the inherited
 * {@link ChunkProviderGenerate#canSpawn(World, int, int)} looks for sand at the surface, and this
 * world has no sand at all, so it is overridden exactly like in {@code ChunkProviderSky} to avoid
 * the endless spawn search.</p>
 */
public class ChunkProviderInfdev extends ChunkProviderGenerate {

    public static final int INFDEV_SEA_LEVEL = InfdevHeightmap.SEA_LEVEL;

    private static final int WORLD_TOP_Y = InfdevHeightmap.WORLD_TOP_Y;

    /** One pyramid per 1024 x 1024 blocks. */
    private static final int PYRAMID_REGION_SIZE = 1024;

    /** 1.12.2 name of the block the original calls "bricks". */
    private static final Material PYRAMID_BLOCK = Material.BRICK;
    private static final Material WALL_BLOCK = Material.OBSIDIAN;
    /** 1.12.2 legacy name of the dandelion. */
    private static final Material FLOWER_BLOCK = Material.YELLOW_FLOWER;

    private final boolean usePyramid = true;
    private final boolean useWall = true;

    private final Random pyramidRandom = new Random(0L);
    private final Random decorRandom = new Random(0L);

    private InfdevHeightmap heightmap;

    public ChunkProviderInfdev(WorldConfig config, Generator plugin) {
        super(config, plugin);
    }

    @Override
    public void init(World world, WorldChunkManagerOld wcm) {
        super.init(world, wcm);
        this.prepare(world.getSeed());
    }

    /**
     * Creates the height sampler. Split out from {@link #init} so the maths can be exercised without
     * a {@link World}.
     */
    public void prepare(long seed) {
        this.heightmap = new InfdevHeightmap(seed, getConfig().nofarlands);
        this.pyramidRandom.setSeed(seed);
        this.decorRandom.setSeed(seed);
    }

    @Override
    public ChunkData generateChunkData(World world, Random random, int chunkX, int chunkZ, BiomeGrid biomeGrid) {
        // A world with the NETHER environment always gets the Alpha nether generator, whatever id
        // this provider was created with (see Generator#initWorld).
        this.ensureEnvironmentRouting(world);
        ChunkProviderHell hell = this.getHellProvider();
        if (hell != null) {
            return hell.generateChunkData(world, random, chunkX, chunkZ, biomeGrid);
        }

        if (this.heightmap == null) {
            // Defensive: if a chunk is requested before init() ran (should not happen, initWorld is
            // called from getDefaultPopulators and WorldInitEvent), set everything up from the seed.
            this.prepare(world.getSeed());
        }

        ChunkData terrain = this.createChunkData(world);

        // InfDev has no biomes. One fixed biome for the whole world.
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                biomeGrid.setBiome(localX, localZ, Biome.PLAINS);
            }
        }

        this.generateHeightmapTerrain(chunkX, chunkZ, terrain);

        // Inherited b173 cave carver; it only replaces stone / dirt / grass, so grass surfaces and
        // the brick pyramids stay intact.
        this.generateCaves(chunkX, chunkZ, terrain);

        return terrain;
    }

    /** Fills one chunk from the height map (bare terrain; biome surface is part of the fill). */
    public void generateHeightmapTerrain(int chunkX, int chunkZ, ChunkData terrain) {
        double[] scratch = new double[1];
        int[] heights = new int[256];

        int startX = chunkX << 4;
        int startZ = chunkZ << 4;

        int index = 0;
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                heights[index++] = this.heightmap.sample(scratch, startX + localX, startZ + localZ);
            }
        }

        this.decorRandom.setSeed((long) chunkX * 341873128712L + (long) chunkZ * 132897987541L);

        for (int localX = 0; localX < 16; localX++) {
            int x = startX + localX;
            int regionX = Math.floorDiv(x, PYRAMID_REGION_SIZE);

            for (int localZ = 0; localZ < 16; localZ++) {
                int z = startZ + localZ;
                int regionZ = Math.floorDiv(z, PYRAMID_REGION_SIZE);
                int height = heights[localX * 16 + localZ];

                // The pyramid top is the same for the whole column; the original recomputed it for
                // every y (seeding the random each time), which is equivalent.
                int pyramidTop = this.usePyramid
                        ? this.pyramidTop(regionX, regionZ, x, z, height)
                        : Integer.MIN_VALUE;

                boolean wallColumn = this.useWall && (x == 0 || z == 0);

                for (int y = 0; y < WORLD_TOP_Y; y++) {
                    Material block;

                    if (wallColumn && y <= height + 2) {
                        block = WALL_BLOCK;
                    } else if (y == height + 1 && height >= INFDEV_SEA_LEVEL
                            && this.decorRandom.nextDouble() < 0.02D) {
                        block = FLOWER_BLOCK;
                    } else if (y == height && height >= INFDEV_SEA_LEVEL) {
                        block = Material.GRASS;
                    } else if (y <= height - 2) {
                        block = Material.STONE;
                    } else if (y <= height) {
                        block = Material.DIRT;
                    } else if (y <= INFDEV_SEA_LEVEL) {
                        block = Material.STATIONARY_WATER;
                    } else {
                        block = Material.AIR;
                    }

                    if (this.usePyramid && y <= pyramidTop
                            && (block == Material.AIR || block == Material.STATIONARY_WATER)) {
                        block = PYRAMID_BLOCK;
                    }

                    if (block != Material.AIR) {
                        terrain.setBlock(localX, y, localZ, block);
                    }
                }
            }
        }
    }

    /**
     * Top face of the pyramid that covers column (x, z).
     *
     * <p>{@code Math.floorDiv} for the region index: the original's truncating division made the
     * negative half of the world pyramid-less.</p>
     */
    private int pyramidTop(int regionX, int regionZ, int x, int z, int height) {
        // Integer arithmetic on purpose, the original seeds with `regionX + regionZ * 13871`.
        this.pyramidRandom.setSeed(regionX + regionZ * 13871);

        int baseX = regionX * PYRAMID_REGION_SIZE + PYRAMID_REGION_SIZE / 8
                + this.pyramidRandom.nextInt(PYRAMID_REGION_SIZE / 2);
        int baseZ = regionZ * PYRAMID_REGION_SIZE + PYRAMID_REGION_SIZE / 8
                + this.pyramidRandom.nextInt(PYRAMID_REGION_SIZE / 2);

        baseX = Math.abs(x - baseX);
        baseZ = Math.abs(z - baseZ);

        int distance = Math.max(baseX, baseZ);
        int top = 127 - distance;
        if (top == 255) {
            top = 1;
        }
        return Math.max(top, height);
    }

    /**
     * The inherited spawn search scans for sand at the surface, and this world has no sand, so it
     * would loop forever. Let the server pick the spawn instead.
     */
    @Override
    public boolean canSpawn(World world, int x, int z) {
        this.ensureEnvironmentRouting(world);
        ChunkProviderHell hell = this.getHellProvider();
        return hell != null ? hell.canSpawn(world, x, z) : true;
    }

    @Override
    public org.bukkit.Location getFixedSpawnLocation(World world, Random random) {
        this.ensureEnvironmentRouting(world);
        ChunkProviderHell hell = this.getHellProvider();
        return hell != null ? hell.getFixedSpawnLocation(world, random) : null;
    }
}
