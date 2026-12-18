package com.github.barteks2x.b173gen.oldgen;

/**
 * Alpha 1.2.3_02 {@code WorldGenLightStone2}.
 *
 * <p>Upstream this class is a byte for byte copy of {@code WorldGenLightStone1} (the 1.20.1 port
 * even carries the comment "mfw same as lightstone1"). The only difference in
 * {@code ChunkProviderHell} is the call site: this one always runs 10 times, with a
 * {@code nextInt(128)} height, while {@code WorldGenLightStone1} runs 0-9 times at
 * {@code nextInt(120) + 4}.</p>
 */
public class WorldGenLightStone2Old extends WorldGenLightStone1Old {
}
