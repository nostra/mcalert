package io.github.nostra.mcalert.client;

import io.github.nostra.mcalert.model.FiringAlertMeta;

import java.util.List;

/// Everything a single poll of one endpoint resulted in, addressed to one listener
///
/// @param stream Endpoint key
/// @param alerts All alerts from the poll, possibly none
public record AlertsUpdate(String listenerId, Long sequence, String stream, List<FiringAlertMeta> alerts)
    implements AddressedEvent {
    static AlertsUpdate templateFor(String listenerId) {
        return new AlertsUpdate(listenerId, null, null, null);
    }
}
