package pcd.sketch01.controller;

import pcd.sketch01.model.Ball;
import pcd.sketch01.model.KickQueue;
import pcd.sketch01.model.V2d;

import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import javax.swing.JFrame;

/**
 * Handles the keyboard input of the player. It runs in the Swing thread and
 * only posts kicks in the KickQueue: the game loop applies them.
 */
public class InputController {

    private final KickQueue kicks;
    private final Ball playerBall;

    public InputController(KickQueue kicks, Ball playerBall) {
        this.kicks = kicks;
        this.playerBall = playerBall;
    }

    public void registerKeyListener(JFrame frame) {
        frame.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                handleKeyPressed(e);
            }
        });
        frame.setFocusable(true);
        frame.requestFocusInWindow();
    }

    /** UP, DOWN, LEFT, RIGHT add an impulse of module 1 to the velocity of the ball. */
    private void handleKeyPressed(KeyEvent e) {
        V2d impulse = switch (e.getKeyCode()) {
            case KeyEvent.VK_UP -> new V2d(0, 1);
            case KeyEvent.VK_DOWN -> new V2d(0, -1);
            case KeyEvent.VK_LEFT -> new V2d(-1, 0);
            case KeyEvent.VK_RIGHT -> new V2d(1, 0);
            default -> null;
        };
        if (impulse != null) {
            kicks.post(playerBall, impulse);
        }
    }
}
