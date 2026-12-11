package es.uclm.esi.iso2.server.audit.domain;

import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

/** Connection settings of one external system: where it is, how long to wait and how many times to retry. */
public final class AdapterEndpointConfig {
    public static final int MIN_TIMEOUT_SECONDS = 1;
    public static final int MAX_TIMEOUT_SECONDS = 120;
    public static final int MIN_RETRY_ATTEMPTS = 0;
    public static final int MAX_RETRY_ATTEMPTS = 5;

    private final ExternalSystem system;
    private final String serviceUrl;
    private final int timeoutSeconds;
    private final int retryAttempts;
    private final boolean mockMode;
    private final String updatedBy;
    private final LocalDateTime updatedAt;

    /**
     * @throws IllegalArgumentException if the URL is not an absolute http or https URL, or the timeout or the retry
     *         attempts are outside their limits
     */
    public AdapterEndpointConfig(ExternalSystem system, String serviceUrl, int timeoutSeconds, int retryAttempts,
            boolean mockMode, String updatedBy, LocalDateTime updatedAt) {
        this.system = Objects.requireNonNull(system, "system");
        this.serviceUrl = requireHttpUrl(serviceUrl);
        this.timeoutSeconds = requireBetween(timeoutSeconds, MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS, "timeout");
        this.retryAttempts = requireBetween(retryAttempts, MIN_RETRY_ATTEMPTS, MAX_RETRY_ATTEMPTS, "retry attempts");
        this.mockMode = mockMode;
        this.updatedBy = Objects.requireNonNull(updatedBy, "updatedBy");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    private static String requireHttpUrl(String url) {
        String trimmed = url == null ? "" : url.strip();
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null) {
                return trimmed;
            }
        } catch (URISyntaxException e) {
            // reported below
        }
        throw new IllegalArgumentException("The service URL must be an absolute http or https URL: " + url);
    }

    private static int requireBetween(int value, int min, int max, String name) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    "The " + name + " must be between " + min + " and " + max + " but was " + value);
        }
        return value;
    }

    public AdapterEndpointConfigDto toDto() {
        return new AdapterEndpointConfigDto(system.name(), serviceUrl, timeoutSeconds, retryAttempts, mockMode);
    }

    public ExternalSystem getSystem() {
        return system;
    }

    public String getServiceUrl() {
        return serviceUrl;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public int getRetryAttempts() {
        return retryAttempts;
    }

    public boolean isMockMode() {
        return mockMode;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
