package pcd.sketch01.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Monitor collecting the kicks (impulses) requested by the players.
 * 
 * Producers: the Swing thread (human player) and the bot agent.
 * Consumer: the game loop, which drains the queue once per frame and applies
 * the impulses, so the state of the balls is modified by a single thread.
 */
public class KickQueue {

    public record Kick(Ball ball, V2d impulse) {}

    private final List<Kick> pending = new ArrayList<>();

    public synchronized void post(Ball ball, V2d impulse) {
        pending.add(new Kick(ball, impulse));
    }

    /** Non-blocking: returns (and removes) the kicks posted so far. */
    public synchronized List<Kick> drain() {
        List<Kick> copy = new ArrayList<>(pending);
        pending.clear();
        return copy;
    }
}
