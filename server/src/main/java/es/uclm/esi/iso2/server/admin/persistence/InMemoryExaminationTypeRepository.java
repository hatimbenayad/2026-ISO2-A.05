package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.ExaminationType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Keeps examination types in memory until the team chooses the database. */
public class InMemoryExaminationTypeRepository implements IExaminationTypeRepository {
    private final Map<String, ExaminationType> examinationTypes = new LinkedHashMap<>();

    @Override
    public ExaminationType findByCode(String examCode) {
        return examinationTypes.get(examCode);
    }

    @Override
    public List<ExaminationType> findAll() {
        return List.copyOf(examinationTypes.values());
    }

    @Override
    public void save(ExaminationType examinationType) {
        String code = Objects.requireNonNull(examinationType.getExamCode(), "examCode");
        examinationTypes.put(code, examinationType);
    }
}
