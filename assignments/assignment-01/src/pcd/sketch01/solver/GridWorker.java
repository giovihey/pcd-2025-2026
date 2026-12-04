package pcd.sketch01.solver;

import pcd.sketch01.model.Grid;
import pcd.sketch01.util.BarrierSynch;
import pcd.sketch01.util.WorkerSynch;

/**
 * Agent of the thread-based solver: at each round it resolves the collisions
 * in its own range of rows, then meets the master at the barrier.
 * It interacts with the master only through the two monitors.
 */
public class GridWorker extends Thread {

    private final Grid grid;
    private final WorkerSynch startSynch;
    private final BarrierSynch barrier;
    private final int fromRow, toRow;

    public GridWorker(Grid grid, WorkerSynch startSynch, BarrierSynch barrier, int fromRow, int toRow) {
        this.grid = grid;
        this.startSynch = startSynch;
        this.barrier = barrier;
        this.fromRow = fromRow;
        this.toRow = toRow;
        setDaemon(true);
    }

    @Override
    public void run() {
        int gen = 0;
        try {
            while (true) {
                gen = startSynch.waitForStart(gen);
                try {
                    grid.resolveRows(fromRow, toRow);
                } catch (RuntimeException ex) {
                    ex.printStackTrace(); // still reach the barrier, to avoid blocking the master
                }
                barrier.hitAndWaitAll();
            }
        } catch (InterruptedException ex) {
            // shutdown
        }
    }
}
