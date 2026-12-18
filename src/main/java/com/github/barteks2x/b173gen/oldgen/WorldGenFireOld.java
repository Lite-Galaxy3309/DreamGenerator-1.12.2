package com.github.barteks2x.b173gen.oldgen;

import com.github.barteks2x.b173gen.ISimpleWorld;
import com.github.barteks2x.b173gen.generator.WorldGenerator173;
import org.bukkit.Material;

import java.util.Random;

import static org.bukkit.Material.FIRE;
import static org.bukkit.Material.NETHERRACK;

/**
 * Alpha 1.2.3_02 {@code WorldGenFire}: 64 tries around the given position, placing fire on top of
 * netherrack. Random consumption is exactly the original one (3 + 3 {@code nextInt} per try).
 */
public class WorldGenFireOld implements WorldGenerator173 {

    @Override
    public boolean generate(ISimpleWorld world, Random random, int x, int y, int z) {
        for (int i = 0; i < 64; ++i) {
            int blockX = x + random.nextInt(8) - random.nextInt(8);
            int blockY = y + random.nextInt(4) - random.nextInt(4);
            int blockZ = z + random.nextInt(8) - random.nextInt(8);

            if (world.isEmpty(blockX, blockY, blockZ)
                    && world.getType(blockX, blockY - 1, blockZ) == NETHERRACK) {
                world.setType(blockX, blockY, blockZ, FIRE);
            }
        }

        return true;
    }
}
