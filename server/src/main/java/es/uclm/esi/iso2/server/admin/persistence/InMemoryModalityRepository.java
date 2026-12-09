package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.ModalityConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Keeps modalities in memory until the team chooses the database. */
public class InMemoryModalityRepository implements IModalityRepository {
    private final Map<String, ModalityConfig> modalities = new LinkedHashMap<>();

    @Override
    public ModalityConfig findByCode(String modalityCode) {
        return modalities.get(modalityCode);
    }

    @Override
    public List<ModalityConfig> findAll() {
        return List.copyOf(modalities.values());
    }

    @Override
    public void save(ModalityConfig modality) {
        String code = Objects.requireNonNull(modality.getModalityCode(), "modalityCode");
        modalities.put(code, modality);
    }
}
