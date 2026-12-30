package io.github.nostra.mcalert.tray;

import io.github.nostra.mcalert.client.AlertsUpdate;
import io.github.nostra.mcalert.model.AlertType;
import io.github.nostra.mcalert.model.FiringAlertMeta;

import java.awt.*;
import java.util.Arrays;

public class AlertMenuItem extends MenuItem {
    public static final String EMOJI_BOMB = "\uD83D\uDCA3";
    public static final String EMOJI_CHECKMARK = "\u2714\uFE0F";
    public static final String EMOJI_GREEN_CIRCLE = "\uD83D\uDFE2";
    public static final String EMOJI_RED_CIRCLE = "\uD83D\uDD34";
    public static final String EMOJI_SOON = "\uD83D\uDD1C";
    public static final String EMOJI_DEACTIVATE = "\u23F9";

    private final String key;

    /// @param endpointKey Name of endpoint, e.g. prometheus, grafana, etc
    public AlertMenuItem(String endpointKey) {
        super(EMOJI_SOON + " " + endpointKey);
        key = endpointKey;
    }

    /// Update label according to the outcome of the latest poll
    public void apply(AlertsUpdate update) {
        FiringAlertMeta[] keyAlerts = update.alerts().stream()
            .filter(a -> key.equals(a.resourceKey()))
            .toArray(FiringAlertMeta[]::new);

        if (keyAlerts.length > 0 && Arrays.stream(keyAlerts)
            .allMatch(alert -> alert.alertType() == AlertType.DEACTIVATED)) {
            setLabel(EMOJI_DEACTIVATE + " " + key);
            return;
        }

        if (Arrays.stream(keyAlerts).anyMatch(alert -> alert.alertType() == AlertType.NOT_POLLED)) {
            setLabel(EMOJI_SOON + " " + key);
            return;
        }

        // Check if we have any active alerts
        boolean hasActiveAlerts = keyAlerts.length > 0 && Arrays.stream(keyAlerts)
            .anyMatch(alert -> alert.alertType() == AlertType.ACTIVE);

        if (hasActiveAlerts) {
            setLabel(EMOJI_RED_CIRCLE + " " + key);
        } else {
            setLabel(EMOJI_GREEN_CIRCLE + " " + key);
        }
    }
}
