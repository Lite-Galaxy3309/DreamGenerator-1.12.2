package com.github.barteks2x.b173gen.oldgen;

import com.github.barteks2x.b173gen.ISimpleWorld;
import com.github.barteks2x.b173gen.generator.WorldGenerator173;
import org.bukkit.Material;

import java.util.Random;

import static org.bukkit.Material.NETHERRACK;

/**
 * Alpha 1.2.3_02 {@code WorldGenHellLava}: the little lava falls hanging under netherrack.
 *
 * <p>Ported unchanged. It consumes no random numbers, so its position in the populate chain only
 * matters for the block edits.</p>
 */
public class WorldGenHellLavaOld implements WorldGenerator173 {

    private final Material block;

    public WorldGenHellLavaOld(Material block) {
        this.block = block;
    }

    @Override
    public boolean generate(ISimpleWorld world, Random random, int x, int y, int z) {
        if (world.getType(x, y + 1, z) != NETHERRACK) {
            return false;
        } else if (!world.isEmpty(x, y, z) && world.getType(x, y, z) != NETHERRACK) {
            return false;
        } else {
            int netherrackNeighbours = 0;

            if (world.getType(x - 1, y, z) == NETHERRACK) {
                ++netherrackNeighbours;
            }
            if (world.getType(x + 1, y, z) == NETHERRACK) {
                ++netherrackNeighbours;
            }
            if (world.getType(x, y, z - 1) == NETHERRACK) {
                ++netherrackNeighbours;
            }
            if (world.getType(x, y, z + 1) == NETHERRACK) {
                ++netherrackNeighbours;
            }
            if (world.getType(x, y - 1, z) == NETHERRACK) {
                ++netherrackNeighbours;
            }

            int airNeighbours = 0;

            if (world.isEmpty(x - 1, y, z)) {
                ++airNeighbours;
            }
            if (world.isEmpty(x + 1, y, z)) {
                ++airNeighbours;
            }
            if (world.isEmpty(x, y, z - 1)) {
                ++airNeighbours;
            }
            if (world.isEmpty(x, y, z + 1)) {
                ++airNeighbours;
            }
            if (world.isEmpty(x, y - 1, z)) {
                ++airNeighbours;
            }

            if (netherrackNeighbours == 4 && airNeighbours == 1) {
                // setType applies physics, which is what makes the lava fall (Alpha calls updateTick
                // on the placed block for the same reason).
                world.setType(x, y, z, this.block);
            }

            return true;
        }
    }
}
