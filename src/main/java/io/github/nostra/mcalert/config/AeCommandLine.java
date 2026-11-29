package io.github.nostra.mcalert.config;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
public record AeCommandLine(
    String shellCommand
) implements AlertEndpointConfig.CommandLine {
}
