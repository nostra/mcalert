package io.github.nostra.mcalert.client;

/// Event which is meant for exactly one listener, and which that listener takes from the space.
public sealed interface AddressedEvent permits StatusUpdate, AlertsUpdate {
    String listenerId();

    /// Increases for each event, as the space does not deliver in order
    Long sequence();

    /// SemiSpace only matches on public fields and getters, not on record accessors. Without
    /// this method, a listener would take events belonging to other listeners.
    @SuppressWarnings("unused")
    default String getListenerId() {
        return listenerId();
    }
}
