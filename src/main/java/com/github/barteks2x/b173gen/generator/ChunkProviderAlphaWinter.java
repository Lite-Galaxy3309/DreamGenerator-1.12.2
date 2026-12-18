package com.github.barteks2x.b173gen.generator;

import com.github.barteks2x.b173gen.Generator;
import com.github.barteks2x.b173gen.config.WorldConfig;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Alpha v1.0.4 "winter mode" ({@code alpha_winter}) sea surface.
 *
 * <h2>Source</h2>
 * <p>{@code Alpha 1.0.4/src/net/minecraft/src/ChunkProviderGenerate.java} line 78 fills the ocean
 * like this:</p>
 * <pre>
 * if (y &lt; 64) {
 *     if (this.worldObj.snowCovered &amp;&amp; y &gt;= 63) {   // top layer of the sea
 *         block = Block.ice;
 *     } else {
 *         block = Block.waterStill;
 *     }
 * }
 * </pre>
 * <p>So only the topmost sea layer (y = 63) is ice; below it is still water, and lakes whose
 * surface is at another y are not frozen. The 1.20.1 build implements this in
 * {@code ChunkProviderAlphaWinter173#freezeSeaSurface}, after the chunk has been populated.</p>
 *
 * <h2>Why a subclass is needed</h2>
 * <p>The 1.12.2 terrain code ({@link ChunkProviderGenerate#generateTerrain}) already freezes
 * y = 63 where the <b>temperature noise</b> is below 0.5 - that is plain Beta 1.7.3 behaviour.
 * The Alpha winter world deliberately leaves the temperature noise untouched (it has to, the
 * terrain must stay identical to {@code b173}), so the warm half of the map keeps liquid water at
 * y = 63. Alpha's {@code snowCovered} is a global flag, not a biome test, so here the whole
 * y = 63 water layer is replaced, exactly like the 1.20.1 port.</p>
 *
 * <h2>Two injection points</h2>
 * <ol>
 *   <li>{@link #generateChunkData} - the water written by the terrain generator itself. Runs for
 *       every chunk, before decoration, and writes into the {@code ChunkData} so no block physics
 *       are triggered at all.</li>
 *   <li>{@link #getDefaultPopulators} - one last {@link WinterSeaIcePopulator}. In 1.12.2 the
 *       "populate" step is Bukkit's populator chain, not a method of the chunk provider, so this
 *       is the analogue of {@code populateChunk()} calling {@code freezeSeaSurface()} after
 *       {@code super.populateChunk()}. It catches water that {@code WorldGenLakesOld} places at
 *       y = 63 during decoration.</li>
 * </ol>
 */
public class ChunkProviderAlphaWinter extends ChunkProviderGenerate {

    /** Sea level of the old generator: Alpha's {@code var5 = 64}, so the ice is at y = 63. */
    public static final int SEA_LEVEL = 64;
    /** The only y that is frozen. */
    public static final int ICE_Y = SEA_LEVEL - 1;

    public ChunkProviderAlphaWinter(WorldConfig config, Generator plugin) {
        super(config, plugin);
    }

    @Override
    public ChunkData generateChunkData(World world, Random random, int chunkX, int chunkZ, BiomeGrid biomeGrid) {
        final ChunkData data = super.generateChunkData(world, random, chunkX, chunkZ, biomeGrid);
        // A NETHER world routed here has no water; do not touch its terrain at all.
        if (this.getHellProvider() == null) {
            freezeSeaSurface(data);
        }
        return data;
    }

    /**
     * Replace the water of the y = 63 layer with ice inside the chunk data.
     *
     * <p>{@code ChunkData#setBlock} writes into the pending chunk, i.e. no physics, no light
     * updates - the same "set it and forget it" the 1.20.1 build does with
     * {@code BlockAccess#setBlockData(..., false)}. Only this one y is touched: the water below it
     * stays water.</p>
     */
    private static void freezeSeaSurface(ChunkData data) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (isWater(data.getType(x, ICE_Y, z))) {
                    data.setBlock(x, ICE_Y, z, Material.ICE);
                }
            }
        }
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World world) {
        final List<BlockPopulator> base = super.getDefaultPopulators(world);
        if (this.getHellProvider() != null) {
            return base;
        }
        final List<BlockPopulator> populators = new ArrayList<BlockPopulator>(base.size() + 1);
        populators.addAll(base);
        populators.add(new WinterSeaIcePopulator());
        return Collections.unmodifiableList(populators);
    }

    /**
     * 1.12.2 water blocks: {@code STATIONARY_WATER} (id 9) is the source block that the terrain
     * generator writes, {@code WATER} (id 8) is flowing water. Both have to be checked - unlike
     * 1.13+, where {@code Material.WATER} alone covers everything.
     */
    private static boolean isWater(Material type) {
        return type == Material.STATIONARY_WATER || type == Material.WATER;
    }

    /**
     * Last populator of an {@code alpha_winter} chunk: re-freeze y = 63 after decoration.
     *
     * <p>Mirrors {@code ChunkProviderAlphaWinter173#populateChunk}, which freezes <b>after</b>
     * {@code super.populateChunk()} so water placed by the decoration passes (lakes) is included.
     * {@code setType(..., false)} suppresses physics, like the {@code false} flag in the 1.20.1
     * {@code setBlockData} call.</p>
     */
    private static final class WinterSeaIcePopulator extends BlockPopulator {

        @Override
        public void populate(World world, Random random, Chunk chunk) {
            final int startX = chunk.getX() << 4;
            final int startZ = chunk.getZ() << 4;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    final int blockX = startX + x;
                    final int blockZ = startZ + z;
                    if (isWater(world.getBlockAt(blockX, ICE_Y, blockZ).getType())) {
                        world.getBlockAt(blockX, ICE_Y, blockZ).setType(Material.ICE, false);
                    }
                }
            }
        }
    }
}
