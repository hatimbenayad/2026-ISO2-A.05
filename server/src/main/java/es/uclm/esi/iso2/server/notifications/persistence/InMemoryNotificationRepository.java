package es.uclm.esi.iso2.server.notifications.persistence;

import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.reports.ClinicalIncidentDto;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;

public final class InMemoryNotificationRepository implements INotificationRepository {
    private final List<NotificationDto> notifications = new CopyOnWriteArrayList<>();
    private final List<SatisfactionSurveyDto> surveys = new CopyOnWriteArrayList<>();
    private final List<ClinicalIncidentDto> incidents = new CopyOnWriteArrayList<>();
    private final ConcurrentMap<String, PreparationGuidelineDto> guidelines = new ConcurrentHashMap<>();

    public InMemoryNotificationRepository() {
        seedDefaultGuidelines();
    }

    private void seedDefaultGuidelines() {
        saveGuideline(new PreparationGuidelineDto(
                "CT-CONTRAST",
                "Contrast-Enhanced CT Preparation",
                List.of(
                        "Fast for 6 hours before contrast administration",
                        "Drink clear water up to 2 hours prior",
                        "Notify staff of iodine allergies or kidney conditions"),
                true,
                6));
        saveGuideline(new PreparationGuidelineDto(
                "MRI-BRAIN",
                "Brain MRI Safety Preparation",
                List.of(
                        "Remove all metallic jewelry, watches, and hearing aids",
                        "Notify technician of implants or pacemakers"),
                false,
                0));
        saveGuideline(new PreparationGuidelineDto(
                "US-ABDOMEN",
                "Abdominal Ultrasound Preparation",
                List.of(
                        "Fast for 8 hours before the scan",
                        "Avoid carbonated beverages"),
                true,
                8));
        saveGuideline(new PreparationGuidelineDto(
                "XRAY-CHEST",
                "Chest X-Ray Preparation",
                List.of("Wear loose clothing without metal zippers or buttons"),
                false,
                0));
    }

    @Override
    public void saveNotification(NotificationDto notification) {
        Objects.requireNonNull(notification, "notification must not be null");
        notifications.add(notification);
    }

    @Override
    public List<NotificationDto> findByRecipientCip(String patientCip) {
        return notifications.stream()
                .filter(n -> n.recipientCip().equals(patientCip))
                .toList();
    }

    @Override
    public boolean markAsRead(String notificationId) {
        for (int i = 0; i < notifications.size(); i++) {
            NotificationDto current = notifications.get(i);
            if (current.notificationId().equals(notificationId)) {
                notifications.set(i, new NotificationDto(
                        current.notificationId(),
                        current.recipientCip(),
                        current.type(),
                        current.message(),
                        current.sentAt(),
                        true));
                return true;
            }
        }
        return false;
    }

    @Override
    public void saveSurvey(SatisfactionSurveyDto survey) {
        Objects.requireNonNull(survey, "survey must not be null");
        surveys.add(survey);
    }

    @Override
    public List<SatisfactionSurveyDto> findSurveysByPatientCip(String patientCip) {
        return surveys.stream()
                .filter(s -> s.patientCip().equals(patientCip))
                .toList();
    }

    @Override
    public boolean hasSurveyForOrder(String patientCip, String orderNumber) {
        return surveys.stream()
                .anyMatch(s -> s.patientCip().equals(patientCip) && orderNumber.equals(s.orderNumber()));
    }

    @Override
    public void saveIncident(ClinicalIncidentDto incident) {
        Objects.requireNonNull(incident, "incident must not be null");
        incidents.add(incident);
    }

    @Override
    public List<ClinicalIncidentDto> findIncidentsByPatientId(String patientCip) {
        return incidents.stream()
                .filter(i -> i.patientId().equals(patientCip))
                .toList();
    }

    @Override
    public void saveGuideline(PreparationGuidelineDto guideline) {
        Objects.requireNonNull(guideline, "guideline must not be null");
        guidelines.put(guideline.procedureCode().trim().toUpperCase(Locale.ROOT), guideline);
    }

    @Override
    public PreparationGuidelineDto findGuidelineByProcedureCode(String procedureCode) {
        return guidelines.get(procedureCode.trim().toUpperCase(Locale.ROOT));
    }
}