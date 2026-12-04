package pcd.sketch01;

import pcd.sketch01.controller.GameController;
import pcd.sketch01.controller.LargeBoardConf;
import pcd.sketch01.controller.MassiveBoardConf;
import pcd.sketch01.controller.MinimalBoardConf;
import pcd.sketch01.model.Board;
import pcd.sketch01.model.CollisionSolver;
import pcd.sketch01.solver.ExecutorSolver;
import pcd.sketch01.solver.SequentialSolver;
import pcd.sketch01.solver.ThreadSolver;
import pcd.sketch01.view.View;
import pcd.sketch01.view.ViewModel;

public class Sketch01 {

	public static void main(String[] argv) {

		/*
		 * Different board configs to try:
		 * - minimal: 2 small balls
		 * - large: 400 small balls
		 * - massive: 4500 small balls
		 */
		//var boardConf = new MinimalBoardConf();
		var boardConf = new LargeBoardConf();
		//var boardConf = new MassiveBoardConf();

		Board board = new Board();
		board.init(boardConf);

		/*
		 * Different versions of the game, i.e. ways to resolve the collisions among small balls:
		 * - sequential: the initial sequential solution
		 * - threads: multi-threaded version (platform threads, monitors)
		 * - executor: task-based version (Executor framework)
		 */
		int cores = Runtime.getRuntime().availableProcessors();
		//CollisionSolver solver = new SequentialSolver(board);
		CollisionSolver solver = new ThreadSolver(board, cores);
		//CollisionSolver solver = new ExecutorSolver(board, cores, 4 * cores);

		// --- View ---
		ViewModel viewModel = new ViewModel();
		View view = new View(viewModel, 1200, 800);

		// --- Controller (game loop) ---
		GameController controller = new GameController(board, viewModel, view, solver);
		controller.start();  // blocks until game ends

		System.exit(0);
	}
}
