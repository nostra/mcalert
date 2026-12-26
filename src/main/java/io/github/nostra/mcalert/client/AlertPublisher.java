package io.github.nostra.mcalert.client;

import io.github.nostra.mcalert.model.FiringAlertMeta;

import java.util.List;

@FunctionalInterface
public interface AlertPublisher {
    /// @param stream Endpoint key
    void publishAlerts(String stream, List<FiringAlertMeta> alerts);
}
