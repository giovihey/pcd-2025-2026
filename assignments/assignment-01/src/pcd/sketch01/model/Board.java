package pcd.sketch01.model;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The model of the game: a passive component, with no threads inside.
 * The collisions among small balls are delegated to a CollisionSolver.
 */
public class Board {

    private List<Ball> balls;
    private Ball playerBall;
    private Ball botBall;
    private List<Hole> holes;
    private Boundary bounds;

    private final KickQueue kicks = new KickQueue();

    private int playerScore = 0;
    private int botScore = 0;

    public Board() {}

    public void init(BoardConf conf) {
        this.balls = new ArrayList<>(conf.getSmallBalls());
        this.playerBall = conf.getPlayerBall();
        this.botBall = conf.getBotBall();
        this.holes = new ArrayList<>(conf.getHoles());
        this.bounds = conf.getBoardBoundary();
    }

    /** One step of the simulation. Executed by the game loop only. */
    public void updateState(long dt, CollisionSolver solver) {
        applyKicks();
        updatePositions(dt);
        solver.resolveCollisions();   // small balls vs small balls (possibly in parallel)
        resolveMainBalls();
        handleHoles();
    }

    /** Applies the kicks posted by the human player and by the bot. */
    public void applyKicks() {
        for (var k : kicks.drain()) {
            k.ball().applyImpulse(k.impulse());
        }
    }

    /** Positions, friction, bounces on the borders. */
    public void updatePositions(long dt) {
        playerBall.updateState(dt, this);
        botBall.updateState(dt, this);
        for (var b : balls) {
            b.updateState(dt, this);
        }
    }

    /** Player and bot balls vs the small balls, and vs each other. */
    public void resolveMainBalls() {
        for (var b : balls) {
            Ball.resolveCollision(playerBall, b, this);
            Ball.resolveCollision(botBall, b, this);
        }
        Ball.resolveCollision(playerBall, botBall, this);
    }

    /** Removes the balls fallen in a hole, updating the scores. */
    public void handleHoles() {
        Iterator<Ball> it = balls.iterator();
        while (it.hasNext()) {
            Ball ball = it.next();
            for (Hole hole : holes) {
                double dx = ball.getPos().x() - hole.pos().x();
                double dy = ball.getPos().y() - hole.pos().y();
                if (Math.hypot(dx, dy) < hole.radius()) {
                    if (ball.getLastHitter() == Hitter.PLAYER) {
                        playerScore++;
                    } else if (ball.getLastHitter() == Hitter.BOT) {
                        botScore++;
                    }
                    it.remove();
                    break;
                }
            }
        }
    }

    public KickQueue getKickQueue() { return kicks; }
    public List<Ball> getBalls() { return balls; }
    public Ball getPlayerBall() { return playerBall; }
    public Ball getBotBall() { return botBall; }
    public List<Hole> getHoles() { return holes; }
    public Boundary getBounds() { return bounds; }
    public int getPlayerScore() { return playerScore; }
    public int getBotScore() { return botScore; }
}