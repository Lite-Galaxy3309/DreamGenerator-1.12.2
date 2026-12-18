package com.github.barteks2x.b173gen.oldgen;

import com.github.barteks2x.b173gen.ISimpleWorld;
import com.github.barteks2x.b173gen.generator.WorldGenerator173;
import org.bukkit.Material;

import java.util.Random;

import static org.bukkit.Material.BEDROCK;
import static org.bukkit.Material.DIRT;
import static org.bukkit.Material.GLOWSTONE;
import static org.bukkit.Material.GRASS;
import static org.bukkit.Material.GRAVEL;
import static org.bukkit.Material.NETHERRACK;
import static org.bukkit.Material.OBSIDIAN;
import static org.bukkit.Material.SOUL_SAND;
import static org.bukkit.Material.STONE;

/**
 * Mushroom decoration for the nether, from Alpha 1.2.3_02 {@code WorldGenFlowers} with
 * {@code Block.mushroomBrown} / {@code Block.mushroomRed}.
 *
 * <p>The generic {@link WorldGenFlowersOld} cannot be reused: it goes through
 * {@code MinecraftMethods.Block_canPlace}, which for mushrooms requires dirt or grass below (the
 * overworld rule). In the nether the floor is netherrack, and Alpha's {@code BlockMushroom}
 * overrides {@code canBlockStay} with its own rule:</p>
 *
 * <pre>
 * return world.getBlockLightValue(x, y, z) &lt;= 13
 *         &amp;&amp; Block.allowsAttachmentLookup[blockBelow];
 * </pre>
 *
 * <p>{@code allowsAttachmentLookup} is {@code Block#allowsAttachment()}, which is true for normal
 * full blocks (netherrack, soul sand, gravel, bedrock, and also glowstone - {@code BlockLightStone}
 * extends {@code Block}, not {@code BlockBreakable}) and false for fluids, fire, plants, glass and
 * the like. The light check is {@code getLightLevel} (the larger of block and sky light) and it is
 * {@code <= 13}, so glowstone ends up blocking mushrooms through its light level rather than
 * through the attachment rule.</p>
 *
 * <p>Note the 1.20.1 port uses {@code < 13} here (Alpha has {@code <= 13}); the only difference is
 * a block with exactly light 13.</p>
 *
 * <p>Random consumption is identical to the original: 64 rounds of
 * {@code nextInt(8)}, {@code nextInt(4)}, {@code nextInt(8)} pairs.</p>
 */
public class WorldGenHellMushroomOld implements WorldGenerator173 {

    private final Material block;

    public WorldGenHellMushroomOld(Material block) {
        this.block = block;
    }

    @Override
    public boolean generate(ISimpleWorld world, Random random, int x, int y, int z) {
        for (int i = 0; i < 64; ++i) {
            int blockX = x + random.nextInt(8) - random.nextInt(8);
            int blockY = y + random.nextInt(4) - random.nextInt(4);
            int blockZ = z + random.nextInt(8) - random.nextInt(8);

            if (world.isEmpty(blockX, blockY, blockZ) && canStay(world, blockX, blockY, blockZ)) {
                world.setType(blockX, blockY, blockZ, this.block);
            }
        }

        return true;
    }

    /** Alpha {@code BlockMushroom#canBlockStay}. */
    private static boolean canStay(ISimpleWorld world, int x, int y, int z) {
        int light = Math.max(world.getBlockLight(x, y, z), world.getSkyLight(x, y, z));
        return light <= 13 && allowsAttachment(world.getType(x, y - 1, z));
    }

    /**
     * The subset of {@code Block.allowsAttachmentLookup} that can occur in a generated nether
     * chunk. Note that Alpha's glowstone block extends {@code Block} (not {@code BlockBreakable}),
     * so it does allow attachment - a mushroom on top of glowstone is only prevented by the light
     * check, not by this one. Lava and fire do not allow attachment.
     */
    private static boolean allowsAttachment(Material material) {
        return material == NETHERRACK || material == SOUL_SAND || material == GRAVEL
                || material == BEDROCK || material == GLOWSTONE || material == DIRT
                || material == GRASS || material == STONE || material == OBSIDIAN;
    }
}
