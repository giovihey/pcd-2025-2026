package pcd.sketch01.controller;

import pcd.sketch01.model.Board;
import pcd.sketch01.model.CollisionSolver;
import pcd.sketch01.model.GameManager;
import pcd.sketch01.view.View;
import pcd.sketch01.view.ViewModel;

/**
 * The game loop (master agent): at each frame it updates the model, checks the
 * end of the game, and renders. Human player (Swing thread) and bot (BotAgent)
 * play asynchronously, posting their kicks on the board's KickQueue.
 */
public class GameController {

    private final Board board;
    private final ViewModel viewModel;
    private final View view;
    private final CollisionSolver solver;

    private final BotAgent botAgent;
    private final GameManager gameManager;

    public GameController(Board board, ViewModel viewModel, View view, CollisionSolver solver) {
        this.board = board;
        this.viewModel = viewModel;
        this.view = view;
        this.solver = solver;

        this.botAgent = new BotAgent(board.getBotBall(), board.getKickQueue());
        this.gameManager = new GameManager(board);

        InputController inputController = new InputController(board.getKickQueue(), board.getPlayerBall());
        inputController.registerKeyListener(view.getFrame());
    }

    public void start() {
        viewModel.update(board, 0);
        waitABit();

        botAgent.start();

        long t0 = System.currentTimeMillis();
        long lastUpdateTime = t0;
        long frameCount = 0;

        while (!gameManager.isGameEnded()) {
            long frameStart = System.currentTimeMillis();

            // --- Model ---
            long elapsed = frameStart - lastUpdateTime;
            lastUpdateTime = frameStart;
            board.updateState(elapsed, solver);
            gameManager.updateGameState();

            // --- View: snapshot + render (blocks until Swing finishes painting) ---
            frameCount++;
            long dt = frameStart - t0;
            int fps = dt > 0 ? (int) (frameCount * 1000 / dt) : 0;
            viewModel.update(board, fps);
            view.render(); // RenderSynch paces the loop here
        }

        botAgent.interrupt();
        solver.shutdown();
        gameManager.printGameResult();
    }

    private void waitABit() {
        try {
            Thread.sleep(2000);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
