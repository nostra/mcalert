package io.github.nostra.mcalert.client;

import io.github.nostra.mcalert.model.FiringAlertMeta;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Singleton;
import org.semispace.SemiEventRegistration;
import org.semispace.SemiSpace;
import org.semispace.SemiSpaceInterface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/// Takes registrations from the space, and writes one copy of each event for every registered listener.
/// As each copy is addressed, a listener can take its own without depriving the others.
///
/// This needs to be a singleton without a client proxy, as there can only be one taking the registrations.
@Singleton
public class EventBroker implements AlertPublisher, AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(EventBroker.class);

    private final SemiSpaceInterface space = SemiSpace.retrieveSpace();
    private final Set<EventRegistration> listeners = new LinkedHashSet<>();
    private final Map<String, List<FiringAlertMeta>> latestAlerts = new HashMap<>();
    private final SemiEventRegistration registration;
    private EndpointCallEnum latestStatus;
    private long sequence;

    public EventBroker() {
        registration = SpaceSubscription.listen(space, EventRegistration.any(), this::takeRegistrations);
        // Listeners may have registered before the broker was created
        takeRegistrations();
    }

    public synchronized void publishStatus(EndpointCallEnum status) {
        latestStatus = status;
        listeners.stream()
            .filter(listener -> listener.kind() == StreamKind.STATUS)
            .forEach(listener -> sendStatus(listener, status));
    }

    @Override
    public synchronized void publishAlerts(String stream, List<FiringAlertMeta> alerts) {
        List<FiringAlertMeta> copy = List.copyOf(alerts);
        latestAlerts.put(stream, copy);
        listeners.stream()
            .filter(listener -> listener.kind() == StreamKind.ALERTS && stream.equals(listener.stream()))
            .forEach(listener -> sendAlerts(listener, copy));
    }

    private synchronized void takeRegistrations() {
        EventRegistration listener;
        while ((listener = space.takeIfExists(EventRegistration.any())) != null) {
            log.debug("Registering {}", listener);
            if (listeners.add(listener)) {
                sendCurrentState(listener);
            }
        }
    }

    /// Registration is asynchronous, so something may have been published before it got here
    private void sendCurrentState(EventRegistration listener) {
        switch (listener.kind()) {
            case STATUS -> {
                if (latestStatus != null) {
                    sendStatus(listener, latestStatus);
                }
            }
            case ALERTS -> {
                List<FiringAlertMeta> alerts = latestAlerts.get(listener.stream());
                if (alerts != null) {
                    sendAlerts(listener, alerts);
                }
            }
        }
    }

    private void sendStatus(EventRegistration listener, EndpointCallEnum status) {
        ++sequence;
        send(new StatusUpdate(listener.listenerId(), sequence, status));
    }

    private void sendAlerts(EventRegistration listener, List<FiringAlertMeta> alerts) {
        ++sequence;
        send(new AlertsUpdate(listener.listenerId(), sequence, listener.stream(), alerts));
    }

    /// Trouble with one listener shall neither affect the others, nor the polling
    private void send(AddressedEvent event) {
        try {
            space.write(event, SpaceSubscription.EVENT_LEASE_MS);
        } catch (RuntimeException e) {
            log.error("Could not send {}", event, e);
        }
    }

    @Override
    @PreDestroy
    public void close() {
        registration.getLease().cancel();
    }
}
