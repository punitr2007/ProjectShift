package local.nfsshift.recomp;

/**
 * What a frame costs with the given settings, in milliseconds on the phone this was measured on (measure.py): an iQOO
 * Neo 10R with an Adreno 735, warm, in the first race. Other phones are assumed to be faster or slower at all of it
 * alike.
 */
final class Load {
    /** The part of its speed in a measurement, which is short, that a phone keeps when it gets hot. */
    private static final float LASTING = 0.92f;

    private Load() {
    }

    static float getMilliseconds(Options options) {
        float lines = options.getInt(Options.RESOLUTION);
        float cost = 15.2f + 7.6f * lines * lines * 16 / 9 / 1e6f;
        int shadows = options.getInt(Options.SHADOWS);
        cost -= shadows == 1024 ? 0 : shadows == 512 ? 0.9f : 1.2f;
        cost += getChange(options.getInt(Options.MIRRORS), 0.45f) + getChange(options.getInt(Options.REFLECTIONS), 0.15f);
        cost -= options.isOn(Options.BLUR) ? 0 : 0.1f;
        cost += 0.35f * Math.max(options.getInt(Options.FILTER) - 2, 0);
        cost += options.get(Options.EDGES).equals("none") ? 0 : 0.6f;
        return cost;
    }

    /** Against drawing something in every other frame, when drawing it in every frame costs this much more. */
    private static float getChange(int everyNthFrame, float cost) {
        return everyNthFrame == 1 ? cost : everyNthFrame == 0 ? -cost : 0;
    }

    /** The speed of a phone that reached this frame rate with the given settings. */
    static float getSpeed(Options options, float frameRate) {
        return LASTING * getMilliseconds(options) * frameRate / 1000;
    }
}
