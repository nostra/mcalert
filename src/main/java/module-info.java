// Rename file to .java in order to activate
module io.github.nostra.mcalert {
    requires com.fasterxml.jackson.annotation;
    requires info.picocli;
    requires jakarta.cdi;
    requires jakarta.ws.rs;
    requires jdk.httpserver; // For testing
    requires microprofile.rest.client.api;
    requires org.slf4j;
    requires quarkus.scheduler.api;
    requires java.desktop;
    requires javafx.controls;
    requires io.netty.common;
    requires jakarta.inject;
    requires io.vertx.core;
    requires io.netty.handler;
    requires io.quarkus.core;
    requires tools.jackson.databind;
    requires io.smallrye.config;
    requires tools.jackson.dataformat.yaml;

    opens io.github.nostra.mcalert;

    exports io.github.nostra.mcalert.client;
    exports io.github.nostra.mcalert.config;
    exports io.github.nostra.mcalert.model;
    exports io.github.nostra.mcalert.tray;

    exports io.github.nostra.mcalert;
}
