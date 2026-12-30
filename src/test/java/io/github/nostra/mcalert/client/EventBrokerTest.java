package io.github.nostra.mcalert.client;

import io.github.nostra.mcalert.model.AlertType;
import io.github.nostra.mcalert.model.FiringAlertMeta;
import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;
import org.semispace.SemiSpace;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

class EventBrokerTest {
    private final EventBroker broker = new EventBroker();
    private final List<AutoCloseable> toClose = new ArrayList<>(List.of(broker));
    private final String stream = UUID.randomUUID().toString();

    private static List<String> takeNames(BlockingQueue<AlertsUpdate> received, int count) throws InterruptedException {
        List<String> names = new ArrayList<>();
        while (names.size() < count) {
            names.add(next(received).alerts().getFirst().name());
        }
        return names;
    }

    private static <T> T next(BlockingQueue<T> queue) throws InterruptedException {
        T element = queue.poll(5, TimeUnit.SECONDS);
        assertNotNull(element, "Expected an event");
        return element;
    }

    private static FiringAlertMeta alert(String name) {
        return new FiringAlertMeta("resource", name, 1, Instant.now(), AlertType.ACTIVE, "");
    }

    @AfterEach
    void tearDown() throws Exception {
        for (AutoCloseable closeable : toClose) {
            closeable.close();
        }
    }

    @Test
    void eventIsOnlyTakenByTheListenerItIsAddressedTo() {
        var space = SemiSpace.retrieveSpace();
        String owner = UUID.randomUUID().toString();
        space.write(new StatusUpdate(owner, 1L, EndpointCallEnum.SUCCESS), 5_000L);
        space.write(new AlertsUpdate(owner, 2L, stream, List.of(alert("a"))), 5_000L);

        assertNull(space.takeIfExists(StatusUpdate.templateFor("other")));
        assertNull(space.takeIfExists(AlertsUpdate.templateFor("other")));
        assertEquals(EndpointCallEnum.SUCCESS, space.takeIfExists(StatusUpdate.templateFor(owner)).status());
        assertEquals("a", space.takeIfExists(AlertsUpdate.templateFor(owner)).alerts().getFirst().name());
    }

    @Test
    void allListenersOnAStreamGetEveryEventInOrder() throws InterruptedException {
        // Receiving the current state shows that registration is complete
        broker.publishAlerts(stream, List.of(alert("initial")));
        var first = listenTo(stream);
        var second = listenTo(stream);
        next(first);
        next(second);

        IntStream.range(0, 200).forEach(i -> broker.publishAlerts(stream, List.of(alert("alert-" + i))));

        List<String> expected = IntStream.range(0, 200).mapToObj(i -> "alert-" + i).toList();
        assertEquals(expected, takeNames(first, 200));
        assertEquals(expected, takeNames(second, 200));
    }

    @Test
    void pollWithoutAlertsIsDelivered() throws InterruptedException {
        var received = listenTo(stream);
        broker.publishAlerts(stream, List.of());
        assertEquals(List.of(), next(received).alerts());
    }

    @Test
    void lateListenerGetsCurrentState() throws InterruptedException {
        broker.publishAlerts(stream, List.of(alert("old")));
        broker.publishAlerts(stream, List.of(alert("current")));
        broker.publishStatus(EndpointCallEnum.FAILURE);

        assertEquals("current", next(listenTo(stream)).alerts().getFirst().name());

        BlockingQueue<StatusUpdate> statuses = new LinkedBlockingQueue<>();
        toClose.add(SpaceSubscription.toStatus(statuses::add));
        assertEquals(EndpointCallEnum.FAILURE, next(statuses).status());
    }

    @Test
    void listenerRegisteredBeforeTheBrokerIsPickedUp() throws InterruptedException {
        broker.close();
        var received = listenTo(stream);
        try (EventBroker lateBroker = new EventBroker()) {
            lateBroker.publishAlerts(stream, List.of(alert("a")));
            assertEquals("a", next(received).alerts().getFirst().name());
        }
    }

    @Test
    void listenerDoesNotGetEventsFromOtherStreams() throws InterruptedException {
        var received = listenTo(stream);
        broker.publishAlerts("not-" + stream, List.of(alert("wrong")));
        broker.publishAlerts(stream, List.of(alert("right")));
        assertEquals("right", next(received).alerts().getFirst().name());
    }

    @Test
    void failingHandlerStillGetsLaterEvents() throws InterruptedException {
        BlockingQueue<AlertsUpdate> received = new LinkedBlockingQueue<>();
        toClose.add(SpaceSubscription.toAlerts(stream, update -> {
            received.add(update);
            throw new ClassCastException("Expected in test");
        }));
        broker.publishAlerts(stream, List.of(alert("first")));
        assertEquals("first", next(received).alerts().getFirst().name());
        broker.publishAlerts(stream, List.of(alert("second")));
        assertEquals("second", next(received).alerts().getFirst().name());
    }

    private BlockingQueue<AlertsUpdate> listenTo(String key) {
        BlockingQueue<AlertsUpdate> received = new LinkedBlockingQueue<>();
        toClose.add(SpaceSubscription.toAlerts(key, received::add));
        return received;
    }
}
