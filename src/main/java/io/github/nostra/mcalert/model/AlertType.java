package io.github.nostra.mcalert.model;

/**
 * Represents the different states an alert can be in.
 */
public enum AlertType {
    ACTIVE,      // Alert is currently active
    INACTIVE,    // Alert is not active
    DEACTIVATED, // System is deactivated
    NOT_POLLED   // System was just activated, and its state is not known yet
}
