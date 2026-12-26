package io.github.nostra.mcalert.tray;

import io.github.nostra.mcalert.client.AlertResource;
import io.github.nostra.mcalert.client.EndpointCallEnum;
import io.github.nostra.mcalert.client.EventBroker;
import io.github.nostra.mcalert.client.SingleEndpointPoller;
import io.github.nostra.mcalert.config.AEConfig;
import io.github.nostra.mcalert.config.AeCommandLine;
import io.github.nostra.mcalert.model.AlertType;
import io.github.nostra.mcalert.model.FiringAlertMeta;
import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

class ShellCommandListenerTest {
    private final BlockingQueue<List<String>> commands = new LinkedBlockingQueue<>();
    private final EventBroker broker = new EventBroker();
    private ShellCommandListener listener;

    @BeforeEach
    void setUp() {
        var config = new AEConfig(Map.of(), Optional.of(new AeCommandLine("script")), Optional.empty());
        Map<String, SingleEndpointPoller> endpoints = new HashMap<>();
        endpoints.put("one", null);
        endpoints.put("two", null);
        AlertResource resource = new AlertResource(config, broker) {
            @Override
            public Map<String, SingleEndpointPoller> map() {
                return endpoints;
            }
        };
        listener = new ShellCommandListener(resource, config, cmd -> commands.add(List.of(cmd)));
        listener.init();
    }

    @AfterEach
    void tearDown() {
        listener.shutdown();
        broker.close();
    }

    @Test
    void statusRunsScript() throws InterruptedException {
        broker.publishStatus(EndpointCallEnum.ALL_DEACTIVATED);
        assertEquals(List.of("script", "status", "ALL_DEACTIVATED"), nextCommand());
    }

    @Test
    void onlyNewAlertsRunScript() throws InterruptedException {
        publish("one", "a");
        assertEquals(List.of("script", "alert", "one", "a", "ACTIVE"), nextCommand());

        publish("one", "a");
        publish("one", "a", "b", "b");
        // Would have been "a", if the repeated poll had triggered the script
        assertEquals("b", nextCommand().get(3));

        publish("one", "c");
        assertEquals("c", nextCommand().get(3));
    }

    @Test
    void resolvedAlertWhichReturnsRunsScriptAgain() throws InterruptedException {
        publish("one", "a");
        assertEquals("a", nextCommand().get(3));
        // Wait for each step, as a listener which is not yet registered only gets the latest update
        publish("one", "other");
        assertEquals("other", nextCommand().get(3));
        publish("one", "a");
        assertEquals("a", nextCommand().get(3));
    }

    @Test
    void sameAlertNameOnTwoEndpointsRunsScriptForBoth() throws InterruptedException {
        publish("one", "a");
        assertEquals("one", nextCommand().get(2));
        publish("two", "a");
        assertEquals("two", nextCommand().get(2));
    }

    @Test
    void nothingIsRunAfterShutdown() throws InterruptedException {
        publish("one", "a");
        assertEquals("a", nextCommand().get(3));
        listener.shutdown();
        publish("one", "b");
        assertNull(commands.poll(300, TimeUnit.MILLISECONDS));
    }

    private void publish(String endpoint, String... names) {
        broker.publishAlerts(endpoint, Arrays.stream(names)
            .map(name -> new FiringAlertMeta(endpoint, name, 1, Instant.now(), AlertType.ACTIVE, ""))
            .toList());
    }

    private List<String> nextCommand() throws InterruptedException {
        List<String> command = commands.poll(5, TimeUnit.SECONDS);
        return command == null ? List.of() : command;
    }
}
