package vexpath.core;

/**
 * Double-buffered hash grid (4-block cells) for neighbour queries without O(n^2) scans.
 * Bots register into the BACK buffer during a tick; queries read the FRONT buffer (last tick's positions).
 * That makes results independent of bot update order and keeps every query read-only.
 * Steady state allocates nothing: arrays are reused and only grow when the bot count grows.
 */
public final class SpatialGrid {
    private static final int SHIFT = 2;

    private static final class Buf {
        int[] stamp; long[] key; int[] head; int mask;
        int[] next; float[] x; float[] z; int[] slot; int count;
        int cur = 1;

        Buf(int cap) { alloc(cap); }

        void alloc(int cap) {
            int table = Integer.highestOneBit(Math.max(16, cap * 4 - 1)) << 1;
            stamp = new int[table]; key = new long[table]; head = new int[table]; mask = table - 1;
            next = new int[cap]; x = new float[cap]; z = new float[cap]; slot = new int[cap];
            count = 0; cur = 1;
        }

        void newTick() {
            count = 0;
            if (++cur == Integer.MAX_VALUE) { java.util.Arrays.fill(stamp, 0); cur = 1; }
        }

        static long cellKey(int cx, int cz) { return ((long) cx << 32) | (cz & 0xFFFFFFFFL); }

        static int hash(long k) { return (int) (Rng.fin(k) >>> 20); }

        int find(long k) {
            int p = hash(k) & mask;
            while (stamp[p] == cur) {
                if (key[p] == k) return head[p];
                p = (p + 1) & mask;
            }
            return -1;
        }

        void insert(int s, float px, float pz) {
            if (count == x.length) grow();
            int e = count++;
            x[e] = px; z[e] = pz; slot[e] = s;
            long k = cellKey(floorShift(px), floorShift(pz));
            int p = hash(k) & mask;
            while (stamp[p] == cur && key[p] != k) p = (p + 1) & mask;
            if (stamp[p] != cur) { stamp[p] = cur; key[p] = k; head[p] = -1; }
            next[e] = head[p];
            head[p] = e;
        }

        void grow() {
            int oldCount = count;
            float[] ox = x, oz = z; int[] os = slot;
            alloc(x.length * 2);
            for (int i = 0; i < oldCount; i++) insert(os[i], ox[i], oz[i]);
        }
    }

    static int floorShift(double v) { return (int) Math.floor(v) >> SHIFT; }

    private Buf front, back;

    public SpatialGrid(int initialCapacity) {
        int c = Math.max(64, initialCapacity);
        front = new Buf(c);
        back = new Buf(c);
    }

    /** Call once at the start of every server tick: publishes last tick's registrations and clears the back buffer. */
    public void beginTick() {
        Buf t = front; front = back; back = t;
        back.newTick();
    }

    public void register(int slot, double x, double z) {
        back.insert(slot, (float) x, (float) z);
    }

    public int size() { return front.count; }

    /** Number of registered bots within radius r of (x,z), excluding exceptSlot. Read-only, allocation-free. */
    public int countWithin(double x, double z, double r, int exceptSlot) {
        Buf b = front;
        double r2 = r * r;
        int n = 0;
        int cx0 = floorShift(x - r), cx1 = floorShift(x + r), cz0 = floorShift(z - r), cz1 = floorShift(z + r);
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                for (int e = b.find(Buf.cellKey(cx, cz)); e >= 0; e = b.next[e]) {
                    if (b.slot[e] == exceptSlot) continue;
                    double dx = b.x[e] - x, dz = b.z[e] - z;
                    if (dx * dx + dz * dz <= r2) n++;
                }
            }
        }
        return n;
    }

    /**
     * Sum of "away" vectors from neighbours inside r, weighted by closeness. out[0]=x, out[1]=z, out[2]=neighbour count.
     */
    public void separation(double x, double z, double r, int exceptSlot, double[] out) {
        Buf b = front;
        double r2 = r * r, sx = 0, sz = 0;
        int n = 0;
        int cx0 = floorShift(x - r), cx1 = floorShift(x + r), cz0 = floorShift(z - r), cz1 = floorShift(z + r);
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                for (int e = b.find(Buf.cellKey(cx, cz)); e >= 0; e = b.next[e]) {
                    if (b.slot[e] == exceptSlot) continue;
                    double dx = x - b.x[e], dz = z - b.z[e];
                    double d2 = dx * dx + dz * dz;
                    if (d2 > r2) continue;
                    n++;
                    if (d2 < 1e-6) { sx += 0.01; continue; }
                    double d = Math.sqrt(d2), w = (1.0 - d / r) / d;
                    sx += dx * w; sz += dz * w;
                }
            }
        }
        out[0] = sx; out[1] = sz; out[2] = n;
    }
}
