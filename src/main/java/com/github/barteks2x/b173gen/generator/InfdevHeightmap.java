package com.github.barteks2x.b173gen.generator;

import com.github.barteks2x.b173gen.oldnoisegen.NoiseGeneratorOctaves3D;

import java.util.Random;

/**
 * InfDev 20100227 height algorithm: one column of terrain, pure maths, no Bukkit.
 *
 * <p>This is the 1.12.2 port of {@code InfdevHeightmap173} from the 1.20.1 build.
 * The noise sampling convention of this project's {@link NoiseGeneratorOctaves3D} is the same as
 * {@code NoiseGeneratorOctaves173}: octave {@code i} is
 * {@code perlin(coord / 2^i) * 2^i} (the array based variant passes {@code frequency = 1/2^i} as
 * both the grid scale and the {@code 1/a} amplitude, so amplitude is {@code 2^i}).</p>
 *
 * <p>Two sampling styles are used, on purpose, because they are exactly the two styles used by the
 * reference implementation:</p>
 * <ul>
 *   <li>{@link #sample3D} for primary/secondary - the {@code ySize == 1} array path, which samples
 *       the 2D slice at {@code y = 0} <b>without</b> adding the perlin generator's random Y
 *       offset;</li>
 *   <li>{@link NoiseGeneratorOctaves3D#generateNoise(double, double)} for
 *       selector/detail/high/low - the 2D shortcut, which is the 3D perlin evaluated at
 *       {@code y = 0} <b>with</b> the random Y offset added. That matches
 *       {@code NoiseGeneratorOctaves173#generateNoiseForCoordinate}.</li>
 * </ul>
 */
public final class InfdevHeightmap {

    /** InfDev 227 sea level. */
    public static final int SEA_LEVEL = 64;

    /** The {@code 3.888889f} magic number of the reference implementation (about 684.412 / 176). */
    private static final double DETAIL_SCALE = 3.888889D;

    /** Chunk data is generated for 0..127, this is the "world top" of that era. */
    public static final int WORLD_TOP_Y = 128;

    private final NoiseGeneratorOctaves3D primaryOctaveNoise;
    private final NoiseGeneratorOctaves3D secondaryOctaveNoise;
    private final NoiseGeneratorOctaves3D highOctaveNoise;
    private final NoiseGeneratorOctaves3D lowOctaveNoise;
    private final NoiseGeneratorOctaves3D selectorOctaveNoise;
    private final NoiseGeneratorOctaves3D detailOctaveNoise;

    /**
     * @param seed       world seed
     * @param nofarlands forwarded to the perlin generators, matching the rest of this plugin
     *                   (it only has an effect at |coord| &gt; 2^31)
     */
    public InfdevHeightmap(long seed, boolean nofarlands) {
        // Order is part of the format: primary, secondary, high, low, selector, detail.
        // Changing the order changes every permutation table behind it.
        Random noises = new Random(seed);
        this.primaryOctaveNoise = new NoiseGeneratorOctaves3D(noises, 16, nofarlands);
        this.secondaryOctaveNoise = new NoiseGeneratorOctaves3D(noises, 16, nofarlands);
        this.highOctaveNoise = new NoiseGeneratorOctaves3D(noises, 8, nofarlands);
        this.lowOctaveNoise = new NoiseGeneratorOctaves3D(noises, 4, nofarlands);
        this.selectorOctaveNoise = new NoiseGeneratorOctaves3D(noises, 4, nofarlands);
        this.detailOctaveNoise = new NoiseGeneratorOctaves3D(noises, 5, nofarlands);
    }

    /**
     * Height of the highest solid block of a column.
     *
     * @param scratch length 1 scratch buffer so that a whole chunk does not allocate 256 arrays
     * @return the height; it can fall outside 0..127 and is then clipped implicitly by the fill loop
     */
    public int sample(double[] scratch, int x, int z) {
        double primary = sample3D(this.primaryOctaveNoise, scratch, x * 32.0D, 0.0D, z * 32.0D);
        double secondary = sample3D(this.secondaryOctaveNoise, scratch, x * 64.0D, 0.0D, z * 64.0D);
        float baseHeight = (float) ((primary - secondary) / 512.0D / 4.0D);

        float selector = (float) this.selectorOctaveNoise.generateNoise(x / 4.0D, z / 4.0D);
        float detail = (float) this.detailOctaveNoise.generateNoise(x / 8.0D, z / 8.0D) / 8.0F;

        float addedHeight;
        if (selector > 0.0F) {
            addedHeight = (float) (this.highOctaveNoise.generateNoise(
                    x / DETAIL_SCALE * 2.0D, z / DETAIL_SCALE * 2.0D) * detail / 4.0D);
        } else {
            addedHeight = (float) (this.lowOctaveNoise.generateNoise(
                    x / DETAIL_SCALE, z / DETAIL_SCALE) * detail);
        }

        int heightValue = (int) (baseHeight + SEA_LEVEL + addedHeight);

        if ((float) this.selectorOctaveNoise.generateNoise(x, z) < 0.0F) {
            // Integer maths on purpose: the original does `h / 2 << 1`, not a float operation.
            heightValue = heightValue / 2 << 1;
            if ((float) this.selectorOctaveNoise.generateNoise(x / 5, z / 5) < 0.0F) {
                ++heightValue;
            }
        }

        return heightValue;
    }

    private static double sample3D(NoiseGeneratorOctaves3D noise, double[] scratch,
                                   double x, double y, double z) {
        noise.generateNoiseArray(scratch, x, y, z, 1, 1, 1, 1.0D, 1.0D, 1.0D);
        return scratch[0];
    }
}
