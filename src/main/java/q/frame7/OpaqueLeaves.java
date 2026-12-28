package q.frame7;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

final class OpaqueLeaves {
    static final boolean ON = Boolean.parseBoolean(System.getProperty("frame7.leaves", "true"));
    private final BitSet cells = new BitSet(4096);
    private final IdentityHashMap<BlockStateModel, Boolean> cubes = new IdentityHashMap<>();

    void start() {
        cells.clear();
        cubes.clear();
    }

    void add(BlockStateModel model, BlockPos p) {
        if (cubes.computeIfAbsent(model, OpaqueLeaves::cube)) {
            cells.set(p.getX() | p.getY() << 4 | p.getZ() << 8);
        }
    }

    private static boolean cube(BlockStateModel model) {
        if (model.getClass() != SingleVariant.class) {
            return false;
        }
        var parts = new ArrayList<BlockStateModelPart>(1);
        model.collectParts(RandomSource.create(0), parts);
        if (parts.size() != 1 || !parts.getFirst().getQuads(null).isEmpty()) {
            return false;
        }
        for (Direction side : Direction.values()) {
            var quads = parts.getFirst().getQuads(side);
            if (quads.size() != 1 || quads.getFirst().direction() != side) {
                return false;
            }
            int corners = 0;
            int edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
            for (int i = 0; i < 4; i++) {
                var v = quads.getFirst().position(i);
                if (side.getAxis().choose(v.x(), v.y(), v.z()) != edge) {
                    return false;
                }
                float a = side.getAxis() == Direction.Axis.X ? v.y() : v.x();
                float b = side.getAxis() == Direction.Axis.Z ? v.y() : v.z();
                if ((a != 0 && a != 1) || (b != 0 && b != 1)) {
                    return false;
                }
                corners |= 1 << ((int) a + 2 * (int) b);
            }
            if (corners != 15) {
                return false;
            }
        }
        return true;
    }

    boolean covers(int facing, float plane, int a, int b) {
        if (cells.isEmpty() || plane != (int) plane || plane <= 0 || plane >= 16) {
            return false;
        }
        int next = (int) plane - (facing >= 3 ? 1 : 0);
        return cells.get(switch (facing % 3) {
            case 0 -> next | a << 4 | b << 8;
            case 1 -> a | next << 4 | b << 8;
            default -> a | b << 4 | next << 8;
        });
    }
}
