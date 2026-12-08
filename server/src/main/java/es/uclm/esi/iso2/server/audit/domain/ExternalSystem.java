package es.uclm.esi.iso2.server.audit.domain;

import java.util.Locale;
import java.util.Optional;

/** External systems of the server use case diagram (E01–E04); all of them are mocks in this project (D-012). */
public enum ExternalSystem {
    SSO,
    EHR,
    ADMISSIONS,
    PACS;

    /** The system with that code, ignoring case and surrounding spaces. */
    public static Optional<ExternalSystem> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.strip().toUpperCase(Locale.ROOT);
        for (ExternalSystem system : values()) {
            if (system.name().equals(normalized)) {
                return Optional.of(system);
            }
        }
        return Optional.empty();
    }
}
