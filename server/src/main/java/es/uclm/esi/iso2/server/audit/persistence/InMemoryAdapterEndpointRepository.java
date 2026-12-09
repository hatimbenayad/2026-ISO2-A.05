package es.uclm.esi.iso2.server.audit.persistence;

import es.uclm.esi.iso2.server.audit.domain.AdapterEndpointConfig;
import es.uclm.esi.iso2.server.audit.domain.ExternalSystem;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** In-memory endpoint configuration (D-030). */
public class InMemoryAdapterEndpointRepository implements IAdapterEndpointRepository {
    private final Map<ExternalSystem, AdapterEndpointConfig> configs = new EnumMap<>(ExternalSystem.class);

    @Override
    public synchronized void save(AdapterEndpointConfig config) {
        Objects.requireNonNull(config, "config");
        configs.put(config.getSystem(), config);
    }

    @Override
    public synchronized AdapterEndpointConfig findBySystem(ExternalSystem system) {
        return configs.get(system);
    }
}
