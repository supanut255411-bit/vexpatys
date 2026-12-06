package vexpath.mc;

import vexpath.core.CostField;
import vexpath.mc.mixin.VexNavFieldAccess;

/**
 * CostField over a VexNav flow field (81 x H x 81, index = (y*81+z)*81+x, local coordinates).
 * "flat" mirrors VexNav's own plainFloor() predicate (feet AIR, head AIR, floor SOLID), additionally refusing cells
 * with a HAZARD block directly beside them. Reused instance, server thread only.
 */
final class FieldView implements CostField {
    static final int W = 81;
    private static final byte AIR = 0, SOLID = 1, HAZARD = 6;

    int[] dist;
    byte[] cls;
    int h;

    FieldView set(VexNavFieldAccess f) {
        this.dist = f.vexpath$dist();
        this.cls = f.vexpath$cls();
        this.h = f.vexpath$h();
        return this;
    }

    private static int idx(int x, int y, int z) { return (y * W + z) * W + x; }

    @Override
    public int dist(int x, int y, int z) {
        if (x < 0 || z < 0 || y < 0 || x >= W || z >= W || y >= h) return Integer.MAX_VALUE;
        return dist[idx(x, y, z)];
    }

    @Override
    public boolean flat(int x, int y, int z) {
        if (x < 1 || z < 1 || x >= W - 1 || z >= W - 1 || y < 1 || y + 1 >= h) return false;
        if (cls[idx(x, y, z)] != AIR || cls[idx(x, y + 1, z)] != AIR || cls[idx(x, y - 1, z)] != SOLID) return false;
        return cls[idx(x + 1, y, z)] != HAZARD && cls[idx(x - 1, y, z)] != HAZARD
                && cls[idx(x, y, z + 1)] != HAZARD && cls[idx(x, y, z - 1)] != HAZARD;
    }
}
