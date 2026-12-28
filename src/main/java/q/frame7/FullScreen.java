package q.frame7;

public final class FullScreen {
    public static boolean lazyWipe = true;
    public static boolean wipeOwed;

    private FullScreen() {
    }

    public static boolean canSkip() {
        try {
            return RenderCache.enabled && !Compat.shaderPackInUse();
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
