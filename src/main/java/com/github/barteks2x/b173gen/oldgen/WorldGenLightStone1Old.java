package com.github.barteks2x.b173gen.oldgen;

import com.github.barteks2x.b173gen.ISimpleWorld;
import com.github.barteks2x.b173gen.generator.WorldGenerator173;
import org.bukkit.Material;

import java.util.Random;

import static org.bukkit.Material.AIR;
import static org.bukkit.Material.GLOWSTONE;
import static org.bukkit.Material.NETHERRACK;

/**
 * Alpha 1.2.3_02 {@code WorldGenLightStone1}: a glowstone cluster hanging under a netherrack
 * ceiling.
 *
 * <p>1500 tries, each consuming {@code nextInt(8)}, {@code nextInt(12)} and {@code nextInt(8)}; a
 * block is only converted when exactly one of its six neighbours is already glowstone.</p>
 */
public class WorldGenLightStone1Old implements WorldGenerator173 {

    @Override
    public boolean generate(ISimpleWorld world, Random random, int x, int y, int z) {
        if (!world.isEmpty(x, y, z)) {
            return false;
        } else if (world.getType(x, y + 1, z) != NETHERRACK) {
            return false;
        } else {
            world.setType(x, y, z, GLOWSTONE);

            for (int i = 0; i < 1500; ++i) {
                int blockX = x + random.nextInt(8) - random.nextInt(8);
                int blockY = y - random.nextInt(12);
                int blockZ = z + random.nextInt(8) - random.nextInt(8);

                if (world.isEmpty(blockX, blockY, blockZ)) {
                    int glowstoneNeighbours = 0;

                    for (int side = 0; side < 6; ++side) {
                        Material neighbour = AIR;

                        if (side == 0) {
                            neighbour = world.getType(blockX - 1, blockY, blockZ);
                        }
                        if (side == 1) {
                            neighbour = world.getType(blockX + 1, blockY, blockZ);
                        }
                        if (side == 2) {
                            neighbour = world.getType(blockX, blockY - 1, blockZ);
                        }
                        if (side == 3) {
                            neighbour = world.getType(blockX, blockY + 1, blockZ);
                        }
                        if (side == 4) {
                            neighbour = world.getType(blockX, blockY, blockZ - 1);
                        }
                        if (side == 5) {
                            neighbour = world.getType(blockX, blockY, blockZ + 1);
                        }

                        if (neighbour == GLOWSTONE) {
                            ++glowstoneNeighbours;
                        }
                    }

                    if (glowstoneNeighbours == 1) {
                        world.setType(blockX, blockY, blockZ, GLOWSTONE);
                    }
                }
            }

            return true;
        }
    }
}
