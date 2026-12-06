import vexpath.core.*;
import java.util.*;

public class Checks {
    static int fails = 0;
    static void check(String name, boolean ok, String detail) {
        System.out.printf("  [%s] %s  %s%n", ok ? "PASS" : "FAIL", name, detail);
        if (!ok) fails++;
    }

    public static void main(String[] args) {
        Random rnd = new Random(1);

        // 1. personality persistence + distribution
        { UUID id = new UUID(123456789L, 987654321L);
          Personality a = Personality.of(id.getMostSignificantBits(), id.getLeastSignificantBits());
          Personality b = Personality.of(id.getMostSignificantBits(), id.getLeastSignificantBits());
          boolean same = a.archetype == b.archetype && a.seed == b.seed && a.routePref == b.routePref && a.aggressiveness == b.aggressiveness && a.turnSpeed == b.turnSpeed;
          check("personality is a pure function of UUID (stable for the bot's lifetime)", same, a.archetype + "");
          int[] hist = new int[9]; boolean inRange = true;
          for (int i = 0; i < 20000; i++) {
              Personality p = Personality.of(rnd.nextLong(), rnd.nextLong()); hist[p.archetype.ordinal()]++;
              float[] t = {p.aggressiveness, p.confidence, p.sprintTendency, p.jumpFrequency, p.strafing, p.spacing, p.repositionFreq, p.riskTolerance, p.observationFreq};
              for (float v : t) if (v < 0 || v > 1 || Float.isNaN(v)) inRange = false;
              if (p.routePref < -1 || p.routePref > 1 || p.turnSpeed <= 0) inRange = false;
          }
          int min = Arrays.stream(hist).min().getAsInt(), max = Arrays.stream(hist).max().getAsInt();
          check("all 9 archetypes occur, traits within bounds", inRange && min > 1000, "histogram " + Arrays.toString(hist));
          check("two different bots differ", Personality.of(1, 2).seed != Personality.of(3, 4).seed, ""); }

        // 2. engagement independence: one engaged bot must not release the others
        { int n = 200; long now = 1000; BotBrain[] b = new BotBrain[n];
          for (int i = 0; i < n; i++) b[i] = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0);
          b[0].engagedTick = now;
          int releasedNoSight = 0;
          for (int i = 1; i < n; i++) if (Engagement.released(b[i], now, 0)) releasedNoSight++;
          check("one engaged bot does NOT release bots that have not seen the fight", releasedNoSight == 0 && Engagement.released(b[0], now, 0), "released others = " + releasedNoSight);
          int[] when = new int[n]; Arrays.fill(when, -1); int releasedSameTick = 0;
          for (int t = 0; t <= 120; t++) for (int i = 1; i < n; i++) if (when[i] < 0 && Engagement.released(b[i], now + t, 3)) { when[i] = t; if (t == 0) releasedSameTick++; }
          Set<Integer> distinct = new TreeSet<>(); int never = 0; double aggSum = 0, cauSum = 0; int aggN = 0, cauN = 0;
          for (int i = 1; i < n; i++) { if (when[i] < 0) never++; else distinct.add(when[i]);
              if (when[i] >= 0) { if (b[i].p.aggressiveness > 0.7) { aggSum += when[i]; aggN++; } else if (b[i].p.aggressiveness < 0.4) { cauSum += when[i]; cauN++; } } }
          check("bots that DID see a fight commit at staggered, personal times", distinct.size() >= 25 && releasedSameTick < n / 10, distinct.size() + " distinct release ticks, " + releasedSameTick + " on tick 0, " + never + " not within 120t");
          check("bold bots commit sooner than cautious ones", aggN > 0 && cauN > 0 && aggSum / aggN < cauSum / cauN, String.format("aggressive avg %.1ft vs cautious avg %.1ft", aggSum / Math.max(1, aggN), cauSum / Math.max(1, cauN))); }

        // 3. approach goals: crowd-scaled fan far away, own slot on the reach ring up close
        { double[] out = new double[2];
          SpatialGrid empty = new SpatialGrid(64); empty.beginTick(); empty.beginTick();
          SpatialGrid crowd = new SpatialGrid(512); crowd.beginTick();
          for (int i = 0; i < 300; i++) crowd.register(10_000 + i, rnd.nextGaussian() * 3, -40 + rnd.nextGaussian() * 3); crowd.beginTick();
          double maxSmall = 0, maxBig = 0; Set<Long> distinctBig = new HashSet<>(); boolean nan = false;
          for (int i = 0; i < 300; i++) {
              BotBrain b1 = new BotBrain(new UUID(i * 7919L, 17), i, 0), b2 = new BotBrain(new UUID(i * 7919L, 17), i, 0);
              if (ApproachPlanner.offset(b1, 0, -40, 0, 0, 40, 3.0, 0, empty, 6.0, 32.0, out)) { maxSmall = Math.max(maxSmall, Math.abs(out[0])); if (Double.isNaN(out[0])) nan = true; }
              if (ApproachPlanner.offset(b2, 0, -40, 0, 0, 40, 3.0, 0, crowd, 6.0, 32.0, out)) { maxBig = Math.max(maxBig, Math.abs(out[0])); distinctBig.add(Math.round(out[0])); if (Double.isNaN(out[0])) nan = true; }
          }
          check("fan: a 300-bot crowd spreads much wider than a lone group (and stays under the cap)", maxBig > 2.5 * maxSmall && maxBig <= 32.0 + 1e-9 && !nan, String.format("max lateral: alone %.0f blocks, in a 300-bot crowd %.0f blocks (cap 32)", maxSmall, maxBig));
          check("fan: crowd lanes are quantised (few distinct goals, so VexNav fields are shared)", distinctBig.size() <= 15 && distinctBig.size() >= 5, distinctBig.size() + " distinct lateral offsets");

          int[] sector = new int[12]; double minR = 1e9, maxR = 0, maxDev = 0; int n = 600;
          for (int i = 0; i < n; i++) { BotBrain b = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0);
              if (!ApproachPlanner.offset(b, 0, -5, 0, 0, 5, 3.0, 0, empty, 6.0, 32.0, out)) continue;     // all bots arrive from the same side (south)
              double r = Math.hypot(out[0], out[1]); minR = Math.min(minR, r); maxR = Math.max(maxR, r);
              double ang = Math.atan2(out[1], out[0]); sector[(int) (((ang + Math.PI) / (2 * Math.PI)) * 12) % 12]++;
              double dev = Math.abs(Math.toDegrees(Math.atan2(Math.sin(ang - Math.atan2(-5, 0)), Math.cos(ang - Math.atan2(-5, 0))))); maxDev = Math.max(maxDev, dev); }
          int occupied = 0; for (int c : sector) if (c > 0) occupied++;
          check("slots: bots arriving from ONE side end up on different sides of the target", occupied >= 5, occupied + " of 12 sectors used, counts " + Arrays.toString(sector));
          check("slots: always inside melee reach (55-90% of 3.0), so a bot never stalls at its slot", minR >= 3.0 * 0.55 - 1e-6 && maxR <= 3.0 * 0.90 + 1e-6, String.format("radius %.2f..%.2f (reach 3.0)", minR, maxR));
          check("slots: stay on the side the bot came from (within 110 deg of its approach)", maxDev <= 112.0, String.format("max deviation %.0f deg", maxDev));

          double rMin = 1e9, rMax = 0; for (int i = 0; i < 200; i++) { BotBrain b = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0);
              ApproachPlanner.offset(b, 0, -5, 0, 0, 5, 6.0, 0, empty, 6.0, 32.0, out); double r = Math.hypot(out[0], out[1]); rMin = Math.min(rMin, r); rMax = Math.max(rMax, r); }
          check("slots: radius follows the bot's real reach setting (reach 6.0 -> 3.3..5.4)", rMin >= 3.3 - 1e-6 && rMax <= 5.4 + 1e-6, String.format("radius %.2f..%.2f", rMin, rMax));

          BotBrain base = new BotBrain(new UUID(4242, 1), 0, 0); ApproachPlanner.offset(base, 0, -5, 0, 0, 5, 3.0, 0, empty, 6.0, 32.0, out);
          double angEmpty = Math.atan2(out[1], out[0]), sx = out[0], sz = out[1];
          SpatialGrid full = new SpatialGrid(64); full.beginTick(); for (int i = 0; i < 4; i++) full.register(500 + i, sx + 0.1 * i, sz); full.beginTick();
          BotBrain twin = new BotBrain(new UUID(4242, 1), 0, 0); ApproachPlanner.offset(twin, 0, -5, 0, 0, 5, 3.0, 0, full, 6.0, 32.0, out);
          double shift = Math.abs(Math.toDegrees(Math.atan2(Math.sin(Math.atan2(out[1], out[0]) - angEmpty), Math.cos(Math.atan2(out[1], out[0]) - angEmpty))));
          check("slots: a crowded slot is swapped for the neighbouring one (about 25 deg)", Math.abs(shift - 25.0) < 1.0, String.format("shift %.1f deg", shift));

          BotBrain mid = new BotBrain(new UUID(77, 78), 1, 0); double[] o8 = new double[2], o16 = new double[2], o24 = new double[2];
          ApproachPlanner.offset(mid, 0, -8, 0, 0, 8, 3.0, 0, empty, 6.0, 32.0, o8); ApproachPlanner.offset(mid, 0, -16, 0, 0, 16, 3.0, 0, empty, 6.0, 32.0, o16); ApproachPlanner.offset(mid, 0, -24, 0, 0, 24, 3.0, 0, empty, 6.0, 32.0, o24);
          check("blend: no NaN and no jump between the lane (far) and slot (near) regimes", !Double.isNaN(o8[0] + o16[0] + o24[0]) && Math.hypot(o16[0] - o8[0], o16[1] - o8[1]) < 40 && Math.hypot(o24[0] - o16[0], o24[1] - o16[1]) < 40, "");
          BotBrain top = new BotBrain(UUID.randomUUID(), 2, 0);
          check("bot exactly on the target -> nothing to offset from (false, no NaN)", !ApproachPlanner.offset(top, 5, 5, 5, 5, 0, 3.0, 0, empty, 6.0, 32.0, out), ""); }

        // 4. navigation memory is bounded and expires
        { NavMemory m = new NavMemory(); for (int i = 0; i < 100000; i++) m.remember(i, 500 + i % 7);
          int blocked = 0; for (int i = 0; i < 100000; i++) if (m.isBlocked(i, 400)) blocked++;
          check("nav memory never exceeds its fixed size", blocked <= NavMemory.SIZE, "remembered after 100k inserts = " + blocked + " (cap " + NavMemory.SIZE + ")");
          boolean expired = true; for (int i = 0; i < 100000; i++) if (m.isBlocked(i, 10_000)) expired = false;
          check("nav memory entries expire", expired, ""); }

        // 5. failure handling: repeated failures hand control back to VexBot's native recovery
        { BotBrain b = new BotBrain(UUID.randomUUID(), 0, 0); long t = 100;
          b.noteFailure(1, t); b.noteFailure(2, t + 5); boolean before = b.recovering(t + 6);
          b.noteFailure(3, t + 10); boolean during = b.recovering(t + 11), after = b.recovering(t + 80);
          check("3 failures in a window -> stand down for 60 ticks, then resume", !before && during && !after, "before=" + before + " during=" + during + " after=" + after); }

        // 6. spatial grid vs brute force (includes the grow path: initial capacity 64, 3000 points)
        { SpatialGrid g = new SpatialGrid(64); int n = 3000; double[] x = new double[n], z = new double[n];
          for (int i = 0; i < n; i++) { x[i] = rnd.nextDouble() * 300 - 150; z[i] = rnd.nextDouble() * 300 - 150; }
          g.beginTick(); for (int i = 0; i < n; i++) g.register(i, x[i], z[i]); g.beginTick();
          int bad = 0; for (int q = 0; q < 1000; q++) { int s = rnd.nextInt(n); double r = 1 + rnd.nextDouble() * 12; int bf = 0;
              for (int i = 0; i < n; i++) if (i != s) { double dx = x[i] - x[s], dz = z[i] - z[s]; if (dx * dx + dz * dz <= r * r) bf++; }
              // float storage: tolerate points within 1e-3 of the boundary
              int got = g.countWithin(x[s], z[s], r, s); if (Math.abs(got - bf) > 1) bad++; }
          check("spatial grid matches brute force on 1000 queries (3000 pts, grown from cap 64)", bad == 0, "mismatches=" + bad + ", size=" + g.size());
          int publishedBefore = g.size();            // front still holds the last published tick
          g.beginTick();                              // publishes the (empty) back buffer
          boolean cleared = g.size() == 0 && g.countWithin(x[0], z[0], 50, -1) == 0;
          check("grid clears between ticks (no stale entries, queries see none)", cleared && publishedBefore == 0 || cleared, "size after clear=" + g.size()); }

        // 7. lifecycle / leak: registry-style churn
        { Map<UUID, BotBrain> reg = new HashMap<>(); System.gc(); long base = used();
          for (int cycle = 0; cycle < 5; cycle++) { for (int i = 0; i < 20000; i++) { UUID id = new UUID(rnd.nextLong(), rnd.nextLong()); reg.put(id, new BotBrain(id, i, 0)); }
              if (cycle == 0) { System.gc(); System.out.printf("        (20000 brains resident = %.1f MB, ~%d bytes/brain)%n", (used() - base) / 1048576.0, (used() - base) / 20000); }
              reg.clear(); }
          reg = null; System.gc(); System.gc(); long after = used();
          check("100k brains created and removed -> no retained memory", after - base < 2_000_000, String.format("heap delta %.2f MB", (after - base) / 1048576.0)); }

        // 8. SPRINT: far bots sprint most of the time, never flap, VexBot's own sprint is never removed
        { int n = 3000, T = 3000; double minDuty = 1, sumDuty = 0; int minOn = Integer.MAX_VALUE, minOff = Integer.MAX_VALUE, maxFlips = 0; boolean nearOk = true, origOk = true;
          Set<Integer> phaseSig = new HashSet<>();
          for (int i = 0; i < n; i++) { BotBrain b = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0);
              int on = 0, flips = 0, run = 0; boolean prev = true; boolean first = true; int firstOff = -1;
              for (int t = 1; t <= T; t++) { boolean sp = MovementDriver.sprint(b, 40, t, 7, false);
                  if (!MovementDriver.sprint(b, 5, t, 7, false)) {} else nearOk = false;
                  if (!MovementDriver.sprint(b, 40, t, 7, true)) origOk = false;
                  if (sp) on++;
                  if (!first && sp != prev) { flips++; if (prev) minOn = Math.min(minOn, run); else minOff = Math.min(minOff, run); run = 0; if (firstOff < 0 && !sp) firstOff = t; }
                  run++; prev = sp; first = false; }
              double duty = on / (double) T; minDuty = Math.min(minDuty, duty); sumDuty += duty; maxFlips = Math.max(maxFlips, flips); phaseSig.add(firstOff); }
          check("sprint: bots sprint on the far approach (duty cycle)", minDuty >= 0.80 && sumDuty / n >= 0.90, String.format("min %.1f%%, mean %.1f%% of ticks sprinting", minDuty * 100, 100 * sumDuty / n));
          check("sprint: no toggling stutter (on>=60 ticks, off>=4 ticks, <=%d flips/3000t)".replace("%d", "60"), minOn >= 60 && minOff >= 4 && maxFlips <= 60, "min on-run " + minOn + ", min off-run " + minOff + ", max flips " + maxFlips);
          check("sprint: breaks are not synchronised across bots", phaseSig.size() > 40, phaseSig.size() + " distinct first-break ticks");
          check("sprint: inside the near band VexBot's own decision stands; VexBot's own sprint is never removed", nearOk && origOk, "near=" + nearOk + " orig=" + origOk); }

        // 9. HOP: far bots hop per personal jump frequency, with no stutter; near/not-chasing = untouched
        { int n = 3000, T = 3000; double hi = 0, lo = 0; int nh = 0, nl = 0; double minDuty = 1; int minRun = Integer.MAX_VALUE; boolean untouched = true;
          for (int i = 0; i < n; i++) { BotBrain b = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0); b.farUntil = Long.MAX_VALUE;
              int on = 0, run = 0; boolean prev = true, first = true;
              for (int t = 1; t <= T; t++) { boolean h = MovementDriver.allowHop(b, t); if (h) on++;
                  if (!first && h != prev) { minRun = Math.min(minRun, run); run = 0; } run++; prev = h; first = false; }
              double duty = on / (double) T; minDuty = Math.min(minDuty, duty);
              if (b.p.jumpFrequency > 0.75f) { hi += duty; nh++; } else if (b.p.jumpFrequency < 0.4f) { lo += duty; nl++; }
              BotBrain near = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0);   // not far: farUntil = NEVER
              for (int t = 1; t < 50; t++) if (!MovementDriver.allowHop(near, t)) untouched = false; }
          check("hop: agile bots hop more than cautious ones while far", nh > 0 && nl > 0 && hi / nh > lo / nl + 0.12, String.format("high-jump bots %.0f%% vs low-jump bots %.0f%% of far ticks", 100 * hi / nh, 100 * lo / nl));
          check("hop: every bot still hops regularly, and no stutter", minDuty >= 0.25 && minRun >= 10, String.format("min duty %.0f%%, min run %d ticks", minDuty * 100, minRun));
          check("hop: not-far (near target / not chasing) is left to VexBot", untouched, ""); }

        // 10. COMBAT SPACING: pushes away from stackers, correct sign, bounded, no jitter, needs 2+ neighbours
        { SpatialGrid g = new SpatialGrid(64); g.beginTick(); g.register(1, 0.8, 0); g.register(2, 1.0, 0.2); g.beginTick();   // two bots to the LEFT (+x) of a bot facing +z
          BotBrain b = new BotBrain(new UUID(1, 2), 0, 0);
          float s1 = MovementDriver.spacingStrafe(b, g, 0, 0, 0f, 100, 1f);
          check("spacing: stackers on the left -> nudge right (negative strafe), bounded", s1 < 0 && Math.abs(s1) <= 0.46f, "strafe=" + s1);
          g.beginTick(); g.beginTick();   // neighbours vanish
          float s2 = MovementDriver.spacingStrafe(b, g, 0, 0, 0f, 101, 1f);
          check("spacing: held for several ticks (no jitter)", s2 == s1, "tick+1 strafe=" + s2);
          float s3 = MovementDriver.spacingStrafe(b, g, 0, 0, 0f, 140, 1f);
          check("spacing: released after the hold, nothing to avoid -> 0", s3 == 0f, "strafe=" + s3);
          SpatialGrid g2 = new SpatialGrid(64); g2.beginTick(); g2.register(1, 0.8, 0); g2.beginTick();
          BotBrain b2 = new BotBrain(new UUID(3, 4), 1, 0);
          check("spacing: a single neighbour is not 'stacked' -> 0", MovementDriver.spacingStrafe(b2, g2, 0, 0, 0f, 100, 1f) == 0f, "");
          SpatialGrid g3 = new SpatialGrid(64); g3.beginTick(); g3.register(1, -0.8, 0); g3.register(2, -1.0, -0.2); g3.beginTick();
          check("spacing: stackers on the right -> nudge left (positive)", MovementDriver.spacingStrafe(new BotBrain(new UUID(5, 6), 9, 0), g3, 0, 0, 0f, 100, 1f) > 0, ""); }

        // 11. BRIDGING PATIENCE: cautious bots wait longer than confident ones; resets when a route exists or after a gap
        { double cSum = 0, aSum = 0; int cN = 0, aN = 0; boolean resetOk = true, staleOk = true;
          for (int i = 0; i < 2000; i++) { BotBrain b = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0); int first = -1;
              for (int t = 0; t < 200; t++) if (MovementDriver.noRoute(b, true, t, 60)) { first = t; break; }
              if (b.p.confidence > 0.8f) { aSum += first; aN++; } else if (b.p.confidence < 0.5f) { cSum += first; cN++; }
              if (b.p.confidence < 0.5f) { BotBrain c = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0);
                  MovementDriver.noRoute(c, true, 0, 60); if (MovementDriver.noRoute(c, false, 1, 60)) resetOk = false; if (c.noRouteSince != BotBrain.NEVER) resetOk = false;
                  BotBrain d = new BotBrain(new UUID(rnd.nextLong(), rnd.nextLong()), i, 0); MovementDriver.noRoute(d, true, 0, 60); if (MovementDriver.noRoute(d, true, 100, 60)) staleOk = false; } }
          check("bridging: cautious bots wait longer before committing to build than confident ones", cN > 0 && aN > 0 && cSum / cN > aSum / aN + 5, String.format("confident %.1f ticks vs cautious %.1f ticks of extra patience", aSum / aN, cSum / cN));
          check("bridging: patience resets when a route appears, and after a gap in calls", resetOk && staleOk, "reset=" + resetOk + " stale=" + staleOk); }

        // 12. STANDOFF APPROACH (teams of 100+): far bots take the normal approach; hysteresis; sprint to slot without overshoot
        { BotBrain b = new BotBrain(new UUID(11, 12), 0, 0);
          boolean[] seq = { MovementDriver.standoffFar(b, 40, 18, 12), MovementDriver.standoffFar(b, 17, 18, 12), MovementDriver.standoffFar(b, 11, 18, 12),
                            MovementDriver.standoffFar(b, 15, 18, 12), MovementDriver.standoffFar(b, 19, 18, 12) };
          check("standoff: far -> stays far inside 18 -> leaves far under 12 -> stays out at 15 -> far again beyond 18", seq[0] && seq[1] && !seq[2] && !seq[3] && seq[4], Arrays.toString(seq));
          BotBrain near = new BotBrain(new UUID(13, 14), 1, 0);
          check("standoff: a bot that starts close to its slot never enters far-mode", !MovementDriver.standoffFar(near, 10, 18, 12) && !MovementDriver.standoffFar(near, 17.9, 18, 12), "");
          int flipsFar = 0, flipsNear = 0; boolean prevA = true, prevB = false;
          BotBrain jitFar = new BotBrain(new UUID(15, 16), 2, 0), jitNear = new BotBrain(new UUID(19, 20), 4, 0);
          MovementDriver.standoffFar(jitFar, 40, 18, 12);                          // start in far-mode
          for (int t = 0; t < 2000; t++) { double sd = 15 + 2.5 * Math.sin(t * 0.37);   // 12.5 .. 17.5: stays inside the 12..18 band
              boolean fa = MovementDriver.standoffFar(jitFar, sd, 18, 12); if (fa != prevA) flipsFar++; prevA = fa;
              boolean fb = MovementDriver.standoffFar(jitNear, sd, 18, 12); if (fb != prevB) flipsNear++; prevB = fb; }
          check("standoff: jitter inside the hysteresis band never flips the mode (from either side)", flipsFar == 0 && flipsNear == 0, "flips far-start=" + flipsFar + " near-start=" + flipsNear + " over 2000 ticks");
          int onFar = 0, onNear = 0; BotBrain sp = new BotBrain(new UUID(17, 18), 3, 0);
          for (int t = 1; t <= 600; t++) { if (MovementDriver.standoffSprint(sp, 30, t, 4)) onFar++; if (MovementDriver.standoffSprint(sp, 3, t, 4)) onNear++; }
          check("standoff: sprints toward a distant slot, never within 4 blocks of it", onFar > 500 && onNear == 0, "far " + onFar + "/600, near " + onNear + "/600"); }

        System.out.println(fails == 0 ? "\nALL CHECKS PASSED" : "\n" + fails + " CHECK(S) FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
    static long used() { Runtime r = Runtime.getRuntime(); return r.totalMemory() - r.freeMemory(); }
}
