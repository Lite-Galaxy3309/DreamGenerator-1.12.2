package com.github.barteks2x.b173gen.oldgen;

import com.github.barteks2x.b173gen.WorldGenBaseOld;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;

import java.util.Random;

import static com.github.barteks2x.b173gen.oldgen.MathHelper.cos;
import static com.github.barteks2x.b173gen.oldgen.MathHelper.floor;
import static com.github.barteks2x.b173gen.oldgen.MathHelper.sin;
import static org.bukkit.Material.AIR;
import static org.bukkit.Material.DIRT;
import static org.bukkit.Material.GRASS;
import static org.bukkit.Material.LAVA;
import static org.bukkit.Material.NETHERRACK;
import static org.bukkit.Material.STATIONARY_LAVA;

/**
 * Cave carver for the Alpha 1.2.3_02 nether ("hell") dimension.
 *
 * <p>Direct port of {@code MapGenCavesHell} from Alpha 1.2.3_02, line by line, including the
 * parts that look like bugs:</p>
 *
 * <ul>
 *   <li>{@code offset} is 8 chunks, so a chunk's caves depend on a 17 x 17 chunk area;</li>
 *   <li>every tunnel derives its own random from {@code new Random(parentRandom.nextLong())}, and
 *       branch tunnels derive theirs from the parent tunnel's random - one call out of order and
 *       the whole cave system changes;</li>
 *   <li>tunnel radius {@code 1.5 + sin(k * PI / len) * f} (note: {@code f} is multiplied in
 *       float arithmetic and widened to double afterwards, as in the original);</li>
 *   <li>vertical angle {@code f2 *= 0.92F} (steep tunnel) or {@code 0.7F}; horizontal drift
 *       {@code *= 0.75F};</li>
 *   <li>y is clamped to 1..120;</li>
 *   <li>if the scanned shell of the tunnel box contains lava, the whole tunnel is abandoned;</li>
 *   <li>only {@code netherrack / dirt / grass} is carved, and no surface repair is done (the
 *       nether has no grass to restore);</li>
 *   <li>entry count {@code nextInt(nextInt(nextInt(10)+1)+1)}, zeroed when
 *       {@code nextInt(5) != 0}. Those two numbers (10 and 5) are nether specific; the overworld
 *       carver uses 40 and 15;</li>
 *   <li>the entry y is {@code nextInt(128)}, not the overworld's
 *       {@code nextInt(nextInt(120)+8)}.</li>
 * </ul>
 *
 * <p>The block indexing trick below is the same as in the Beta 1.7.3 chunk format:
 * {@code index = x << 11 | z << 7 | y}.</p>
 */
public class MapGenCavesHellOld extends WorldGenBaseOld {

    /** Alpha hard-codes 1.5 as the smallest tunnel radius. */
    private static final double MIN_TUNNEL_RADIUS = 1.5D;

    private static void setBlock(ChunkGenerator.ChunkData data, int index, Material material) {
        data.setBlock(index >>> 11, index & 127, (index >>> 7) & 15, material);
    }

    private static Material getBlock(ChunkGenerator.ChunkData data, int index) {
        return data.getType(index >>> 11, index & 127, (index >>> 7) & 15);
    }

    private static boolean isLava(Material material) {
        // Alpha checks both Block.lavaStill and Block.lavaMoving.
        return material == LAVA || material == STATIONARY_LAVA;
    }

    private static boolean isCarveable(Material material) {
        return material == NETHERRACK || material == DIRT || material == GRASS;
    }

    /** {@code MapGenCavesHell.func_4129_a}: one tunnel with the default radii. */
    protected void generateDefaultBranch(int generatedChunkX, int generatedChunkZ,
                                         ChunkGenerator.ChunkData data,
                                         double structureOriginBlockX, double structureOriginBlockY,
                                         double structureOriginBlockZ) {
        generateBranch(generatedChunkX, generatedChunkZ,
                data,
                structureOriginBlockX, structureOriginBlockY, structureOriginBlockZ,
                1.0F + this.rand.nextFloat() * 6.0F, 0.0F, 0.0F,
                -1, -1, 0.5D);
    }

    /** {@code MapGenCavesHell.func_4128_a}. */
    protected void generateBranch(int generatedChunkX, int generatedChunkZ,
                                  ChunkGenerator.ChunkData data,
                                  double currentBlockX, double currentBlockY, double currentBlockZ,
                                  float maxHorizontalSize, float directionAngleHorizontal,
                                  float directionAngleVertical,
                                  int currentCaveSystemRadius, int maxCaveSystemRadius,
                                  double verticalCaveSizeMultiplier) {

        double generatedChunkCenterX = generatedChunkX * 16 + 8;
        double generatedChunkCenterZ = generatedChunkZ * 16 + 8;
        float directionHorizontalChange = 0.0F;
        float directionVerticalChange = 0.0F;
        // Every tunnel gets its own random, derived from the parent random (Alpha: new Random(field_1305_b.nextLong())).
        Random random = new Random(this.rand.nextLong());

        if (maxCaveSystemRadius <= 0) {
            int maxBlockRadius = this.maxGenerationRadius * 16 - 16;
            maxCaveSystemRadius = maxBlockRadius - random.nextInt(maxBlockRadius / 4);
        }

        boolean noSplitBranch = false;
        if (currentCaveSystemRadius == -1) {
            currentCaveSystemRadius = maxCaveSystemRadius / 2;
            noSplitBranch = true;
        }

        int splitDistance = random.nextInt(maxCaveSystemRadius / 2) + maxCaveSystemRadius / 4;
        boolean allowSteepCave = random.nextInt(6) == 0;

        for (; currentCaveSystemRadius < maxCaveSystemRadius; currentCaveSystemRadius++) {
            // The tunnel widens towards the middle of its life.
            // NOTE: the float cast around the multiplication matches Alpha (float math, then widen).
            double caveRadiusHorizontal = MIN_TUNNEL_RADIUS
                    + (double) (sin((float) currentCaveSystemRadius * MathHelper.PI / (float) maxCaveSystemRadius)
                    * maxHorizontalSize * 1.0F);
            double caveRadiusVertical = caveRadiusHorizontal * verticalCaveSizeMultiplier;

            float horizontalDirectionSize = cos(directionAngleVertical);
            float directionY = sin(directionAngleVertical);
            currentBlockX += (double) (cos(directionAngleHorizontal) * horizontalDirectionSize);
            currentBlockY += (double) directionY;
            currentBlockZ += (double) (sin(directionAngleHorizontal) * horizontalDirectionSize);

            if (allowSteepCave) {
                directionAngleVertical *= 0.92F;
            } else {
                directionAngleVertical *= 0.7F;
            }

            directionAngleVertical += directionVerticalChange * 0.1F;
            directionAngleHorizontal += directionHorizontalChange * 0.1F;
            directionVerticalChange *= 0.9F;
            directionHorizontalChange *= 0.75F;
            directionVerticalChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
            directionHorizontalChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;

            if (!noSplitBranch && currentCaveSystemRadius == splitDistance && maxHorizontalSize > 1.0F) {
                generateBranch(generatedChunkX, generatedChunkZ, data,
                        currentBlockX, currentBlockY, currentBlockZ,
                        random.nextFloat() * 0.5F + 0.5F, directionAngleHorizontal - MathHelper.PI / 2.0F,
                        directionAngleVertical / 3.0F, currentCaveSystemRadius, maxCaveSystemRadius, 1.0D);
                generateBranch(generatedChunkX, generatedChunkZ, data,
                        currentBlockX, currentBlockY, currentBlockZ,
                        random.nextFloat() * 0.5F + 0.5F, directionAngleHorizontal + MathHelper.PI / 2.0F,
                        directionAngleVertical / 3.0F, currentCaveSystemRadius, maxCaveSystemRadius, 1.0D);
                return;
            }

            if (noSplitBranch || random.nextInt(4) != 0) {
                double chunkCenterToCurrentX = currentBlockX - generatedChunkCenterX;
                double chunkCenterToCurrentZ = currentBlockZ - generatedChunkCenterZ;

                // Give up if this chunk can no longer be reached even after all remaining steps.
                double blocksLeft = (double) (maxCaveSystemRadius - currentCaveSystemRadius);
                double bufferDistance = (double) (maxHorizontalSize + 2.0F + 16.0F);
                if (chunkCenterToCurrentX * chunkCenterToCurrentX
                        + chunkCenterToCurrentZ * chunkCenterToCurrentZ
                        - blocksLeft * blocksLeft > bufferDistance * bufferDistance) {
                    return;
                }

                // Is the tunnel (plus its radius) anywhere near this chunk?
                if (currentBlockX >= generatedChunkCenterX - 16.0D - caveRadiusHorizontal * 2.0D
                        && currentBlockZ >= generatedChunkCenterZ - 16.0D - caveRadiusHorizontal * 2.0D
                        && currentBlockX <= generatedChunkCenterX + 16.0D + caveRadiusHorizontal * 2.0D
                        && currentBlockZ <= generatedChunkCenterZ + 16.0D + caveRadiusHorizontal * 2.0D) {

                    int startX = floor(currentBlockX - caveRadiusHorizontal) - generatedChunkX * 16 - 1;
                    int endX = floor(currentBlockX + caveRadiusHorizontal) - generatedChunkX * 16 + 1;
                    int startY = floor(currentBlockY - caveRadiusVertical) - 1;
                    int endY = floor(currentBlockY + caveRadiusVertical) + 1;
                    int startZ = floor(currentBlockZ - caveRadiusHorizontal) - generatedChunkZ * 16 - 1;
                    int endZ = floor(currentBlockZ + caveRadiusHorizontal) - generatedChunkZ * 16 + 1;

                    if (startX < 0) {
                        startX = 0;
                    }
                    if (endX > 16) {
                        endX = 16;
                    }
                    if (startY < 1) {
                        startY = 1;
                    }
                    if (endY > 120) {
                        endY = 120;
                    }
                    if (startZ < 0) {
                        startZ = 0;
                    }
                    if (endZ > 16) {
                        endZ = 16;
                    }

                    // The nether version gives up on the whole tunnel as soon as it would touch lava,
                    // and it only scans the shell of the box (the inner skip below is Alpha's).
                    boolean foundLava = false;
                    int scanX;
                    int scanZ;
                    int scanY;
                    for (scanX = startX; !foundLava && scanX < endX; ++scanX) {
                        for (scanZ = startZ; !foundLava && scanZ < endZ; ++scanZ) {
                            for (scanY = endY + 1; !foundLava && scanY >= startY - 1; --scanY) {
                                int index = (scanX * 16 + scanZ) * 128 + scanY;
                                if (scanY >= 0 && scanY < 128) {
                                    if (isLava(getBlock(data, index))) {
                                        foundLava = true;
                                    }

                                    if (scanY != startY - 1 && scanX != startX && scanX != endX - 1
                                            && scanZ != startZ && scanZ != endZ - 1) {
                                        scanY = startY;
                                    }
                                }
                            }
                        }
                    }

                    if (!foundLava) {
                        for (scanX = startX; scanX < endX; ++scanX) {
                            double xDistanceScaled = ((double) (scanX + generatedChunkX * 16) + 0.5D
                                    - currentBlockX) / caveRadiusHorizontal;

                            for (scanZ = startZ; scanZ < endZ; ++scanZ) {
                                double zDistanceScaled = ((double) (scanZ + generatedChunkZ * 16) + 0.5D
                                        - currentBlockZ) / caveRadiusHorizontal;
                                // Alpha starts at endY and walks down, so the very top cell is tested
                                // with the distance of endY - 1. Kept verbatim.
                                int index = (scanX * 16 + scanZ) * 128 + endY;

                                for (int blockY = endY - 1; blockY >= startY; --blockY) {
                                    double yDistanceScaled = ((double) blockY + 0.5D - currentBlockY)
                                            / caveRadiusVertical;

                                    // yDistanceScaled > -0.7 flattens the floor of the tunnel.
                                    if (yDistanceScaled > -0.7D
                                            && xDistanceScaled * xDistanceScaled
                                            + yDistanceScaled * yDistanceScaled
                                            + zDistanceScaled * zDistanceScaled < 1.0D) {
                                        if (isCarveable(getBlock(data, index))) {
                                            setBlock(data, index, AIR);
                                        }
                                    }

                                    --index;
                                }
                            }
                        }

                        if (noSplitBranch) {
                            break;
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void generate(World world, int structureOriginChunkX, int structureOriginChunkZ,
                            int generatedChunkX, int generatedChunkZ, ChunkGenerator.ChunkData data) {
        // NOTE: 10 and 5 here, the overworld carver uses 40 and 15.
        int attempts = this.rand.nextInt(this.rand.nextInt(this.rand.nextInt(10) + 1) + 1);
        if (this.rand.nextInt(5) != 0) {
            attempts = 0;
        }

        for (int i = 0; i < attempts; ++i) {
            double structureOriginBlockX = structureOriginChunkX * 16 + this.rand.nextInt(16);
            double structureOriginBlockY = this.rand.nextInt(128);
            double structureOriginBlockZ = structureOriginChunkZ * 16 + this.rand.nextInt(16);
            int branches = 1;

            if (this.rand.nextInt(4) == 0) {
                generateDefaultBranch(generatedChunkX, generatedChunkZ, data,
                        structureOriginBlockX, structureOriginBlockY, structureOriginBlockZ);
                branches += this.rand.nextInt(4);
            }

            for (int branch = 0; branch < branches; ++branch) {
                float directionAngleHorizontal = this.rand.nextFloat() * MathHelper.PI * 2.0F;
                float directionAngleVertical = (this.rand.nextFloat() - 0.5F) * 2.0F / 8.0F;
                float maxHorizontalSize = this.rand.nextFloat() * 2.0F + this.rand.nextFloat();

                generateBranch(generatedChunkX, generatedChunkZ, data,
                        structureOriginBlockX, structureOriginBlockY, structureOriginBlockZ,
                        maxHorizontalSize * 2.0F, directionAngleHorizontal, directionAngleVertical,
                        0, 0, 0.5D);
            }
        }
    }
}
