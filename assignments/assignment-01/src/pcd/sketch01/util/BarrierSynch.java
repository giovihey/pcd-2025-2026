package pcd.sketch01.util;

/**
 * Cyclic barrier: nParticipants threads call hitAndWaitAll() and are all
 * released when the last one arrives. It can be reused for many rounds.
 */
public class BarrierSynch {
    private final int nParticipants;
    private int nArrived;
    private int generation;

    public BarrierSynch(int nParticipants) {
        this.nParticipants = nParticipants;
        this.nArrived = 0;
        this.generation = 0;
    }

    public synchronized void hitAndWaitAll() throws InterruptedException {
        int myGeneration = generation;
        nArrived++;
        if  (nArrived < nParticipants) {
            while (generation == myGeneration) {
                wait();
            }
        } else {
            nArrived = 0;
            generation++;
            notifyAll();
        }
    }
}
