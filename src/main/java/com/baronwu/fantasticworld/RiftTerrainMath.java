package com.baronwu.fantasticworld;

/**
 * Deterministic terrain functions kept independent from Minecraft classes so
 * the shape can be reasoned about and tested without loading a game world.
 */
public final class RiftTerrainMath {
    public static final double RIFT_SPACING = 512.0D;
    public static final double FLOOR_RADIUS = 26.0D;
    public static final double CLIFF_RADIUS = 76.0D;
    public static final double OUTER_RADIUS = 112.0D;

    private RiftTerrainMath() {
    }

    public static ColumnProfile sample(final long seed, final int x, final int z, final int naturalSurface) {
        double distance = riftDistance(seed, x, z);
        if (distance >= OUTER_RADIUS) {
            return ColumnProfile.untouched(naturalSurface, distance);
        }

        double broadNoise = valueNoise(seed ^ 0x4F9939F508L, x, z, 42);
        double detailNoise = valueNoise(seed ^ 0x1EF1565BD5L, x, z, 13);
        int floor = 52 + (int) Math.round(broadNoise * 4.0D + detailNoise * 2.0D);
        int rim = 188 + (int) Math.round(broadNoise * 13.0D + detailNoise * 5.0D);
        int edge = 68 + (int) Math.round(broadNoise * 6.0D);

        int target;
        if (distance <= FLOOR_RADIUS) {
            target = floor;
        } else if (distance <= CLIFF_RADIUS) {
            double t = smoothStep((distance - FLOOR_RADIUS) / (CLIFF_RADIUS - FLOOR_RADIUS));
            target = lerp(floor, rim, Math.pow(t, 0.72D));
        } else {
            double t = smoothStep((distance - CLIFF_RADIUS) / (OUTER_RADIUS - CLIFF_RADIUS));
            // Blend to a stable lowland edge instead of the observed surface.
            // A configured feature may be visited more than once for a chunk;
            // keeping the target independent from prior edits makes it idempotent.
            target = lerp(rim, edge, t);
        }

        return new ColumnProfile(true, distance, clamp(target, 24, 224), distance < 5.0D);
    }

    public static double riftDistance(final long seed, final int x, final int z) {
        double seedPhase = ((seed >>> 24) & 0xFFFFL) / 65535.0D * Math.PI * 2.0D;
        double mainCenter = Math.sin(z / 118.0D) * 42.0D
                + Math.sin(z / 43.0D + seedPhase) * 10.0D;
        double main = Math.abs(wrap(x - mainCenter, RIFT_SPACING));

        // A wider-spaced crossing fault prevents the result from looking like
        // perfectly parallel trenches while keeping generation predictable.
        double branchCenter = Math.sin(x / 137.0D + seedPhase * 0.55D) * 48.0D;
        double branch = Math.abs(wrap(z - branchCenter, RIFT_SPACING * 1.5D)) * 1.24D;
        return Math.min(main, branch);
    }

    private static double valueNoise(final long seed, final int x, final int z, final int scale) {
        int cellX = Math.floorDiv(x, scale);
        int cellZ = Math.floorDiv(z, scale);
        double localX = Math.floorMod(x, scale) / (double) scale;
        double localZ = Math.floorMod(z, scale) / (double) scale;
        double sx = smoothStep(localX);
        double sz = smoothStep(localZ);

        double n00 = hashToUnit(seed, cellX, cellZ);
        double n10 = hashToUnit(seed, cellX + 1, cellZ);
        double n01 = hashToUnit(seed, cellX, cellZ + 1);
        double n11 = hashToUnit(seed, cellX + 1, cellZ + 1);
        return mix(mix(n00, n10, sx), mix(n01, n11, sx), sz);
    }

    private static double hashToUnit(final long seed, final int x, final int z) {
        long value = seed;
        value ^= x * 0x632BE59BD9B4E019L;
        value ^= z * 0x9E3779B97F4A7C15L;
        value ^= value >>> 30;
        value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27;
        value *= 0x94D049BB133111EBL;
        value ^= value >>> 31;
        return ((value >>> 11) * 0x1.0p-53) * 2.0D - 1.0D;
    }

    private static double wrap(final double value, final double period) {
        return value - Math.floor(value / period + 0.5D) * period;
    }

    private static double smoothStep(final double value) {
        double t = Math.max(0.0D, Math.min(1.0D, value));
        return t * t * (3.0D - 2.0D * t);
    }

    private static double mix(final double a, final double b, final double t) {
        return a + (b - a) * t;
    }

    private static int lerp(final int a, final int b, final double t) {
        return (int) Math.round(a + (b - a) * t);
    }

    private static int clamp(final int value, final int min, final int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static final class ColumnProfile {
        private final boolean affected;
        private final double distance;
        private final int targetSurface;
        private final boolean river;

        private ColumnProfile(boolean affected, double distance, int targetSurface, boolean river) {
            this.affected = affected;
            this.distance = distance;
            this.targetSurface = targetSurface;
            this.river = river;
        }

        private static ColumnProfile untouched(int surface, double distance) {
            return new ColumnProfile(false, distance, surface, false);
        }

        public boolean isAffected() {
            return affected;
        }

        public double getDistance() {
            return distance;
        }

        public int getTargetSurface() {
            return targetSurface;
        }

        public boolean isRiver() {
            return river;
        }
    }
}
