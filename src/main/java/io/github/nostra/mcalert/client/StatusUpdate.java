package io.github.nostra.mcalert.client;

/// The collated status of all endpoints, addressed to one listener
public record StatusUpdate(String listenerId, Long sequence, EndpointCallEnum status) implements AddressedEvent {
    static StatusUpdate templateFor(String listenerId) {
        return new StatusUpdate(listenerId, null, null);
    }
}
