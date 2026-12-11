package es.uclm.esi.iso2.server.billing.domain;

import java.math.BigDecimal;
import java.util.Objects;

/** A health insurance policy known to the hospital, used by BillingService to authorise procedures (mock data, D-030). */
public record InsurancePolicy(
        String policyNumber,
        String insurerName,
        BigDecimal coveragePercentage,
        boolean active
) {
    public InsurancePolicy {
        Objects.requireNonNull(policyNumber, "policyNumber");
        Objects.requireNonNull(insurerName, "insurerName");
        Objects.requireNonNull(coveragePercentage, "coveragePercentage");
        if (coveragePercentage.compareTo(new BigDecimal("0")) < 0
                || coveragePercentage.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("coveragePercentage must be between 0 and 100");
        }
    }
}
