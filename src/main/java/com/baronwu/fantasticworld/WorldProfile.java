package com.baronwu.fantasticworld;

/**
 * Design coordinates for the expanded world. These values describe the target
 * profile and do not alter Minecraft's chunk height by themselves.
 */
public final class WorldProfile {
    public static final int MIN_Y = -64;
    public static final int MAX_Y_EXCLUSIVE = 768;
    public static final int SEA_LEVEL = 96;
    public static final int ROCK_LAYER_START = 192;
    public static final int FROZEN_LAYER_START = 416;

    public static final int CURRENT_MAX_Y_EXCLUSIVE = 256;
    public static final int CURRENT_ROCK_LAYER_START = 86;
    public static final int CURRENT_FROZEN_LAYER_START = 174;

    private WorldProfile() {
    }
}
