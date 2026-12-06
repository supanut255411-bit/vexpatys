package vexpath.core;

/** Allocation-free hashing/PRNG helpers (splitmix64). No shared state: every caller owns its own long state. */
public final class Rng {
    public static final long GOLDEN = 0x9E3779B97F4A7C15L;

    private Rng() {}

    public static long fin(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** uniform in [0,1) from a hashed long */
    public static float unit(long h) {
        return (float) ((h >>> 40) * (1.0 / (1L << 24)));
    }

    /** uniform in [-1,1) from a hashed long */
    public static float signed(long h) {
        return unit(h) * 2f - 1f;
    }

    /** Deterministic per-(seed,cell) noise in [-1,1). Same bot + same cell => same value (a stable preference, not per-tick randomness). */
    public static float cellNoise(long seed, int x, int y, int z) {
        long h = seed ^ ((long) x * GOLDEN) ^ ((long) z * 0xC2B2AE3D27D4EB4FL) ^ ((long) y * 0x165667B19E3779F9L);
        return signed(fin(h));
    }

    public static long packCell(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) z & 0x3FFFFFFL) << 12) | ((long) y & 0xFFFL);
    }
}
