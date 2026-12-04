package pcd.sketch01.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Uniform grid used as broad phase: a small ball can collide only with balls in
 * its own cell or in the adjacent ones.
 * 
 * Concurrency: build() is executed by one thread only. Then different threads
 * can call resolveRows() on disjoint ranges of rows at the same time: they touch
 * disjoint sets of balls, so no locking is needed. The pairs of balls across two
 * adjacent ranges are resolved afterwards by resolveBoundary(), by one thread.
 */
public class Grid {

    private final Board board;
    private final double x0, y0, cellSize;
    private final int cols, rows;
    private final List<Ball>[] cells;

    @SuppressWarnings("unchecked")
    public Grid(Board board) {
        this.board = board;
        Boundary b = board.getBounds();
        double maxRadius = 0;
        for (Ball ball : board.getBalls()) {
            maxRadius = Math.max(maxRadius, ball.getRadius());
        }
        // a cell is at least as large as the diameter of the biggest ball
        this.cellSize = Math.max(2 * maxRadius, 0.01);
        this.x0 = b.x0();
        this.y0 = b.y0();
        this.cols = (int) ((b.x1() - x0) / cellSize) + 1;
        this.rows = (int) ((b.y1() - y0) / cellSize) + 1;
        this.cells = new List[cols * rows];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = new ArrayList<>();
        }
    }

    public int getRows() {
        return rows;
    }

    /** Puts every small ball in its cell. To be called by a single thread. */
    public void build() {
        for (List<Ball> cell : cells) {
            cell.clear();
        }
        for (Ball ball : board.getBalls()) {
            int cx = clamp((int) Math.floor((ball.getPos().x() - x0) / cellSize), cols);
            int cy = clamp((int) Math.floor((ball.getPos().y() - y0) / cellSize), rows);
            cells[cx + cy * cols].add(ball);
        }
    }

    /**
     * Resolves the collisions between balls that are both in the rows
     * [fromRow, toRow). Each pair is considered once: inside a cell, and between
     * a cell and its 4 "forward" neighbours (right, and the 3 cells below).
     */
    public void resolveRows(int fromRow, int toRow) {
        for (int row = fromRow; row < toRow; row++) {
            for (int col = 0; col < cols; col++) {
                List<Ball> cell = cells[col + row * cols];
                if (cell.isEmpty()) continue;

                resolveInside(cell);
                resolveBetween(cell, col + 1, row);
                if (row + 1 < toRow) {
                    resolveBetween(cell, col - 1, row + 1);
                    resolveBetween(cell, col, row + 1);
                    resolveBetween(cell, col + 1, row + 1);
                }
            }
        }
    }

    /** Resolves the collisions between the balls in row and those in row + 1. */
    public void resolveBoundary(int row) {
        if (row + 1 >= rows) return;
        for (int col = 0; col < cols; col++) {
            List<Ball> cell = cells[col + row * cols];
            if (cell.isEmpty()) continue;
            resolveBetween(cell, col - 1, row + 1);
            resolveBetween(cell, col, row + 1);
            resolveBetween(cell, col + 1, row + 1);
        }
    }

    private void resolveInside(List<Ball> cell) {
        int size = cell.size();
        for (int i = 0; i < size - 1; i++) {
            Ball a = cell.get(i);
            for (int j = i + 1; j < size; j++) {
                Ball b = cell.get(j);
                if (overlaps(a, b)) Ball.resolveCollision(a, b, board);
            }
        }
    }

    private void resolveBetween(List<Ball> cell, int col, int row) {
        if (col < 0 || col >= cols) return;
        List<Ball> other = cells[col + row * cols];
        if (other.isEmpty()) return;
        for (Ball a : cell) {
            for (Ball b : other) {
                if (overlaps(a, b)) Ball.resolveCollision(a, b, board);
            }
        }
    }

    // no sqrt: squared distance check
    private boolean overlaps(Ball a, Ball b) {
        double dx = a.getPos().x() - b.getPos().x();
        double dy = a.getPos().y() - b.getPos().y();
        double r = a.getRadius() + b.getRadius();
        return dx * dx + dy * dy < r * r;
    }

    private static int clamp(int v, int size) {
        return Math.max(0, Math.min(size - 1, v));
    }
}
