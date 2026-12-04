package pcd.sketch01.solver;

import pcd.sketch01.model.Ball;
import pcd.sketch01.model.Board;
import pcd.sketch01.model.CollisionSolver;

import java.util.List;

/** The initial sequential solution: every pair of small balls is checked, O(n^2). */
public class SequentialSolver implements CollisionSolver {

    private final Board board;

    public SequentialSolver(Board board) {
        this.board = board;
    }

    @Override
    public void resolveCollisions() {
        List<Ball> balls = board.getBalls();
        for (int i = 0; i < balls.size() - 1; i++) {
            for (int j = i + 1; j < balls.size(); j++) {
                Ball.resolveCollision(balls.get(i), balls.get(j), board);
            }
        }
    }

    @Override
    public void shutdown() {}
}
