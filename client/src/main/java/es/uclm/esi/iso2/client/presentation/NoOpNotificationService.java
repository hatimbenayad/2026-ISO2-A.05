package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.INotificationService;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import java.util.List;

/** Default no-op notification service used when launching the standalone desktop shell. */
public class NoOpNotificationService implements INotificationService {
    @Override
    public void sendNotification(NotificationDto notification) {
        // Standalone shell default
    }

    @Override
    public List<NotificationDto> getUnreadNotifications(String patientCip) {
        return List.of();
    }

    @Override
    public List<ClinicalHistoryRecordDto> getPatientHistory(String patientCip) {
        return List.of();
    }

    @Override
    public void submitSurvey(SatisfactionSurveyDto survey) {
        // Standalone shell default
    }

    @Override
    public PreparationGuidelineDto getPreparationGuideline(String procedureCode) {
        return new PreparationGuidelineDto(
                procedureCode,
                "Standard Preparation Protocol",
                List.of("Bring valid identification and follow clinic staff instructions"),
                false,
                0);
    }
}