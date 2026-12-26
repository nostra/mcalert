package io.github.nostra.mcalert.client;

import org.semispace.SemiEventListener;
import org.semispace.SemiEventRegistration;
import org.semispace.SemiSpace;
import org.semispace.SemiSpaceInterface;
import org.semispace.event.SemiAvailabilityEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/// Registers a listener with the [EventBroker], and hands it the events addressed to it, in order.
public final class SpaceSubscription<E extends AddressedEvent> implements AutoCloseable {
    static final long EVENT_LEASE_MS = 10L * 60L * 1000L;
    private static final Logger log = LoggerFactory.getLogger(SpaceSubscription.class);
    /// Same duration for all listeners, as SemiSpace gets an integer overflow when comparing very different leases
    private static final long LISTENER_LEASE_MS = SemiSpace.ONE_DAY * 365L * 10L;
    private final SemiSpaceInterface space = SemiSpace.retrieveSpace();
    private final E template;
    private final Consumer<E> handler;
    private final SemiEventRegistration registration;

    private SpaceSubscription(StreamKind kind, String stream, Function<String, E> templateFactory, Consumer<E> handler) {
        String listenerId = UUID.randomUUID().toString();
        template = templateFactory.apply(listenerId);
        this.handler = handler;
        // Need to listen before registering, otherwise the first event could be missed
        registration = listen(space, template, this::takeAndHandleEvents);
        space.write(new EventRegistration(listenerId, kind, stream), EVENT_LEASE_MS);
    }

    public static SpaceSubscription<StatusUpdate> toStatus(Consumer<StatusUpdate> handler) {
        return new SpaceSubscription<>(StreamKind.STATUS, null, StatusUpdate::templateFor, handler);
    }

    /// @param stream Endpoint key
    public static SpaceSubscription<AlertsUpdate> toAlerts(String stream, Consumer<AlertsUpdate> handler) {
        Objects.requireNonNull(stream, "stream");
        return new SpaceSubscription<>(StreamKind.ALERTS, stream, AlertsUpdate::templateFor, handler);
    }

    /// Synchronized as SemiSpace does not create listener ids in a thread safe manner.
    ///
    /// @param onAvailable Called when a matching object is available, and not when it is taken or expires
    static synchronized SemiEventRegistration listen(SemiSpaceInterface space, Object template, Runnable onAvailable) {
        SemiEventListener<SemiAvailabilityEvent> listener = _ -> {
            try {
                onAvailable.run();
            } catch (RuntimeException e) {
                // SemiSpace would silently ignore some of these
                log.error("Trouble treating event for {}", template, e);
            }
        };
        return space.notify(template, listener, LISTENER_LEASE_MS);
    }

    /// Notifications may arrive concurrently and out of order. An earlier event is always in the space
    /// before a later one, so emptying the space and then sorting gives the correct order.
    private synchronized void takeAndHandleEvents() {
        Stream.generate(() -> space.takeIfExists(template))
            .takeWhile(Objects::nonNull)
            .sorted(Comparator.comparing(AddressedEvent::sequence))
            .toList()
            .forEach(this::handle);
    }

    private void handle(E event) {
        try {
            handler.accept(event);
        } catch (RuntimeException e) {
            log.error("Listener failed treating {}", event, e);
        }
    }

    @Override
    public void close() {
        registration.getLease().cancel();
    }
}
