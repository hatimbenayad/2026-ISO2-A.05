package es.uclm.esi.iso2.server.audit.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("AdapterEndpointConfig (unit)")
class AdapterEndpointConfigTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    private static AdapterEndpointConfig config(String url, int timeout, int retries) {
        return new AdapterEndpointConfig(ExternalSystem.PACS, url, timeout, retries, true, "admin", NOW);
    }

    @ParameterizedTest
    @CsvSource({"1, 0", "2, 1", "119, 4", "120, 5"})
    @DisplayName("Timeouts from 1 to 120 s and retries from 0 to 5 are accepted")
    void acceptsLimits(int timeout, int retries) {
        AdapterEndpointConfig config = config("https://pacs.local", timeout, retries);

        assertAll(
                () -> assertEquals(timeout, config.getTimeoutSeconds()),
                () -> assertEquals(retries, config.getRetryAttempts()));
    }

    @ParameterizedTest
    @CsvSource({"0, 1", "121, 1", "10, -1", "10, 6"})
    @DisplayName("A timeout or retries just outside the limits are refused")
    void refusesOutsideLimits(int timeout, int retries) {
        assertThrows(IllegalArgumentException.class, () -> config("https://pacs.local", timeout, retries));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ftp://pacs.local", "pacs.local", "https://", "http://bad host"})
    @DisplayName("Only absolute http and https URLs are accepted")
    void refusesBadUrl(String url) {
        assertThrows(IllegalArgumentException.class, () -> config(url, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> config(null, 10, 1));
    }

    @Test
    @DisplayName("The URL is stored without spaces and the scheme may be in upper case")
    void normalisesUrl() {
        AdapterEndpointConfig config = config("  HTTP://pacs.local:8080/dicom ", 30, 2);
        AdapterEndpointConfigDto dto = config.toDto();

        assertAll(
                () -> assertEquals("HTTP://pacs.local:8080/dicom", config.getServiceUrl()),
                () -> assertEquals(new AdapterEndpointConfigDto("PACS", "HTTP://pacs.local:8080/dicom", 30, 2, true),
                        dto),
                () -> assertTrue(config.isMockMode()),
                () -> assertEquals("admin", config.getUpdatedBy()),
                () -> assertEquals(NOW, config.getUpdatedAt()),
                () -> assertEquals(ExternalSystem.PACS, config.getSystem()));
    }
}
