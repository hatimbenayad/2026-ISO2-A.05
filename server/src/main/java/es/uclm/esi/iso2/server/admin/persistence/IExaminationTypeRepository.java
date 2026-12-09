package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.ExaminationType;
import java.util.List;

public interface IExaminationTypeRepository {
    /** {@code null} when no examination type was saved with that code. */
    ExaminationType findByCode(String examCode);

    /** Every stored examination type, inactive ones included: nothing is deleted (D-015). */
    List<ExaminationType> findAll();

    /** Adds the examination type, or replaces the stored one with the same code. */
    void save(ExaminationType examinationType);
}
