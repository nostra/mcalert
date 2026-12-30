package io.github.nostra.mcalert.tray;

import io.github.nostra.mcalert.client.AlertsUpdate;
import io.github.nostra.mcalert.model.AlertType;
import io.github.nostra.mcalert.model.FiringAlertMeta;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;

import java.time.Instant;
import java.util.List;

@DisabledIfEnvironmentVariable(named = "GITHUB_ACTIONS", matches = "true",
    disabledReason = "Github is headless, and cannot build AWT class")
class AlertMenuItemUnitTest {
    private static AlertsUpdate update(FiringAlertMeta... alerts) {
        return new AlertsUpdate("listener", 1L, "testKey", List.of(alerts));
    }

    @Test
    void testEmptyAlerts() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        item.apply(update());
        assertEquals(AlertMenuItem.EMOJI_GREEN_CIRCLE + " " + "testKey", item.getLabel());
    }

    @Test
    void testSingleDeactivatedAlert() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        FiringAlertMeta[] alerts = {new FiringAlertMeta("testKey", "SomeAleryKey", 0, Instant.now(), AlertType.DEACTIVATED, "")};
        item.apply(update(alerts));
        assertEquals(AlertMenuItem.EMOJI_DEACTIVATE + " " + "testKey", item.getLabel());
    }

    @Test
    void testAllAlertsDeactivated() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        item.apply(update(
            new FiringAlertMeta("testKey", "one", 0, Instant.now(), AlertType.DEACTIVATED, ""),
            new FiringAlertMeta("testKey", "two", 3, Instant.now(), AlertType.DEACTIVATED, "")));
        assertEquals(AlertMenuItem.EMOJI_DEACTIVATE + " testKey", item.getLabel());
    }

    @Test
    void testReactivatedEndpointAwaitsPoll() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        item.apply(update(new FiringAlertMeta("testKey", "testKey", 0, Instant.now(), AlertType.DEACTIVATED, "")));
        item.apply(update(new FiringAlertMeta("testKey", "testKey", 0, Instant.now(), AlertType.NOT_POLLED, "")));
        assertEquals(AlertMenuItem.EMOJI_SOON + " testKey", item.getLabel());
    }

    @Test
    void testMultipleAlertsWithOneDeactivated() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        FiringAlertMeta[] alerts = {
            new FiringAlertMeta("testKey", "SomeAlertValueType", 0, Instant.now(), AlertType.DEACTIVATED, ""),
            new FiringAlertMeta("testKey", "SomeAlertValueType", 0, Instant.now(), AlertType.INACTIVE, "")
        };
        item.apply(update(alerts));
        assertEquals(AlertMenuItem.EMOJI_GREEN_CIRCLE + " " + "testKey", item.getLabel());
    }

    @Test
    void testMultipleAlertsWithOneActive() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        FiringAlertMeta[] alerts = {
            new FiringAlertMeta("testKey", "SomeAlertValueType", 1, Instant.now(), AlertType.ACTIVE, ""),
            new FiringAlertMeta("testKey", "SomeAlertValueType", 0, Instant.now(), AlertType.INACTIVE, "")
        };
        item.apply(update(alerts));
        assertEquals(AlertMenuItem.EMOJI_RED_CIRCLE + " " + "testKey", item.getLabel());
    }

    @Test
    void testOnlyInactiveAlerts() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        FiringAlertMeta[] alerts = {
            new FiringAlertMeta("testKey", "SomeAlertValueType", 0, Instant.now(), AlertType.INACTIVE, ""),
            new FiringAlertMeta("testKey", "SomeAlertValueType", 0, Instant.now(), AlertType.INACTIVE, "")
        };
        item.apply(update(alerts));
        assertEquals(AlertMenuItem.EMOJI_GREEN_CIRCLE + " " + "testKey", item.getLabel());
    }

    @Test
    void testAlertsForDifferentKeys() {
        AlertMenuItem item = new AlertMenuItem("testKey");
        FiringAlertMeta[] alerts = {
            new FiringAlertMeta("differentKey", "SomeAlertValueType", 1, Instant.now(), AlertType.ACTIVE, ""),
            new FiringAlertMeta("testKey", "SomeAlertValueType", 0, Instant.now(), AlertType.INACTIVE, "")
        };
        item.apply(update(alerts));
        assertEquals(AlertMenuItem.EMOJI_GREEN_CIRCLE + " " + "testKey", item.getLabel());
    }
}
