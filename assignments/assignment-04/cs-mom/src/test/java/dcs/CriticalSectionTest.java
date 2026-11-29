package dcs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;

/**
 * Tests with a REAL RabbitMQ on localhost (or on $RABBITMQ_HOST). Each "client" has its own middleware, i.e. its
 * own connection to the broker, as if it were a different process. If no broker is running the tests are skipped.
 */
class CriticalSectionTest {

    private static final String HOST = System.getenv().getOrDefault("RABBITMQ_HOST", "localhost");
    private static final boolean BROKER_UP = brokerAvailable();

    private static boolean brokerAvailable() {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(HOST);
        factory.setConnectionTimeout(1000);
        try (Connection connection = factory.newConnection()) {
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static CriticalSectionMiddleware client() throws Exception {
        return CriticalSectionMiddleware.connect(HOST);
    }

    /** A new section, with a name that no other test uses. */
    private static String newSection() throws Exception {
        String name = "test-" + UUID.randomUUID();
        try (CriticalSectionMiddleware admin = client()) {
            admin.createSection(name);
        }
        return name;
    }

    private static void deleteSection(String name) throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(HOST);
        try (Connection connection = factory.newConnection(); Channel channel = connection.createChannel()) {
            channel.queueDelete(CriticalSectionMiddleware.queueName(name));
        }
    }

    /** A client that asks to enter in the background: the latch tells when it is inside. */
    private static Future<?> enterInBackground(ExecutorService pool, CriticalSectionMiddleware client,
                                               String section, CountDownLatch entered) {
        return pool.submit(() -> {
            try (CriticalSection cs = client.enter(section)) {
                entered.countDown();
            }
            return null;
        });
    }

    @Test
    void noUpdateIsLostWithManyClients() throws Exception {
        assumeTrue(BROKER_UP);
        String section = newSection();
        int clients = 6;
        int times = 15;
        AtomicInteger counter = new AtomicInteger();   // read-then-write below is NOT atomic: it needs the section
        AtomicInteger inside = new AtomicInteger();
        AtomicInteger maxInside = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(clients);
        List<Future<?>> done = new ArrayList<>();
        for (int c = 0; c < clients; c++) {
            done.add(pool.submit(() -> {
                try (CriticalSectionMiddleware middleware = client()) {
                    for (int i = 0; i < times; i++) {
                        try (CriticalSection cs = middleware.enter(section)) {
                            maxInside.accumulateAndGet(inside.incrementAndGet(), Math::max);
                            int value = counter.get();
                            Thread.sleep(1);                   // widens the window of the race
                            counter.set(value + 1);
                            inside.decrementAndGet();
                        }
                    }
                }
                return null;
            }));
        }
        for (Future<?> f : done) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(clients * times, counter.get());
        assertEquals(1, maxInside.get());
        deleteSection(section);
    }

    @Test
    void aWaitingClientEntersWhenTheHolderLeaves() throws Exception {
        assumeTrue(BROKER_UP);
        String section = newSection();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (CriticalSectionMiddleware a = client(); CriticalSectionMiddleware b = client()) {
            CountDownLatch entered = new CountDownLatch(1);
            CriticalSection held = a.enter(section);
            Future<?> waiter = enterInBackground(pool, b, section, entered);

            assertFalse(entered.await(300, TimeUnit.MILLISECONDS), "the second client must wait");
            held.close();
            assertTrue(entered.await(5, TimeUnit.SECONDS), "the second client did not receive the token");
            waiter.get(5, TimeUnit.SECONDS);
        }
        pool.shutdown();
        deleteSection(section);
    }

    @Test
    void ifTheHolderDiesTheNextClientEnters() throws Exception {
        assumeTrue(BROKER_UP);
        String section = newSection();
        CriticalSectionMiddleware holder = client();
        CriticalSectionMiddleware waiting = client();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch entered = new CountDownLatch(1);

        holder.enter(section);                                  // never left: the process "crashes"
        Future<?> waiter = enterInBackground(pool, waiting, section, entered);

        assertFalse(entered.await(300, TimeUnit.MILLISECONDS), "the second client must wait");
        holder.close();                                          // the connection dies, the token goes back to the queue
        assertTrue(entered.await(5, TimeUnit.SECONDS), "the broker did not give the token to the waiting client");

        waiter.get(5, TimeUnit.SECONDS);
        pool.shutdown();
        waiting.close();
        deleteSection(section);
    }

    @Test
    void differentSectionsDoNotBlockEachOther() throws Exception {
        assumeTrue(BROKER_UP);
        String x = newSection();
        String y = newSection();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (CriticalSectionMiddleware a = client(); CriticalSectionMiddleware b = client()) {
            try (CriticalSection inX = a.enter(x)) {
                CountDownLatch entered = new CountDownLatch(1);
                enterInBackground(pool, b, y, entered);
                assertTrue(entered.await(3, TimeUnit.SECONDS), "a different section must be free");
            }
        }
        pool.shutdown();
        deleteSection(x);
        deleteSection(y);
    }

    @Test
    void leavingTwiceDoesNotCreateASecondToken() throws Exception {
        assumeTrue(BROKER_UP);
        String section = newSection();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (CriticalSectionMiddleware a = client(); CriticalSectionMiddleware b = client();
             CriticalSectionMiddleware c = client()) {
            CriticalSection first = a.enter(section);
            first.close();
            first.close();                                         // no effect

            CriticalSection second = b.enter(section);             // b is inside...
            CountDownLatch entered = new CountDownLatch(1);
            enterInBackground(pool, c, section, entered);
            assertFalse(entered.await(300, TimeUnit.MILLISECONDS), "there is only one token: c must wait");
            second.close();
            assertTrue(entered.await(5, TimeUnit.SECONDS));
        }
        pool.shutdown();
        deleteSection(section);
    }

    @Test
    void enteringASectionThatDoesNotExistFails() throws Exception {
        assumeTrue(BROKER_UP);
        try (CriticalSectionMiddleware middleware = client()) {
            assertThrows(IOException.class, () -> middleware.enter("never-created-" + UUID.randomUUID()));
        }
    }
}
