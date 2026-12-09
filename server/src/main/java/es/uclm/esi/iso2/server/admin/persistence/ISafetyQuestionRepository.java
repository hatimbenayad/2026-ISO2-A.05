package es.uclm.esi.iso2.server.admin.persistence;

import es.uclm.esi.iso2.server.admin.domain.SafetyQuestion;
import java.util.List;

public interface ISafetyQuestionRepository {
    /** Every question for the examination type, inactive ones included. */
    List<SafetyQuestion> findByExam(String examCode);

    /** Adds the question. There is no delete operation. */
    void save(SafetyQuestion question);

    /** A new id that no stored safety question has. */
    String nextId();
}
