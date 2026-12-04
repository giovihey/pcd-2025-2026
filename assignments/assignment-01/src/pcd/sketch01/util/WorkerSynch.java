package pcd.sketch01.util;

/**
 * Monitor used by the master to signal "start of a new round" to a worker.
 * <p>
 * Each worker keeps the last generation it has seen: in this way a signal
 * issued before the worker is back to waiting is never lost.
 */
public class WorkerSynch {
    private int generation = 0;

    /**
     * Blocks until a generation newer than lastGen is available.
     * @return the new generation, to be passed in the next call
     */
    public synchronized int waitForStart(int lastGen) throws InterruptedException {
        while (generation == lastGen) {
            wait();
        }
        return generation;
    }

    public synchronized void signal() {
        generation++;
        notifyAll();
    }
}
