import vexpath.core.*;
import java.util.*;

/**
 * Open-field ARRIVAL simulation (no obstacles, no collisions, NOT Minecraft): bots start clustered 60 blocks south of the
 * target and walk straight at their goal until they are within melee reach, like VexBot's chase does when a straight lane is
 * clear. BASELINE: everyone's goal is the target's exact position (what happens inside 7 blocks, and when chasespread is off).
 * VEXPATH: goal = target + ApproachPlanner offset (crowd-scaled fan far away, own slot on the reach ring up close).
 * Measures what you see in game: how wide the column is on the way in, and how spread around the target the army ends up.
 */
public class Arrival {
    public static void main(String[] a) {
        int[] sizes = a.length > 0 ? new int[]{Integer.parseInt(a[0])} : new int[]{10, 50, 200, 500, 1000};
        System.out.println("  bots | mode     | column width (std, blocks, mid-way) | sectors used / 12 | arc covered | worst stack (bots within 1 block) | arrived");
        for (int n : sizes) for (boolean vp : new boolean[]{false, true}) run(n, vp);
    }

    static void run(int n, boolean vexpath) {
        Random rnd = new Random(7);
        double reach = 3.0, speed = 0.28;
        double[] x = new double[n], z = new double[n]; BotBrain[] br = new BotBrain[n]; boolean[] done = new boolean[n];
        for (int i = 0; i < n; i++) { x[i] = rnd.nextGaussian() * 3; z[i] = -60 + rnd.nextGaussian() * 3; br[i] = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0); }
        SpatialGrid grid = new SpatialGrid(n); double[] off = new double[2];
        double midStd = Double.NaN; int arrived = 0;
        for (int t = 1; t <= 1500 && arrived < n; t++) {
            grid.beginTick();
            for (int i = 0; i < n; i++) {
                if (done[i]) continue;
                double dist = Math.hypot(x[i], z[i]);
                if (dist <= reach) { done[i] = true; arrived++; continue; }
                double gx = 0, gz = 0;
                if (vexpath && ApproachPlanner.offset(br[i], x[i], z[i], 0, 0, dist, reach, t, grid, 6.0, 32.0, off)) { gx = off[0]; gz = off[1]; }
                double dx = gx - x[i], dz = gz - z[i], l = Math.hypot(dx, dz);
                if (l > 1e-9) { double m = Math.min(speed, l); x[i] += dx / l * m; z[i] += dz / l * m; }
                grid.register(i, x[i], z[i]);
            }
            if (Double.isNaN(midStd) && Math.hypot(x[0], z[0]) < 30) {            // snapshot when the army is ~30 blocks out
                double mean = 0, var = 0; int c = 0; for (int i = 0; i < n; i++) { mean += x[i]; c++; } mean /= c; for (int i = 0; i < n; i++) var += (x[i] - mean) * (x[i] - mean);
                midStd = Math.sqrt(var / c);
            }
        }
        int[] sector = new int[12]; List<double[]> fin = new ArrayList<>(); double minA = 9, maxA = -9;
        for (int i = 0; i < n; i++) if (done[i]) { double ang = Math.atan2(z[i], x[i]); sector[(int) (((ang + Math.PI) / (2 * Math.PI)) * 12) % 12]++; fin.add(new double[]{x[i], z[i]}); minA = Math.min(minA, ang); maxA = Math.max(maxA, ang); }
        int occ = 0; for (int c : sector) if (c > 0) occ++;
        int worst = 0; for (double[] p : fin) { int c = 0; for (double[] q : fin) if (Math.hypot(p[0] - q[0], p[1] - q[1]) <= 1.0) c++; worst = Math.max(worst, c); }
        System.out.printf("  %4d | %-8s | %35.1f | %17d | %9.0f deg | %33d | %d/%d%n", n, vexpath ? "VexPath" : "baseline", midStd, occ, Math.toDegrees(maxA - minA), worst, arrived, n);
    }
}
