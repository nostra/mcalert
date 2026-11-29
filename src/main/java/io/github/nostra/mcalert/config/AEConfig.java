package io.github.nostra.mcalert.config;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.Map;
import java.util.Optional;

@JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
public record AEConfig(
    @JsonDeserialize(contentAs = AE.class)
    Map<String, AlertEndpointConfig.AlertEndpoint> endpoints,
    @JsonDeserialize(contentAs = AeCommandLine.class)
    Optional<CommandLine> commandLine,
    Optional<Boolean> darkmode
) implements AlertEndpointConfig {
}
