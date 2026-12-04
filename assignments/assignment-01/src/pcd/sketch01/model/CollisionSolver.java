package pcd.sketch01.model;

/**
 * Strategy to resolve the collisions among the small balls of a board.
 * Three implementations: sequential, multi-threaded, executor-based.
 */
public interface CollisionSolver {

    /** Resolves all the collisions among small balls. Returns when done. */
    void resolveCollisions();

    /** Releases the resources (threads) used by the solver. */
    void shutdown();
}
