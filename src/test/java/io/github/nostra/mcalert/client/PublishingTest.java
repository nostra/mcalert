package io.github.nostra.mcalert.client;

import io.github.nostra.mcalert.config.AE;
import io.github.nostra.mcalert.config.AEConfig;
import io.github.nostra.mcalert.model.AlertModel;
import io.github.nostra.mcalert.model.AlertType;
import io.github.nostra.mcalert.model.FiringAlertMeta;
import io.github.nostra.mcalert.model.GrafanaDatasource;
import io.github.nostra.mcalert.model.PrometheusData;
import io.github.nostra.mcalert.model.PrometheusResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/// Verify what the pollers and the resource publish
class PublishingTest {
    private final List<List<FiringAlertMeta>> published = new ArrayList<>();
    private final AlertPublisher recorder = (stream, alerts) -> {
        assertEquals("ep", stream);
        published.add(alerts);
    };

    private static EndpointCallEnum next(BlockingQueue<EndpointCallEnum> statuses) throws InterruptedException {
        return statuses.poll(5, TimeUnit.SECONDS);
    }

    private static SingleEndpointPoller poller(String key, Supplier<PrometheusResult> result, AlertPublisher publisher, String... watchdogs) {
        var endpoint = new AE(null, Optional.empty(), Optional.empty(), new ArrayList<>(), new ArrayList<>(List.of(watchdogs)));
        return new SingleEndpointPoller(key, endpoint, new AlertCaller() {
            @Override
            public PrometheusResult callPrometheus() {
                return result.get();
            }

            @Override
            public List<GrafanaDatasource> callGrafana() {
                return List.of();
            }
        }, publisher);
    }

    private static PrometheusResult firing(String... names) {
        var alerts = new ArrayList<>(Arrays.stream(names)
            .map(name -> new AlertModel(Map.of("alertname", name), Map.of(), "firing", "2024-01-30T07:06:09Z", "1"))
            .toList());
        return new PrometheusResult("success", new PrometheusData(alerts), "test");
    }

    @Test
    void firingAlertsArePublished() {
        poller("ep", () -> firing("a", "b"), recorder).callPrometheus("ep");
        assertEquals(List.of("a", "b"), published.getLast().stream().map(FiringAlertMeta::name).toList());
        assertEquals(AlertType.ACTIVE, published.getLast().getFirst().alertType());
    }

    @Test
    void everyPollIsPublishedAndNoAlertsGivesInactive() {
        var poller = poller("ep", PublishingTest::firing, recorder);
        poller.callPrometheus("ep");
        poller.callPrometheus("ep");
        assertEquals(2, published.size());
        assertEquals(List.of(AlertType.INACTIVE), types());
    }

    @Test
    void failureIsPublishedAsActive() {
        var poller = poller("ep", () -> {
            throw new IllegalStateException("Expected in test");
        }, recorder);
        assertThrows(IllegalStateException.class, () -> poller.callPrometheus("ep"));
        assertEquals(List.of(AlertType.ACTIVE), types());
        assertEquals(-2, published.getLast().getFirst().numberOfAlerts());
    }

    @Test
    void missingWatchdogsArePublishedByName() {
        var poller = poller("ep", () -> firing("present"), recorder, "present", "missing-one", "missing-two");
        poller.callPrometheus("ep");
        assertEquals(List.of("missing-one", "missing-two"),
            published.getLast().stream().map(FiringAlertMeta::name).toList());
        assertEquals(List.of(AlertType.ACTIVE, AlertType.ACTIVE), types());
    }

    @Test
    void deactivationIsPublishedByToggleAndByLaterPoll() {
        var poller = poller("ep", () -> firing("a"), recorder);
        poller.callPrometheus("ep");
        poller.toggleActive();
        assertEquals(2, published.size());
        assertEquals(List.of(AlertType.DEACTIVATED), types());
        poller.callPrometheus("ep");
        assertEquals(3, published.size());
        assertEquals(List.of(AlertType.DEACTIVATED), types());
    }

    @Test
    void deactivationWithoutKnownAlertsIsPublished() {
        poller("ep", PublishingTest::firing, recorder).toggleActive();
        assertEquals(List.of(AlertType.DEACTIVATED), types());
    }

    @Test
    void reactivationIsNotPolledUntilNextPoll() {
        var poller = poller("ep", () -> firing("a", "b"), recorder);
        poller.callPrometheus("ep");
        poller.toggleActive();
        assertEquals(List.of(AlertType.DEACTIVATED, AlertType.DEACTIVATED), types());
        poller.toggleActive();
        assertEquals(List.of(AlertType.NOT_POLLED), types());
        poller.callPrometheus("ep");
        assertEquals(List.of(AlertType.ACTIVE, AlertType.ACTIVE), types());
    }

    @Test
    void statusIsDeactivatedOnlyWhenAllEndpointsAre() throws InterruptedException {
        BlockingQueue<EndpointCallEnum> statuses = new LinkedBlockingQueue<>();
        try (EventBroker broker = new EventBroker();
             var _ = SpaceSubscription.toStatus(update -> statuses.add(update.status()))) {
            Map<String, SingleEndpointPoller> pollers = new LinkedHashMap<>();
            pollers.put("one", poller("one", PublishingTest::firing, broker));
            pollers.put("two", poller("two", () -> firing("a"), broker));
            var config = new AEConfig(Map.of(), Optional.empty(), Optional.empty());
            AlertResource resource = new AlertResource(config, broker) {
                @Override
                Map<String, SingleEndpointPoller> createClientMap() {
                    return pollers;
                }
            };
            resource.init();

            resource.fireAndGetCollatedStatus();
            assertEquals(EndpointCallEnum.FAILURE, next(statuses));

            resource.toggle("two");
            resource.fireAndGetCollatedStatus();
            assertEquals(EndpointCallEnum.SUCCESS, next(statuses));

            resource.toggle("one");
            assertEquals(EndpointCallEnum.ALL_DEACTIVATED, resource.fireAndGetCollatedStatus());
            assertEquals(EndpointCallEnum.ALL_DEACTIVATED, next(statuses));

            resource.toggle("one");
            resource.fireAndGetCollatedStatus();
            assertEquals(EndpointCallEnum.SUCCESS, next(statuses));
        }
    }

    private List<AlertType> types() {
        return published.getLast().stream().map(FiringAlertMeta::alertType).toList();
    }
}
