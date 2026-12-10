package io.github.davidk9411.paystub.web;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param apiBaseUrl internal URL of the API service (in Kubernetes: http://paystub-api:8081)
 * @param username   login name for the single user
 * @param password   login password; supply through an env var / Kubernetes Secret, never commit it
 */
@ConfigurationProperties(prefix = "app.web")
public record WebProperties(String apiBaseUrl, String username, String password) {
}
