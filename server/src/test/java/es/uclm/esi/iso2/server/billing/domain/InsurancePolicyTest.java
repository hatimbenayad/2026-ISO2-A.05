package es.uclm.esi.iso2.server.billing.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InsurancePolicy")
class InsurancePolicyTest {
    @Test
    @DisplayName("It accepts a valid policy")
    void acceptsValidPolicy() {
        InsurancePolicy policy = new InsurancePolicy(
                "POL-0001", "Health Cover", new BigDecimal("80.5"), true);

        assertEquals("POL-0001", policy.policyNumber());
        assertEquals("Health Cover", policy.insurerName());
        assertEquals(new BigDecimal("80.5"), policy.coveragePercentage());
        assertTrue(policy.active());
    }

    @Test
    @DisplayName("Required fields cannot be null")
    void rejectsNullFields() {
        assertThrows(NullPointerException.class,
                () -> new InsurancePolicy(null, "Health Cover", new BigDecimal("80"), true));
        assertThrows(NullPointerException.class,
                () -> new InsurancePolicy("POL-0001", null, new BigDecimal("80"), true));
        assertThrows(NullPointerException.class,
                () -> new InsurancePolicy("POL-0001", "Health Cover", null, true));
    }

    @Test
    @DisplayName("Coverage cannot be below zero or above one hundred")
    void rejectsCoverageOutsideRange() {
        assertThrows(IllegalArgumentException.class,
                () -> new InsurancePolicy("POL-0001", "Health Cover", new BigDecimal("-0.01"), true));
        assertThrows(IllegalArgumentException.class,
                () -> new InsurancePolicy("POL-0001", "Health Cover", new BigDecimal("100.01"), true));
    }

    @Test
    @DisplayName("Coverage accepts both inclusive boundaries")
    void acceptsCoverageBoundaries() {
        InsurancePolicy noCoverage =
                new InsurancePolicy("POL-0001", "Health Cover", new BigDecimal("0"), false);
        InsurancePolicy fullCoverage =
                new InsurancePolicy("POL-0002", "Health Cover", new BigDecimal("100"), true);

        assertEquals(new BigDecimal("0"), noCoverage.coveragePercentage());
        assertFalse(noCoverage.active());
        assertEquals(new BigDecimal("100"), fullCoverage.coveragePercentage());
        assertTrue(fullCoverage.active());
    }
}
