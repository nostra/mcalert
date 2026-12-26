package io.github.nostra.mcalert.tray;

import module java.base;
import io.github.nostra.mcalert.client.AlertResource;
import io.github.nostra.mcalert.client.AlertsUpdate;
import io.github.nostra.mcalert.client.EndpointCallEnum;
import io.github.nostra.mcalert.client.SpaceSubscription;
import io.github.nostra.mcalert.client.StatusUpdate;
import io.github.nostra.mcalert.config.AlertEndpointConfig;
import io.github.nostra.mcalert.model.FiringAlertMeta;
import io.quarkus.runtime.Shutdown;
import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/// Runs the configured script upon status change, and for each new alert.
///
/// Needs to be a singleton. If it were dependent, the shutdown hook would get a new instance,
/// which would register itself and run the script for all current alerts.
@Singleton
public class ShellCommandListener {
    private static final Logger logger = LoggerFactory.getLogger(ShellCommandListener.class);
    private final AlertResource alertResource;
    private final AlertEndpointConfig config;
    private final Consumer<String[]> executor;
    private final List<SpaceSubscription<?>> subscriptions = new ArrayList<>();
    /// Names of the alerts in the previous update, by endpoint key
    private final Map<String, Set<String>> previousNames = new HashMap<>();
    private String shellCommand;

    @Inject
    public ShellCommandListener(AlertResource alertResource, AlertEndpointConfig config) {
        this(alertResource, config, ShellCommandListener::processExec);
    }

    ShellCommandListener(AlertResource alertResource, AlertEndpointConfig config, Consumer<String[]> executor) {
        this.alertResource = alertResource;
        this.config = config;
        this.executor = executor;
    }

    @SuppressWarnings("BlockingMethodInNonBlockingContext")
    private static void processExec(String[] cmd) {
        if (!new File(cmd[0]).canExecute()) {
            logger.error("Cannot find file to execute: {}", cmd[0]);
            return;
        }
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(cmd);
            process.waitFor();
        } catch (InterruptedException e) {
            logger.error("Got unexpectedly interrupted", e);
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            logger.error("Unexpected exception calling command {}", List.of(cmd), e);
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    @PostConstruct
    public void init() {
        if (config.commandLine().isPresent()) {
            shellCommand = config.commandLine().get().shellCommand();
            if (!new File(shellCommand).canExecute()) {
                logger.warn("File to execute not found: {}", shellCommand);
                logger.warn("Please add the file and make it executable");
            }
            subscriptions.add(SpaceSubscription.toStatus(this::onStatus));
            alertResource.map().keySet()
                .forEach(key -> subscriptions.add(SpaceSubscription.toAlerts(key, this::onAlerts)));
        }
    }

    @Shutdown
    void shutdown() {
        logger.warn("Shutdown (cli)");
        subscriptions.forEach(SpaceSubscription::close);
    }

    /// Synchronized in order to run one script at a time
    private synchronized void onStatus(StatusUpdate update) {
        callShellWith(update.status());
    }

    /// Run script for alerts which were not present in the previous update from the same endpoint
    private synchronized void onAlerts(AlertsUpdate update) {
        Set<String> currentNames = update.alerts().stream().map(FiringAlertMeta::name).collect(Collectors.toSet());
        Set<String> oldNames = Objects.requireNonNullElse(previousNames.put(update.stream(), currentNames), Set.of());

        update.alerts().stream()
            .filter(meta -> !oldNames.contains(meta.name()))
            .collect(Collectors.toMap(
                FiringAlertMeta::name,
                Function.identity(),
                (existing, _) -> existing,
                LinkedHashMap::new
            ))
            .values()
            .forEach(this::callShellWith);
    }

    private void callShellWith(FiringAlertMeta firingAlertMeta) {
        if (firingAlertMeta.resourceKey() == null) {
            logger.warn("Not firing alert due to missing resource key. AlertMeta: {}", firingAlertMeta);
            return;
        }
        logger.debug("Firing to file {}", firingAlertMeta);
        String descriptionOrType = firingAlertMeta.description();
        if (descriptionOrType == null || descriptionOrType.isEmpty()) {
            descriptionOrType = firingAlertMeta.alertType().name();
        }
        String[] cmd = {
            shellCommand,
            "alert",
            firingAlertMeta.resourceKey(),
            firingAlertMeta.name(),
            descriptionOrType
        };
        executor.accept(cmd);
    }

    private void callShellWith(EndpointCallEnum collatedStatus) {
        String[] cmd = {
            shellCommand,
            "status",
            collatedStatus.name()
        };
        executor.accept(cmd);
    }
}
