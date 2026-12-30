package io.github.nostra.mcalert.client;

/// Written to the space by a listener, and taken by the [EventBroker].
///
/// @param stream Endpoint key, or null when kind is [StreamKind#STATUS]
public record EventRegistration(String listenerId, StreamKind kind, String stream) {
    /// Template which matches any registration
    static EventRegistration any() {
        return new EventRegistration(null, null, null);
    }
}
