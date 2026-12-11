package es.uclm.esi.iso2.server.audit.persistence;

import es.uclm.esi.iso2.server.audit.domain.AdapterEndpointConfig;
import es.uclm.esi.iso2.server.audit.domain.ExternalSystem;

/** Current endpoint configuration of each external system. */
public interface IAdapterEndpointRepository {
    /** Replaces the configuration of the same system. */
    void save(AdapterEndpointConfig config);

    /** The configuration of the system, or {@code null} if it was never configured. */
    AdapterEndpointConfig findBySystem(ExternalSystem system);
}
