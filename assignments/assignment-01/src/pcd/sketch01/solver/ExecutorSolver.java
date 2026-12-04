package pcd.sketch01.solver;

import pcd.sketch01.model.Board;
import pcd.sketch01.model.CollisionSolver;
import pcd.sketch01.model.Grid;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Task-based solver (master-workers with a bag of tasks, Java Executor framework):
 * the grid is split in many bands of rows (more than the threads), each band is
 * a task. The master submits all the tasks and waits for the results (futures);
 * then it resolves the pairs across the bands.
 * 
 * Having more tasks than threads lets the executor balance the load, when the
 * balls are concentrated in few rows.
 */
public class ExecutorSolver implements CollisionSolver {

    private final Grid grid;
    private final ExecutorService executor;
    private final List<Callable<Void>> tasks = new ArrayList<>();
    private final int[] bounds; // band i = rows [bounds[i], bounds[i+1])

    public ExecutorSolver(Board board, int nThreads, int nBands) {
        this.grid = new Grid(board);
        int rows = grid.getRows();
        int n = Math.max(1, Math.min(nBands, rows));
        this.bounds = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            bounds[i] = i * rows / n;
        }
        this.executor = Executors.newFixedThreadPool(nThreads, r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        for (int i = 0; i < n; i++) {
            final int from = bounds[i], to = bounds[i + 1];
            tasks.add(() -> {
                grid.resolveRows(from, to);
                return null;
            });
        }
    }

    @Override
    public void resolveCollisions() {
        grid.build();
        try {
            for (Future<Void> f : executor.invokeAll(tasks)) {
                f.get(); // also propagates the exceptions of the tasks
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return;
        } catch (ExecutionException ex) {
            throw new RuntimeException(ex.getCause());
        }
        for (int i = 1; i < tasks.size(); i++) {
            grid.resolveBoundary(bounds[i] - 1);
        }
    }

    @Override
    public void shutdown() {
        executor.shutdownNow();
    }
}
