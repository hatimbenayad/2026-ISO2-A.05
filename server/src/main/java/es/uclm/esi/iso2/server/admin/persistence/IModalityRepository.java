package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.ModalityConfig;
import java.util.List;

public interface IModalityRepository {
    /** {@code null} when no modality was saved with that code. */
    ModalityConfig findByCode(String modalityCode);

    /** Every stored modality, inactive ones included: nothing is deleted (D-015). */
    List<ModalityConfig> findAll();

    /** Adds the modality, or replaces the stored one with the same code. There is no delete operation. */
    void save(ModalityConfig modality);
}
