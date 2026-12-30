package io.github.omegau371.trueimpact.network;

/** Pure selection and scaling rules for the optional Create adapter. */
final class CreateMachineRules {
    private CreateMachineRules() {}

    static float fanSpeed(float shaft) {
        if (!Float.isFinite(shaft) || shaft == 0) return 0;
        return Math.copySign(Math.clamp(Math.abs(shaft) * 5, 80f, 1280f), shaft);
    }

    static boolean wetLayer(int amount, int capacity, int height, int layer, boolean rises) {
        if (amount <= 0 || capacity <= 0 || layer < 0 || layer >= height) return false;
        return (long) amount * height > (long) capacity * (rises ? height - 1 - layer : layer);
    }

    static boolean flowing(float pressure, boolean inbound, float progress, int amount) {
        return amount > 0 && progress > 0 && progress <= 1 && Float.isFinite(pressure)
            && (inbound ? pressure < 0 : pressure > 0);
    }

    // Pressure is outlet minus inlet. Prefer an outlet, or the strongest inlet while filling.
    static boolean preferred(float pressure, float previous) {
        if (previous == 0) return true;
        if (pressure > 0) return pressure > previous;
        return previous < 0 && pressure < previous;
    }
}
