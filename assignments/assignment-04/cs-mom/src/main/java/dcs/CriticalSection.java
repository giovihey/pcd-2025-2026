package dcs;

import com.rabbitmq.client.Channel;

import java.io.IOException;
import java.util.concurrent.TimeoutException;

/**
 * A critical section that the process is inside: it holds the token. Closing it (try-with-resources)
 * leaves the section and gives the token back. Obtained with {@link CriticalSectionMiddleware#enter(String)}.
 */
public final class CriticalSection implements AutoCloseable {

    private final Channel channel;
    private final String consumerTag;
    private final long deliveryTag;
    private boolean released = false;

    CriticalSection(Channel channel, String consumerTag, long deliveryTag) {
        this.channel = channel;
        this.consumerTag = consumerTag;
        this.deliveryTag = deliveryTag;
    }

    /** Leaves the section. Calling it more than once has no effect. */
    @Override
    public synchronized void close() {
        if (released) {
            return;
        }
        released = true;
        try {
            channel.basicCancel(consumerTag);                     // stop being a consumer
            channel.basicNack(deliveryTag, false, true);   // give the token back (requeue)
            channel.close();
        } catch (IOException | TimeoutException | RuntimeException e) {
            // connection lost: the broker has already put the token back
        }
    }
}
