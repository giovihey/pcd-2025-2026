package dcs;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.MessageProperties;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeoutException;

/**
 * Middleware for distributed critical sections, built on RabbitMQ with the TOKEN PASSING pattern.
 *
 * <p>A critical section is a queue that holds exactly ONE message, the token. A process enters the section
 * by consuming from the queue with a manual ack and {@code basicQos(1)} :
 * the broker delivers the token to one consumer at a time, and the holder does not acknowledge it while it is
 * inside. Leaving the section gives the token back to the queue ({@code basicNack} with requeue) and the broker
 * delivers it to the next waiting process. If the holder dies, its connection closes and the broker puts the
 * token back by itself. A process knows only the name of the section, nothing about the other processes.
 */
public final class CriticalSectionMiddleware implements AutoCloseable {

    private static final long LOST = -1L;   // put in the wait queue if the channel dies while waiting

    private final Connection connection;

    private CriticalSectionMiddleware(Connection connection) {
        this.connection = connection;
    }

    public static CriticalSectionMiddleware connect(String host) throws IOException, TimeoutException {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(host);
        // No automatic recovery: after a lost connection the broker gives the token to somebody else, so a
        // "recovered" consumer must not receive it again behind the back of the program.
        factory.setAutomaticRecoveryEnabled(false);
        return new CriticalSectionMiddleware(factory.newConnection());
    }

    /** Name of the queue that holds the token of the section {@code name}. */
    static String queueName(String name) {
        return "cs." + name;
    }

    /**
     * Creates the critical section {@code name}: a durable queue with ONE persistent message, the token.
     * To be done ONCE, before the processes use the section (for example with the program CreateSection):
     * a token that is held by a process is not in the queue, so it cannot be known from the queue whether the
     * token already exists, and creating it twice would give two tokens, i.e. no mutual exclusion.
     */
    public void createSection(String name) throws IOException, TimeoutException {
        try (Channel channel = connection.createChannel()) {
            channel.queueDeclare(queueName(name), true, false, false, null);
            channel.queuePurge(queueName(name));
            channel.basicPublish("", queueName(name), MessageProperties.PERSISTENT_TEXT_PLAIN,
                    "TOKEN".getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Enters the critical section {@code name}: blocks until the process holds the token.
     * Fails with an IOException if the section does not exist (see {@link #createSection(String)}).
     */
    public CriticalSection enter(String name) throws IOException, InterruptedException {
        Channel channel = connection.createChannel();
        BlockingQueue<Long> granted = new LinkedBlockingQueue<>();
        channel.addShutdownListener(cause -> granted.offer(LOST));
        try {
            channel.basicQos(1);   // one unacknowledged message at a time: the token
            String consumerTag = channel.basicConsume(queueName(name), false,   // autoAck = false
                    (tag, delivery) -> granted.offer(delivery.getEnvelope().getDeliveryTag()),
                    tag -> { });
            long deliveryTag = granted.take();   // waits until the broker delivers the token
            if (deliveryTag == LOST) {
                throw new IOException("connection with the broker lost while waiting for '" + name + "'");
            }
            return new CriticalSection(channel, consumerTag, deliveryTag);
        } catch (IOException | InterruptedException | RuntimeException e) {
            closeQuietly(channel);   // closing the channel gives the token back, if it had been delivered
            throw e;
        }
    }

    @Override
    public void close() throws IOException {
        connection.close();
    }

    private static void closeQuietly(Channel channel) {
        try {
            if (channel.isOpen()) {
                channel.close();
            }
        } catch (IOException | TimeoutException | RuntimeException ignored) {
            // already closed
        }
    }
}
