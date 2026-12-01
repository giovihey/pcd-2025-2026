# Exercise 3 - Distributed critical sections with RabbitMQ

Java project (JDK 17+), Gradle. A small middleware for critical sections of processes in a distributed system, built on a MOM (RabbitMQ) with token passing.

## Use
```java
try (CriticalSectionMiddleware middleware = CriticalSectionMiddleware.connect("localhost")) {
    try (CriticalSection section = middleware.enter("printer")) {   // blocks until this process holds the token
        // critical section
    }                                                               // leaving gives the token back
}
```
A process knows only the name of the section, nothing about the other processes.

## How it works
- A section is a durable queue `cs.<name>` that holds ONE persistent message, the token.
- `enter`: `basicQos(1)` and `basicConsume` with manual ack (as `Test1_Receive` of the lab): the broker delivers the token to one consumer at a time, and the holder does not acknowledge it while it is inside.
- leaving: `basicCancel` and `basicNack(requeue = true)`: the token goes back to the queue and the broker delivers it to the next waiting process.
- if the holder dies, its connection closes and the broker puts the token back by itself.

## Run RabbitMQ
    docker run -it --rm --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:4-management
(or the Windows installer). Default user guest/guest on localhost; another host: environment variable `RABBITMQ_HOST`.

## Tests
    .\gradlew.bat test
They use the real broker; if none is running they are skipped (not failed).

## Limits
- A process that is slow but alive and loses the connection can find the token given to somebody else. Automatic connection recovery is disabled on purpose.
- RabbitMQ closes the channel of a consumer that does not acknowledge for 30 minutes (`consumer_timeout`): sections must be shorter.
- The order is the one of the broker (round robin among the waiting consumers), not a strict FIFO.
