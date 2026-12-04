package pcd.sketch01.util;

/**
 * Monitor to synchronise the game loop with the Swing thread:
 * the loop requests a render and waits until the panel has been painted.
 * Extra repaints triggered by Swing itself are harmless.
 */
public class RenderSynch {

    private boolean pending = false;

    public synchronized void requestRender() {
        pending = true;
    }

    public synchronized void notifyFrameRendered() {
        pending = false;
        notifyAll();
    }

    public synchronized void waitForFrameRendered() throws InterruptedException {
        while (pending) {
            wait();
        }
    }
}
