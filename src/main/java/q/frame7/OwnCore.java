package q.frame7;

import com.mojang.logging.LogUtils;
import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32Util;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.LongByReference;
import com.sun.jna.win32.StdCallLibrary;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;

public final class OwnCore {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LEAST_LEFT = 6;
    public static boolean enabled = !"false".equals(System.getProperty("frame7.ownCore"));

    private static boolean applied;
    private static boolean failed;
    private static long everywhere, away;

    interface Kernel extends StdCallLibrary {
        Pointer GetCurrentThread();

        Pointer GetCurrentProcess();

        boolean GetProcessAffinityMask(Pointer process, LongByReference process64, LongByReference system64);

        long SetThreadAffinityMask(Pointer thread, long mask);

        int GetCurrentProcessorNumber();
    }

    private static Kernel kernel;

    private OwnCore() {
    }

    public static void frame() {
        boolean wanted = enabled && RenderCache.enabled;
        if (wanted != applied && !failed) {
            apply(wanted);
        }
    }

    public static boolean on() {
        return applied;
    }

    static void apply(boolean stayAway) {
        try {
            if (everywhere == 0L && !lookUp()) {
                failed = true;
                return;
            }

            if (kernel.SetThreadAffinityMask(kernel.GetCurrentThread(), stayAway ? away : everywhere) == 0L) {
                throw new IllegalStateException("Windows refused, error " + Native.getLastError());
            }

            applied = stayAway;
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            LOGGER.warn("Frame7: the game's thread can't be kept away from processor 0 here, it runs anywhere as usual", e);
        }
    }

    private static boolean lookUp() {
        if (!Platform.isWindows()) {
            return false;
        }

        kernel = Native.load("kernel32", Kernel.class);
        LongByReference process = new LongByReference(), system = new LongByReference();
        if (!kernel.GetProcessAffinityMask(kernel.GetCurrentProcess(), process, system)) {
            throw new IllegalStateException("No list of processors, error " + Native.getLastError());
        }

        List<Long> cores = new ArrayList<>();
        for (WinNT.SYSTEM_LOGICAL_PROCESSOR_INFORMATION part : Kernel32Util.getLogicalProcessorInformation()) {
            if (part.relationship == WinNT.LOGICAL_PROCESSOR_RELATIONSHIP.RelationProcessorCore) {
                cores.add(part.processorMask.longValue());
            }
        }

        everywhere = process.getValue();
        away = without(everywhere, cores);
        if (away == 0L) {
            LOGGER.info("Frame7: the game's thread may run on every processor, there are too few to leave one out ({})", Long.bitCount(everywhere));
            return false;
        }

        LOGGER.info("Frame7: the game's thread stays off the core with processor 0: it may use {} of {} processors (mask {})",
            Long.bitCount(away), Long.bitCount(everywhere), Long.toHexString(away));
        return true;
    }

    static long without(long allowed, List<Long> cores) {
        long first = 1L;
        for (long core : cores) {
            if ((core & 1L) != 0L) {
                first = core;
            }
        }

        long left = allowed & ~first;
        return Long.bitCount(left) < LEAST_LEFT ? 0L : left;
    }

    static void only(long processors) {
        if (kernel.SetThreadAffinityMask(kernel.GetCurrentThread(), processors) == 0L) {
            throw new IllegalStateException("Windows refused, error " + Native.getLastError());
        }
    }

    static int processor() {
        return kernel.GetCurrentProcessorNumber();
    }
}
