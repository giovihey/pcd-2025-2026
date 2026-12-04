package pcd.sketch01.solver;

import pcd.sketch01.model.Board;
import pcd.sketch01.model.CollisionSolver;
import pcd.sketch01.model.Grid;
import pcd.sketch01.util.BarrierSynch;
import pcd.sketch01.util.WorkerSynch;

import java.util.ArrayList;
import java.util.List;

/**
 * Multi-threaded solver (agenda parallelism, master-workers):
 * the grid is split in nWorkers bands of rows, one per worker thread.
 * 
 * Each round: the master (caller) builds the grid, signals the workers and
 * waits at the barrier; then it resolves the few pairs across the bands.
 */
public class ThreadSolver implements CollisionSolver {

    private final Grid grid;
    private final BarrierSynch barrier;
    private final List<WorkerSynch> starts = new ArrayList<>();
    private final List<GridWorker> workers = new ArrayList<>();
    private final int[] bounds; // band i = rows [bounds[i], bounds[i+1])

    public ThreadSolver(Board board, int nWorkers) {
        this.grid = new Grid(board);
        int rows = grid.getRows();
        int n = Math.max(1, Math.min(nWorkers, rows));
        this.bounds = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            bounds[i] = i * rows / n;
        }
        this.barrier = new BarrierSynch(n + 1); // workers + master
        for (int i = 0; i < n; i++) {
            WorkerSynch start = new WorkerSynch();
            GridWorker worker = new GridWorker(grid, start, barrier, bounds[i], bounds[i + 1]);
            starts.add(start);
            workers.add(worker);
            worker.start();
        }
    }

    @Override
    public void resolveCollisions() {
        grid.build();
        for (WorkerSynch s : starts) {
            s.signal();
        }
        try {
            barrier.hitAndWaitAll();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return;
        }
        // pairs of balls belonging to two adjacent bands
        for (int i = 1; i < workers.size(); i++) {
            grid.resolveBoundary(bounds[i] - 1);
        }
    }

    @Override
    public void shutdown() {
        for (GridWorker w : workers) {
            w.interrupt();
        }
    }
}
