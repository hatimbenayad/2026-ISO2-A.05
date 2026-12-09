package es.uclm.esi.iso2.server.audit.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * Operational throughput of a period, taken from the audit trail.
 *
 * @param entriesPerAction number of entries of each action, sorted by action code
 * @param entriesPerHour total entries divided by the hours of the period, two decimals, half-up
 */
public record ThroughputMetrics(LocalDateTime from, LocalDateTime to, int totalEntries,
        Map<String, Long> entriesPerAction, BigDecimal entriesPerHour) {

    public ThroughputMetrics {
        entriesPerAction = Collections.unmodifiableMap(new TreeMap<>(entriesPerAction));
    }
}
