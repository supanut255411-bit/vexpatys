import vexpath.core.*;
import java.util.*;

/**
 * Headless algorithm simulation (NOT a Minecraft TPS test). Replicates the *semantics* of VexNav's shared flow field
 * (8-neighbour Dijkstra, straight=10, diagonal=14, no corner cutting) on a 2D grid and compares:
 *   BASELINE: every bot follows the field's single argmin pointer (what VexNav.waypoint does)
 *   VEXPATH : every bot chooses its own strictly-downhill step via RouteChooser
 */
public class Sim {
    static final int W = 200, H = 200;
    static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    static final int[] CO = {10, 10, 10, 10, 14, 14, 14, 14};

    static class Grid implements CostField {
        boolean[][] wall = new boolean[W][H];
        int[][] d = new int[W][H];
        public int dist(int x, int y, int z) { return (y != 0 || x < 0 || z < 0 || x >= W || z >= H) ? Integer.MAX_VALUE : d[x][z]; }
        public boolean flat(int x, int y, int z) { return y == 0 && x >= 0 && z >= 0 && x < W && z < H && !wall[x][z]; }
        void build(int gx, int gz) {
            for (int[] r : d) Arrays.fill(r, Integer.MAX_VALUE);
            PriorityQueue<int[]> q = new PriorityQueue<>(Comparator.comparingInt(a -> a[0]));
            d[gx][gz] = 0; q.add(new int[]{0, gx, gz});
            while (!q.isEmpty()) {
                int[] c = q.poll();
                if (c[0] > d[c[1]][c[2]]) continue;
                for (int k = 0; k < 8; k++) {
                    int nx = c[1] + DX[k], nz = c[2] + DZ[k];
                    if (!flat(nx, 0, nz)) continue;
                    if (DX[k] != 0 && DZ[k] != 0 && (!flat(c[1] + DX[k], 0, c[2]) || !flat(c[1], 0, c[2] + DZ[k]))) continue;
                    int nd = c[0] + CO[k];
                    if (nd < d[nx][nz]) { d[nx][nz] = nd; q.add(new int[]{nd, nx, nz}); }
                }
            }
        }
        void rect(int x0, int z0, int x1, int z1) { for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) wall[x][z] = true; }
    }

    static int[] argmin(Grid g, int cx, int cz) {  // the shared pointer: first best neighbour in fixed order
        int best = Integer.MAX_VALUE, bk = -1, dCur = g.dist(cx, 0, cz);
        for (int k = 0; k < 8; k++) {
            int nx = cx + DX[k], nz = cz + DZ[k];
            if (!g.flat(nx, 0, nz)) continue;
            if (DX[k] != 0 && DZ[k] != 0 && (!g.flat(cx + DX[k], 0, cz) || !g.flat(cx, 0, cz + DZ[k]))) continue;
            int nd = g.dist(nx, 0, nz);
            if (nd < best && nd < dCur) { best = nd; bk = k; }
        }
        return bk < 0 ? null : new int[]{DX[bk], DZ[bk]};
    }

    static class Result {
        String name, mode; int bots, arrived; double avgTicks, pathRatio, avgClear;
        int footprint, widthMid, peakOcc, signatures, left, right; double usPerDecision; int decisions;
    }

    static Result run(String name, Grid g, int tx, int tz, int[][] starts, boolean vexpath, int wallRow, int midRow, int maxTicks) {
        g.build(tx, tz);
        int n = starts.length;
        Random rnd = new Random(42);
        BotBrain[] br = new BotBrain[n];
        double[] x = new double[n], z = new double[n], wx = new double[n], wz = new double[n];
        boolean[] hasWp = new boolean[n], done = new boolean[n], crossedWall = new boolean[n];
        long[] sig = new long[n]; int[] steps = new int[n], arriveTick = new int[n]; double[] len = new double[n]; double[] clearSum = new double[n]; int[] clearN = new int[n];
        double[] optimal = new double[n];
        for (int i = 0; i < n; i++) {
            x[i] = starts[i][0] + 0.5; z[i] = starts[i][1] + 0.5;
            br[i] = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0);
            optimal[i] = g.d[starts[i][0]][starts[i][1]] / 10.0;
        }
        SpatialGrid grid = new SpatialGrid(n);
        boolean[][] visited = new boolean[W][H];
        Set<Integer> midCols = new HashSet<>();
        Result r = new Result(); r.name = name; r.mode = vexpath ? "VexPath " : "baseline"; r.bots = n;
        long decNanos = 0;
        for (int tick = 1; tick <= maxTicks; tick++) {
            grid.beginTick();
            int[][] occ = new int[W][H];
            int active = 0;
            for (int i = 0; i < n; i++) {
                if (done[i]) continue;
                active++;
                int cx = (int) Math.floor(x[i]), cz = (int) Math.floor(z[i]);
                if (g.d[cx][cz] <= 20) { done[i] = true; arriveTick[i] = tick; continue; }
                if (!hasWp[i] || Math.hypot(wx[i] - x[i], wz[i] - z[i]) < 0.4) {
                    int[] def = argmin(g, cx, cz);
                    if (def == null) { done[i] = true; continue; }
                    int dx = def[0], dz = def[1];
                    if (vexpath) {
                        long t0 = System.nanoTime();
                        boolean ok = RouteChooser.choose(br[i], g, cx, 0, cz, def[0], def[1], tick, grid, 0, 0, 0, 1.0, true);
                        decNanos += System.nanoTime() - t0; r.decisions++;
                        if (ok) { dx = br[i].chosenDx; dz = br[i].chosenDz; }
                    }
                    int steps3 = RouteChooser.lookAhead(g, cx, 0, cz, dx, dz, 3);
                    wx[i] = cx + dx * steps3 + 0.5; wz[i] = cz + dz * steps3 + 0.5; hasWp[i] = true;
                    sig[i] = sig[i] * 31 + (cx * 7919L + cz);
                    steps[i]++;
                }
                double ddx = wx[i] - x[i], ddz = wz[i] - z[i], dl = Math.hypot(ddx, ddz), sp = 0.25;
                if (dl > 1e-9) { double m = Math.min(sp, dl); x[i] += ddx / dl * m; z[i] += ddz / dl * m; len[i] += m; }
                int nx = (int) Math.floor(x[i]), nz = (int) Math.floor(z[i]);
                if (nx < 0 || nz < 0 || nx >= W || nz >= H) { done[i] = true; continue; }
                visited[nx][nz] = true; occ[nx][nz]++;
                grid.register(i, x[i], z[i]);
                if (nz == midRow) midCols.add(nx);
                if (!crossedWall[i] && nz == wallRow) { crossedWall[i] = true; if (nx < tx) r.left++; else r.right++; }
                clearSum[i] += RouteChooser.clearance(g, nx, 0, nz); clearN[i]++;
            }
            for (int[] row : occ) for (int c : row) if (c > r.peakOcc) r.peakOcc = c;
            if (active == 0) break;
        }
        int arrived = 0; double ticks = 0, ratio = 0, cl = 0; Set<Long> sigs = new HashSet<>();
        for (int i = 0; i < n; i++) {
            if (arriveTick[i] > 0) { arrived++; ticks += arriveTick[i]; ratio += (len[i] / Math.max(1, optimal[i])); }
            if (clearN[i] > 0) cl += clearSum[i] / clearN[i];
            sigs.add(sig[i]);
        }
        r.arrived = arrived; r.avgTicks = arrived > 0 ? ticks / arrived : 0; r.pathRatio = arrived > 0 ? ratio / arrived : 0;
        r.avgClear = cl / n; r.signatures = sigs.size(); r.widthMid = midCols.size();
        int fp = 0; for (boolean[] row : visited) for (boolean v : row) if (v) fp++;
        r.footprint = fp; r.usPerDecision = r.decisions > 0 ? decNanos / 1000.0 / r.decisions : 0;
        return r;
    }

    static int[][] cluster(int cx, int cz, int half, int n, long seed) {
        Random rn = new Random(seed); int[][] s = new int[n][2];
        for (int i = 0; i < n; i++) { s[i][0] = cx + rn.nextInt(2 * half + 1) - half; s[i][1] = cz + rn.nextInt(2 * half + 1) - half; }
        return s;
    }

    static void print(Result r) {
        System.out.printf("  %-8s | arrived %4d/%-4d | avg ticks %6.0f | path/opt %.3f | routes %4d | footprint %5d cells | width@mid %3d | peak/cell %3d | wall-clear %.2f/8 | L/R %3d/%-3d | %.2f us/decision%n",
            r.mode, r.arrived, r.bots, r.avgTicks, r.pathRatio, r.signatures, r.footprint, r.widthMid, r.peakOcc, r.avgClear, r.left, r.right, r.usPerDecision);
    }

    public static void main(String[] a) {
        int N = a.length > 0 ? Integer.parseInt(a[0]) : 300;

        // 1) open terrain: 300 bots start clustered, target 110 cells away
        System.out.println("\n[1] Open field, " + N + " bots start in one 13x13 cluster, target 110 cells north");
        { Grid g = new Grid();
          for (boolean v : new boolean[]{false, true}) print(run("open", g, 100, 40, cluster(100, 150, 6, N, 7), v, -1, 95, 2500)); }

        // 2) wall: 61-wide wall between bots and target; cluster dead-centre = worst case for 'everyone picks the same side'
        System.out.println("\n[2] Wall 61 cells wide between " + N + " bots and target (bots start on the symmetric centre line)");
        { Grid g = new Grid(); g.rect(70, 100, 130, 101);
          for (boolean v : new boolean[]{false, true}) print(run("wall", g, 100, 60, cluster(100, 150, 3, N, 8), v, 100, 125, 3500)); }

        // 3) building with two doors, target inside
        System.out.println("\n[3] Building 31x31 with two south doors (bots centred, equidistant to both doors), target inside, " + N + " bots");
        { Grid g = new Grid();
          g.rect(85, 70, 115, 71); g.rect(85, 100, 115, 101); g.rect(85, 70, 86, 101); g.rect(114, 70, 115, 101);
          for (int x : new int[]{92, 93, 107, 108}) { g.wall[x][100] = false; g.wall[x][101] = false; }   // two 2-wide doors
          for (boolean v : new boolean[]{false, true}) print(run("building", g, 100, 85, cluster(100, 150, 3, N, 9), v, 101, 125, 3500)); }

        // 4) narrow 1-wide corridor: must not deadlock/oscillate
        System.out.println("\n[4] 1-wide, 20-long corridor, " + N / 3 + " bots (everyone must still arrive; no loops)");
        { Grid g = new Grid(); g.rect(90, 80, 91, 140); g.rect(93, 80, 94, 140);   // walls with a 1-wide lane at x=92
          g.rect(90, 140, 94, 141); g.wall[92][140] = false; g.wall[92][141] = false; // lane continues, closed sides
          for (boolean v : new boolean[]{false, true}) print(run("corridor", g, 92, 70, cluster(92, 165, 2, N / 3, 10), v, -1, 110, 3500)); }
    }
}
