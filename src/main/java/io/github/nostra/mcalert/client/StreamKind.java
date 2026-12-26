package io.github.nostra.mcalert.client;

/// What a listener wants to be told about
public enum StreamKind {
    /// The collated status of all endpoints
    STATUS,
    /// The alerts of a single endpoint
    ALERTS
}
