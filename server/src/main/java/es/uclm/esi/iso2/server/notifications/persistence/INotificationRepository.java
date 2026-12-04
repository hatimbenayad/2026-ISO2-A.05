package es.uclm.esi.iso2.server.notifications.persistence;

import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.reports.ClinicalIncidentDto;
import java.util.List;

public interface INotificationRepository {
    void saveNotification(NotificationDto notification);

    List<NotificationDto> findByRecipientCip(String patientCip);

    boolean markAsRead(String notificationId);

    void saveSurvey(SatisfactionSurveyDto survey);

    List<SatisfactionSurveyDto> findSurveysByPatientCip(String patientCip);

    boolean hasSurveyForOrder(String patientCip, String orderNumber);

    void saveIncident(ClinicalIncidentDto incident);

    List<ClinicalIncidentDto> findIncidentsByPatientId(String patientCip);

    void saveGuideline(PreparationGuidelineDto guideline);

    PreparationGuidelineDto findGuidelineByProcedureCode(String procedureCode);
}