package pcd.sketch01.controller;

import pcd.sketch01.model.Ball;
import pcd.sketch01.model.KickQueue;
import pcd.sketch01.model.V2d;

import java.util.Random;

/**
 * Active component playing as the bot, asynchronously with respect to the game loop.
 * It is not meant to be smart: when its ball is (almost) still, it kicks it in a
 * random direction, at most once every KICK_DELAY_MS. It interacts with the
 * game only by posting kicks in the KickQueue monitor.
 */
public class BotAgent extends Thread {

    private static final long POLL_MS = 100;
    private static final long KICK_DELAY_MS = 2000;
    private static final double VELOCITY_THRESHOLD = 0.05;
    private static final double KICK_POWER = 1.5;

    private final Ball botBall;
    private final KickQueue kicks;
    private final Random random = new Random();

    public BotAgent(Ball botBall, KickQueue kicks) {
        this.botBall = botBall;
        this.kicks = kicks;
        setDaemon(true);
    }

    @Override
    public void run() {
        long lastKick = System.currentTimeMillis();
        try {
            while (!isInterrupted()) {
                Thread.sleep(POLL_MS);
                long now = System.currentTimeMillis();
                if (botBall.getVel().abs() < VELOCITY_THRESHOLD && now - lastKick > KICK_DELAY_MS) {
                    double angle = random.nextDouble() * Math.PI * 2;
                    kicks.post(botBall, new V2d(Math.cos(angle) * KICK_POWER, Math.sin(angle) * KICK_POWER));
                    lastKick = now;
                }
            }
        } catch (InterruptedException ex) {
            // game over
        }
    }
}
