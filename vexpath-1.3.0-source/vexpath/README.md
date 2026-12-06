# VexPath 1.3.0 — per-bot movement addon for VexBot 3.2.5 (Minecraft 1.21.11, Fabric)

**Status: source. NOT yet built against real Minecraft, NOT yet run in a game.** Read "What is and is not verified" first.

## Why your bots only walked (found in the VexBot 3.2.5 source)

I traced every write of the sprint flag (`sprint-map` below). `PathFollower` never turns sprint **on** for ordinary land chasing, it only
turns it off, so sprint is decided entirely by whichever controller method is running. Four causes:

1. **The 100+ team standoff branch (the one that matters for an army).** For teams over 100 bots, `SpreadOut.standoffFor()` returns a slot
   ~10 blocks from the target and `SwordPvpController.tickSpecials()` walks every bot there with `pathFollower.chase(slot, target)`. That branch
   writes sprint **false** (on arrival) and never writes **true**, and the hop controller is not ticked there either. For a 1000-bot army that is
   the entire walk to the target: no sprint, no sprint-jump. *(VexPath 1.1.0 did not touch this branch, which is why it changed nothing for you.)*
2. **Opening-walk gates** (`tickMeleeExchange`, small teams and the last stretch): during the first 100 ticks of every fight, and again whenever the
   target changes, `ApproachStyle.shouldSprint()` is true only within 5–11 blocks and `shouldHop()` only within 10.
3. **Hop requires sprint.** `BunnyHopController` only hops while `bot.isSprinting()`, so causes 1 and 2 also remove sprint-jumping.
4. **Hunger.** `BotPlayerActionPack` cancels sprint every tick for a *moving* survival bot with hunger <= 6 (as vanilla does).

Checked and ruled out: `BotPlayer.setSprinting` (passes through), shield (only raised within 6 blocks), `careful()` (only at ledges/narrow gaps),
crit-jump `sprintOffForCrit` (close combat only), any "forward impulse" rule in the player or mixins (none).

## Why they sprint-hop but pile into one line / one spot (found in the chase code, fixed in 1.3.0)

In the chase (`tickMeleeExchange`) VexBot's goal is `target position + ChaseSpread offset`, and the offset is **zero inside 7 blocks**. So every bot's
goal collapses to the same point, the target's exact position, and a clear straight lane (<= 24 blocks) makes each bot walk a straight line at it.
Also the lateral lane was capped at +-6 blocks whatever the army size, so 1000 bots were still one narrow column.

1.3.0 replaces the offset (`ChaseSpread.offsetFor`) with two blended parts:
- **Far (>= 24 blocks): a crowd-scaled fan.** Each bot has a persistent lateral lane; the fan width grows with the crowd around it (6 + ~1.1*sqrt(neighbours),
  capped at `spreadMax` = 32), sampled every 8 ticks and only ever grows while the target is far (recomputing it from instantaneous density shrinks it as the
  army spreads and pulls the bots back together). Lanes are quantised to 5 blocks so bots share VexNav flow fields (VexNav caps at 48 and merges goals within 4 blocks).
- **Near (<= 8 blocks): its own slot on a ring around the target**, on the side the bot came from plus a personal angle (within about +-110 degrees), moved to the
  neighbouring slot when the slot is crowded. The ring radius is 55-90% of the bot's real `attackRange` (read from its controller), so a bot is in melee reach before it
  reaches the slot and never stalls there.
Requires VexBot's `chasespread` setting to be **on** (it is by default). If `hook is live: LANE` never appears in your log, `chasespread` is off for that team.

## The five other coupling points (v1.0, unchanged)

| # | VexBot class | Effect |
|---|---|---|
| 1 | `VexNav.waypoint` | one shared flow-field pointer for every bot → one walking line |
| 2 | `ChaseSpread` | one plan per target, ranked across all chasers |
| 3 | `SpreadOut.ENGAGED` | one timestamp per team: one bot in contact releases a 100+ team's standoff |
| 4 | `PathFollower.steerStrafe` | body turns to the target, walk is expressed as strafe/back → moonwalking around walls |
| 5 | `SwordPvpController.lookAtTarget` | head never leaves the enemy |

## What VexPath does (all via Mixin on VexBot's own classes, by name; VexBot is not a compile dependency)

| Hook | Change |
|---|---|
| `SpreadOut.standoffFor` RETURN | **For 100+ teams:** a bot far (> 18 blocks) from its standoff slot gets `null`, so it takes VexBot's normal approach (which sprints and hops, with the fixes below). Inside 12 blocks the standoff takes over again (hysteresis: no flip-flop). |
| `tickSpecials` after the standoff `chase()` | Keeps the bot **sprinting toward its slot** (personal duty cycle), never within 4 blocks of it (no overshoot). Acts only when `holdingStandoff && !atStandoff`. |
| `ApproachStyle.shouldSprint` call site | **Adds** sprint beyond `sprintFarDistance` (7) on a personal duty cycle (on >= 60 ticks, off >= 4, tendency >= 0.88 never pauses). VexBot's own "sprint" is never removed. |
| `ApproachStyle.shouldHop` call site | Adds hopping beyond `hopFarDistance` (10) for SMART mode. |
| `BunnyHopController.landingSafe` call site | Fires only when a hop is already due. Adds: **never jump under a low ceiling** (cell y+2 free here and 1–2 blocks ahead) and personal hop windows while far (duty ≈ jump frequency, works in ON mode too). Near the target VexBot's hop logic is untouched. |
| `PathFollower.steerStrafe` | Body faces its direction of travel while far (> `faceTargetWithin`, 9). Also keeps chasers sprint-capable: hunger < `sprintFoodFloor` (7) is topped up while chasing (`0` disables). |
| `SwordPvpController.meleeMove` | Small sideways nudge away from bots stacked on this one (2+ within 1.8 blocks), held 8–20 ticks, added to VexBot's strafe. Forward, cooldowns, combos, `MeleeWallGuard` untouched. |
| `PathFollower.reactiveChase` → `VexNav.noRoute` | Bridging personality: cautious bots wait up to 60 extra ticks before VexBot's own 20-tick "no route" rule can start a bridge. Block inventory, no-build-in-combat and width limits remain VexBot's. |
| `ChaseSpread.offsetFor` | per-bot crowd-scaled fan + own ring slot (see above). |
| `tickMeleeExchange` head | reads VexBot's `attackRange` so slot radii stay inside melee reach. |
| `VexNav.waypoint`, `SpreadOut`, `lookAtTarget` | per-bot route choice over the shared field, per-bot engagement, head attention. |

Personality = pure function of the bot's UUID (9 archetypes, 10 traits), stable for life, zero storage. Per-bot state is fixed-size, removed on
entity unload, plus a stale sweep and a hard cap. Every hook is wrapped in a per-feature kill-switch; all injectors are `require = 0` and the mixin
config is `required: false`, so a mismatch is skipped with a log line instead of crashing.

## How to tell, in your server log, whether it is working

Every hook logs **once** the first time it runs: `VexPath hook is live: SPRINT` (and `STANDOFF`, `STANDOFF_SPRINT`, `HOP_GATE`, `ROUTE`, ...).
Once a minute it logs `VexPath last 60s (hook fired/changed-something): SPRINT 4200/3900, STANDOFF 9000/8100, ...`. After 5 minutes it lists
hooks that never ran. So: `grep VexPath logs/latest.log`.
- No `VexPath found VexBot 3.2.5` line, or `Mixin apply failed`: the mod/mixins did not load. Send me the lines.
- `STANDOFF` never goes live with a 100+ team: the standoff mixin did not apply (or `spreadout` is off in VexBot's settings).
- `SPRINT` / `STANDOFF_SPRINT` live but bots still walk: send me the stats line; then it is hunger or a setting, not these gates.

## What is and is not verified

**Verified here (`sim/run-all.sh`, JDK 21):**
- Core compiles with `-Xlint:all`, zero warnings; the whole project type-checks against hand-written API stubs.
- 39 property checks, including: standoff hysteresis (no flip-flop inside the band), sprint toward a far slot but never within 4 blocks; far bots sprint 90–100% of ticks with no stutter (min on-run 122, min off-run 6) and breaks are unsynchronised;
  hop duty follows jump frequency (84% vs 49%); anti-stacking has the right sign, is bounded and does not jitter; cautious bots wait longer to
  bridge; one engaged bot does not release others; bounded memory; grid equals brute force; 100k brains created/removed retain no memory.
  Writing these found and fixed real bugs (a `Long.MIN_VALUE` overflow that would have re-created the team-wide release, a failure window that never
  opened, an uninitialised lane).
- 28 adapter checks (incl. the standoff entry points and the stats log): `RouteAdapter` and `MovementAdapter` against a fake VexNav field in the real layout: ~5,000 overrides with 0 invalid waypoints, 300/300 bots
  cross a wall through a field rebuild with a shifted origin; hunger floor, ceiling check (above and ahead), sprint passthrough and config switches behave.
- Open-field **arrival** simulation (`sim/Arrival.java`; straight walk at the goal, no obstacles, no collisions, NOT Minecraft). Everyone arrives at every size:

| bots | sectors of the target used (of 12), baseline -> VexPath | arc covered | column width std mid-way (blocks) |
|---|---|---|---|
| 10 | 2 -> 5 | 8 -> 96 deg | 1.2 -> 2.0 |
| 50 | 2 -> 6 | 13 -> 155 deg | 1.7 -> 3.1 |
| 200 | 2 -> 7 | 15 -> 353 deg | 1.5 -> 4.7 |
| 500 | 2 -> 10 | 17 -> 357 deg | 1.5 -> 6.2 |
| 1000 | 2 -> 10 | 18 -> 360 deg | 1.6 -> 6.6 |

  Baseline = the whole army on one spot (worst stack = every bot). VexPath: worst stack about 30% of the army at 1000 bots; in a real fight they cannot all
  stand within reach of one target anyway, so the outer ones queue and mill around, as in a normal crowd. Writing the checks for this found a real bug (a new bot kept
  the default slot, east of the target, for up to 29 ticks) and a feedback loop (fan width shrinking as the army spread).
- Route-diversity simulation of VexNav's *semantics* (open field, same start cluster; everyone arrives at every size):

| bots | distinct routes (baseline → VexPath) | peak bots in one cell | µs / decision |
|---|---|---|---|
| 10 | 10 → 10 | 3 → 2 | 13.7 |
| 100 | 79 → 92 | 11 → 6 | 7.5 |
| 500 | 162 → 373 | 39 → 19 | 16.4 |
| 1000 | 169 → 600 | 74 → 30 | 20.2 |

**NOT verified:**
1. **Never compiled against real Minecraft/Fabric.** Mojang-mapping names I used from memory (`setYHeadRot`, `onGround`, `getFoodData`/`setFoodLevel`,
   `getDeltaMovement`, `getCollisionShape`, `BlockPos.containing`, `MutableBlockPos.set`) may need a one-line fix. CI will tell you.
2. **Mixins never applied to the real VexBot 3.2.5 jar.** In `latest.log` you want `VexPath found VexBot 3.2.5` and no `Mixin apply failed` for
   `vexpath.mixins.json`. Riskiest: the `@Local long now` capture in `SpreadOutMixin`, and name-only INVOKE targets (`noRoute`, `landingSafe`).
3. **No in-game TPS/MSPT/CPU/memory numbers.** Your 500/1000-bot matrix exists only as the simulation above (no collisions, no combat, baseline
   models only the shared pointer). In open terrain the field alone only widens routes within the near-optimal band; the wide fan-out comes from the
   per-bot lanes, which the grid sim does not model. Not simulated at all: moving target, ravines, a real narrow-passage crowd, cross-bot collisions.
4. The sim's baseline is slower per path only because my replica has no string-pulling (the real VexNav does): no claim of shorter paths.
5. **Sprint/hop have never been observed in a game, and my first fix (1.1.0) missed the main cause.** The causes above are read from code. Use the log lines above to confirm.
6. `sprintFoodFloor` changes a survival rule for chasing bots (it also stops them starving). It is ON by default because you asked for sprinting; set `0` to disable.

## Spec chapters: honest status

| Chapters | Status |
|---|---|
| 1–4, 6, 14, 15 (shared decisions, spreading, memory, crowd flow) | Addressed at the real coupling points. VexBot was already per-bot elsewhere, so not re-implemented. |
| 5 (curved wall avoidance) | Partly: the field already routes around walls; VexPath adds clearance + look-ahead. VexBot's no-field fallback "bump, wait, sidestep" in `reactiveChase` is **unchanged**. |
| 7 (combat movement) | Added anti-stacking in melee. VexBot's strafe/feint/combo/w-tap engine is deliberately untouched (spec: preserve combat, no artificial advantages). No new retreat/disengage behaviour. |
| 8 (movement engine) | Sprint and sprint-jump fixed and personalised; ceiling check added; stutter prevented. Acceleration/deceleration, pauses, crouching and backward movement already exist in VexBot (`approachInput` ramp, `ApproachStyle` pauses, careful/crouch, `meleeBack`). Landing recovery not addressed. |
| 9 (rotation) | Far-chase only: body = travel direction, head = glances/scans. |
| 10, 11 (personalities, imperfections) | Drive routes, lanes, engagement delay, attention, turn speed, sprint/hop duty cycles, anti-stack strength, bridging patience. Not every trait drives behaviour (strafing tendency, risk tolerance for routes only). |
| 12 (bridging) | VexBot already checks inventory, necessity (`noRoute`), width cap, combat and cooldown. Added personal patience. Not added: choosing crossing points, "resource-conscious" modes. |
| 13 (environment) | VexNav already handles lava, fire, magma, cactus, berries, powder snow, dripstone, webs, drops (≤5, 3 safe), gaps (≤3), ladders, doors, water. Untouched; I only added hazard-adjacent exclusion for diversified steps. |
| 16 (performance) | Designed in; unmeasured in game. |
| 19 (config) | `config/vexpath.json`, hot-reloaded ~5 s, per-feature switches, no commands. |
| 20, 22 (stress tests, acceptance) | **Not claimable** until built and run with real bots. |

## Build

`gradle.properties` pins Minecraft 1.21.11, Loader 0.18.4, Fabric API 0.141.1+1.21.11, Loom `1.14-SNAPSHOT`, Gradle 9.2.1. I could not resolve these
offline; bump if one fails. Push to GitHub: CI runs `sim/run-all.sh`, then `gradle build`, and uploads `build/libs/vexpath-1.1.0.jar`.

## Config (`config/vexpath.json`)

Routes: `independentRoutes`, `routeSlackScale`, `lookAheadCells`, `routeRecheckTicks`, `navMemory`. Lanes: `spreadLanes`, `spreadRadius`, `spreadMax`.
Engagement: `independentEngagement`. Facing/attention: `faceMovementWhenFar`, `faceTargetWithin`, `attention`, `attentionBeyond`.
Movement: `sprintWhenFar`, `sprintFarDistance`, `hopWhenFar`, `hopFarDistance`, `headroomCheck`, `sprintFoodFloor`.
Melee: `combatSpacing`, `combatSpacingStrength`. Bridging: `bridgePatience`, `bridgePatienceMaxTicks`. Perf: `maxRouteDecisionsPerTick`, `maxBrains`, `enabled`.

## Known limitations

- Per-bot lanes shift goals; VexNav builds one field per distinct goal (cap 48, off-thread). If fields churn, lower `spreadRadius`.
- The spatial grid is shared across dimensions.
- `lookAtTarget` also runs right after a pearl throw (12–36 blocks); if pearl aim looks off, set `attention` to `false`.
- Only VexBot **3.2.5** was read; other versions log a warning and unmatched hooks are skipped.
