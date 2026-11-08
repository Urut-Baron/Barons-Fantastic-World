package com.baronwu.fantasticworld;

public final class VerticalClimate {
    public enum Layer {
        VERDANT_DEPTHS("verdant depths", 0x4F8A45),
        EXPOSED_ROCK("exposed rock", 0x77736D),
        FROZEN_CROWN("frozen crown", 0xC8E7F2);

        private final String displayName;
        private final int mapColor;

        Layer(String displayName, int mapColor) {
            this.displayName = displayName;
            this.mapColor = mapColor;
        }

        public String getDisplayName() {
            return displayName;
        }

        public int getMapColor() {
            return mapColor;
        }
    }

    private VerticalClimate() {
    }

    public static Layer sample(final int y) {
        if (y < WorldProfile.CURRENT_MAX_Y_EXCLUSIVE) {
            if (y >= WorldProfile.CURRENT_FROZEN_LAYER_START) {
                return Layer.FROZEN_CROWN;
            }
            if (y >= WorldProfile.CURRENT_ROCK_LAYER_START) {
                return Layer.EXPOSED_ROCK;
            }
            return Layer.VERDANT_DEPTHS;
        }

        if (y >= WorldProfile.FROZEN_LAYER_START) {
            return Layer.FROZEN_CROWN;
        }
        if (y >= WorldProfile.ROCK_LAYER_START) {
            return Layer.EXPOSED_ROCK;
        }
        return Layer.VERDANT_DEPTHS;
    }
}
