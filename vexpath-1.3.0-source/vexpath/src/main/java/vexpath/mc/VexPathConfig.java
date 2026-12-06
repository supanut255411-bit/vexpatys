package vexpath.mc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/vexpath.json. Re-read automatically every ~5 s when the file changes: no restart, no commands. */
public final class VexPathConfig {
    // master
    public boolean enabled = true;

    // independent route choice over VexNav's shared flow field
    public boolean independentRoutes = true;
    public double routeSlackScale = 1.0;     // 0 = never leave the field's optimal step, 2 = tolerate twice the personal slack
    public int lookAheadCells = 3;
    public int routeRecheckTicks = 6;
    public boolean navMemory = true;         // remember cells this bot failed to enter

    // per-bot approach lanes (replaces ChaseSpread's shared plan)
    public boolean spreadLanes = true;
    public double spreadRadius = 6.0;        // base fan width in blocks; grows with the crowd around the bot
    public double spreadMax = 32.0;          // cap for the crowd-scaled fan width (bigger = wider army, more VexNav fields)

    // per-bot standoff release (replaces SpreadOut's team-wide ENGAGED flag; teams > 100 only, like VexBot)
    public boolean independentEngagement = true;

    // body faces its direction of travel while far from the target
    public boolean faceMovementWhenFar = true;
    public double faceTargetWithin = 9.0;    // closer than this, VexBot's own combat facing is untouched

    // head glances / scans while far (head and body are independent)
    public boolean attention = true;
    public double attentionBeyond = 12.0;

    // sprint & sprint-jump while pursuing from afar (VexBot's opening-walk gates only allow them within 5-11 / 10 blocks)
    public boolean sprintWhenFar = true;
    public double sprintFarDistance = 7.0;   // beyond this distance bots sprint per their personality's duty cycle
    public boolean hopWhenFar = true;        // personal sprint-jump windows while far (duty cycle follows jump frequency)
    public double hopFarDistance = 10.0;
    public boolean headroomCheck = true;     // never sprint-jump under a low ceiling
    public int sprintFoodFloor = 7;          // survival rule: hunger <= 6 cancels sprint. While chasing, top bots up to this level. 0 = off

    // teams of 100+: VexBot's standoff branch never sprints. Far from the slot, use VexBot's normal approach instead.
    public boolean standoffApproach = true;
    public double standoffFarEnter = 18.0;
    public double standoffFarExit = 12.0;

    // diagnostics: one line per minute listing which VexPath hooks fired and how often they changed something
    public boolean statsLog = true;
    public int statsLogTicks = 1200;

    // melee: small sideways nudge away from bots stacked on this one (added to VexBot's own strafe; forward untouched)
    public boolean combatSpacing = true;
    public double combatSpacingStrength = 1.0;

    // bridging: personal patience before committing blocks (additive to VexBot's own 20-tick "no route" rule)
    public boolean bridgePatience = true;
    public int bridgePatienceMaxTicks = 60;

    // performance
    public int maxRouteDecisionsPerTick = 600;
    public int maxBrains = 4096;

    private static volatile VexPathConfig current = new VexPathConfig();
    private static long lastModified = -1L;

    public static VexPathConfig get() { return current; }

    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("vexpath.json"); }

    public static void load() {
        Path p = path();
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (!Files.exists(p)) {
                Files.writeString(p, gson.toJson(new VexPathConfig()));
            }
            lastModified = Files.getLastModifiedTime(p).toMillis(); // set first: a broken file is not re-parsed every poll
            try (Reader r = Files.newBufferedReader(p)) {
                VexPathConfig c = gson.fromJson(r, VexPathConfig.class);
                if (c != null) {
                    c.sanitize();
                    current = c;
                    VexPathMod.LOGGER.info("VexPath config loaded");
                }
            }
        } catch (Exception e) {
            VexPathMod.LOGGER.warn("VexPath: could not read config/vexpath.json ({}); keeping previous settings", e.toString());
        }
    }

    public static void pollReload() {
        try {
            long m = Files.getLastModifiedTime(path()).toMillis();
            if (m != lastModified) load();
        } catch (IOException ignored) {
            // file removed or unreadable: keep current settings
        }
    }

    private void sanitize() {
        routeSlackScale = clamp(routeSlackScale, 0.0, 4.0);
        lookAheadCells = (int) clamp(lookAheadCells, 1, 6);
        routeRecheckTicks = (int) clamp(routeRecheckTicks, 1, 40);
        spreadRadius = clamp(spreadRadius, 0.0, 16.0);
        spreadMax = clamp(spreadMax, 0.0, 64.0);
        faceTargetWithin = clamp(faceTargetWithin, 4.0, 40.0);
        attentionBeyond = clamp(attentionBeyond, 6.0, 64.0);
        standoffFarExit = clamp(standoffFarExit, 4.0, 64.0);
        standoffFarEnter = clamp(standoffFarEnter, standoffFarExit + 2.0, 96.0);
        statsLogTicks = (int) clamp(statsLogTicks, 200, 72000);
        sprintFarDistance = clamp(sprintFarDistance, 3.0, 64.0);
        hopFarDistance = clamp(hopFarDistance, 4.0, 64.0);
        sprintFoodFloor = (int) clamp(sprintFoodFloor, 0, 20);
        combatSpacingStrength = clamp(combatSpacingStrength, 0.0, 3.0);
        bridgePatienceMaxTicks = (int) clamp(bridgePatienceMaxTicks, 0, 400);
        maxRouteDecisionsPerTick = (int) clamp(maxRouteDecisionsPerTick, 1, 100000);
        maxBrains = (int) clamp(maxBrains, 64, 100000);
    }

    private static double clamp(double v, double lo, double hi) {
        return Double.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }
}
