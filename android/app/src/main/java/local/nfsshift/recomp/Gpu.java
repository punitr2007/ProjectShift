package local.nfsshift.recomp;

/** Whether the GPU of this device can draw the game. */
final class Gpu {
    /** Such as Adreno (TM) 735. Empty when Android does not tell. */
    final String name;
    /** The Vulkan feature that the game needs and this GPU lacks, empty when it has all. */
    final String missing;

    static {
        System.loadLibrary("gpucheck");
    }

    Gpu() {
        String[] found = look();
        name = found[0];
        missing = found[1];
    }

    boolean isSupported() {
        return missing.isEmpty();
    }

    /** One sentence for the player. */
    String describe() {
        return name.isEmpty() ? "The GPU could not be checked. Try whether the game starts."
                : isSupported() ? name + " has all that the game needs."
                : name + " cannot run the game. It lacks " + missing + ", which the graphics need. No setting changes that.";
    }

    private static native String[] look();
}
