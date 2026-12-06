package vexpath.core;

/**
 * Read-only view of a shared navigation distance field (in VexBot: a VexNav flow field).
 * The field is shared, immutable data. Everything *chosen* from it is per-bot.
 */
public interface CostField {
    /** distance-to-goal cost at a cell, or Integer.MAX_VALUE if unreachable / outside the field */
    int dist(int x, int y, int z);

    /** true if the cell is plain flat standing space: free feet+head, solid floor, no hazard/special block */
    boolean flat(int x, int y, int z);
}
