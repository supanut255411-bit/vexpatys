package vexpath.core;

/**
 * Per-bot movement context. This is a *classification owned by each bot*, used by VexPath's own decisions
 * (attention, spread, route choice). It never drives VexBot's combat code and is never shared between bots.
 */
public enum CombatState {
    IDLE, EXPLORING, APPROACHING, PURSUING, CLOSING, ENGAGING, STRAFING, REPOSITIONING,
    RETREATING, OBSERVING, NAVIGATING, OBSTRUCTED, BRIDGING, CROSSING, RECOVERING
}
