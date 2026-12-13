package es.uclm.esi.iso2.server.notifications.service;

import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.INotificationService;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import es.uclm.esi.iso2.common.notifications.SatisfactionSurveyDto;
import es.uclm.esi.iso2.common.patients.domain.Patient;
import es.uclm.esi.iso2.common.reports.ClinicalIncidentDto;
import es.uclm.esi.iso2.common.reports.ReportStatus;
import es.uclm.esi.iso2.common.reports.domain.DiagnosticReport;
import es.uclm.esi.iso2.server.notifications.channels.NotificationDispatcher;
import es.uclm.esi.iso2.server.notifications.pdf.ReportPdfGenerator;
import es.uclm.esi.iso2.server.notifications.persistence.INotificationRepository;
import es.uclm.esi.iso2.server.patients.persistence.IPatientRepository;
import es.uclm.esi.iso2.server.reports.persistence.IReportRepository;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

public final class NotificationHistoryService implements INotificationService {
    private final INotificationRepository repository;
    private final NotificationDispatcher dispatcher;
    private final IReportRepository reportRepository;
    private final ReportPdfGenerator pdfGenerator;
    private final IPatientRepository patientRepository;

    public NotificationHistoryService(
            INotificationRepository repository,
            NotificationDispatcher dispatcher,
            IReportRepository reportRepository,
            ReportPdfGenerator pdfGenerator) {
        this(repository, dispatcher, reportRepository, pdfGenerator, null);
    }

    public NotificationHistoryService(
            INotificationRepository repository,
            NotificationDispatcher dispatcher,
            IReportRepository reportRepository,
            ReportPdfGenerator pdfGenerator,
            IPatientRepository patientRepository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher must not be null");
        this.reportRepository = Objects.requireNonNull(reportRepository, "reportRepository must not be null");
        this.pdfGenerator = Objects.requireNonNull(pdfGenerator, "pdfGenerator must not be null");
        this.patientRepository = patientRepository;
    }

    @Override
    public void sendNotification(NotificationDto notification) {
        if (notification == null) {
            throw new IllegalArgumentException("Notification cannot be null");
        }
        validateRequired(notification.notificationId(), "Notification ID");
        validateRequired(notification.recipientCip(), "Recipient CIP");
        validateRequired(notification.message(), "Message");
        repository.saveNotification(notification);
        dispatcher.dispatch(notification);
    }

    @Override
    public List<NotificationDto> getUnreadNotifications(String patientCip) {
        validateRequired(patientCip, "Patient CIP");
        Map<String, NotificationDto> unique = new LinkedHashMap<>();
        for (String id : resolvePatientIdentifiers(patientCip)) {
            for (NotificationDto notification : repository.findByRecipientCip(id)) {
                if (!notification.isRead()) {
                    unique.putIfAbsent(notification.notificationId(), notification);
                }
            }
        }
        return List.copyOf(unique.values());
    }

    public boolean markNotificationAsRead(String notificationId) {
        validateRequired(notificationId, "Notification ID");
        return repository.markAsRead(notificationId.trim());
    }

    @Override
    public List<ClinicalHistoryRecordDto> getPatientHistory(String patientCip) {
        validateRequired(patientCip, "Patient CIP");
        Map<String, ClinicalHistoryRecordDto> unique = new LinkedHashMap<>();
        for (String id : resolvePatientIdentifiers(patientCip)) {
            for (DiagnosticReport report : reportRepository.findByPatientId(id)) {
                if (report.getStatus() == ReportStatus.FINALIZED) {
                    unique.putIfAbsent(report.getReportId(), toHistoryRecord(report));
                }
            }
        }
        return List.copyOf(unique.values());
    }

    public byte[] exportSignedReportPdf(String reportId, String requestingPatientCip) {
        validateRequired(reportId, "Report ID");
        validateRequired(requestingPatientCip, "Patient CIP");
        DiagnosticReport report = reportRepository.findById(reportId.trim());
        if (report == null) {
            throw new NoSuchElementException("Report not found: " + reportId);
        }
        if (!resolvePatientIdentifiers(requestingPatientCip).contains(report.getPatientId())) {
            throw new SecurityException("Patient is not authorized to export this report");
        }
        return pdfGenerator.generatePdf(report);
    }

    public void submitIncidentReport(ClinicalIncidentDto incident) {
        if (incident == null) {
            throw new IllegalArgumentException("Incident cannot be null");
        }
        validateRequired(incident.incidentId(), "Incident ID");
        validateRequired(incident.patientId(), "Patient ID");
        validateRequired(incident.description(), "Description");
        repository.saveIncident(incident);
    }

    public List<ClinicalIncidentDto> getPatientIncidents(String patientCip) {
        validateRequired(patientCip, "Patient CIP");
        return repository.findIncidentsByPatientId(patientCip.trim());
    }

    @Override
    public void submitSurvey(SatisfactionSurveyDto survey) {
        if (survey == null) {
            throw new IllegalArgumentException("Survey cannot be null");
        }
        validateRequired(survey.surveyId(), "Survey ID");
        validateRequired(survey.patientCip(), "Patient CIP");
        if (survey.orderNumber() != null
                && !survey.orderNumber().isBlank()
                && repository.hasSurveyForOrder(survey.patientCip().trim(), survey.orderNumber().trim())) {
            throw new IllegalStateException("Survey already submitted for order: " + survey.orderNumber());
        }
        repository.saveSurvey(survey);
    }

    public List<SatisfactionSurveyDto> getPatientSurveys(String patientCip) {
        validateRequired(patientCip, "Patient CIP");
        return repository.findSurveysByPatientCip(patientCip.trim());
    }

    @Override
    public PreparationGuidelineDto getPreparationGuideline(String procedureCode) {
        validateRequired(procedureCode, "Procedure code");
        PreparationGuidelineDto guideline = repository.findGuidelineByProcedureCode(procedureCode.trim());
        if (guideline == null) {
            throw new NoSuchElementException("Preparation guideline not found: " + procedureCode);
        }
        return guideline;
    }

    public void registerPreparationGuideline(PreparationGuidelineDto guideline) {
        if (guideline == null) {
            throw new IllegalArgumentException("Guideline cannot be null");
        }
        validateRequired(guideline.procedureCode(), "Procedure code");
        validateRequired(guideline.title(), "Title");
        repository.saveGuideline(guideline);
    }

    private static ClinicalHistoryRecordDto toHistoryRecord(DiagnosticReport report) {
        String summary = (report.getImpression() != null && !report.getImpression().isBlank())
                ? report.getImpression()
                : report.getFindings();
        return new ClinicalHistoryRecordDto(
                report.getReportId(),
                report.getPatientId(),
                report.getOrderId(),
                "Diagnostic Procedure (" + report.getOrderId() + ")",
                report.getFinalizedAt() != null ? report.getFinalizedAt() : report.getCreatedAt(),
                summary,
                report.getPhysicianId());
    }

    private Set<String> resolvePatientIdentifiers(String identifier) {
        String key = identifier.trim();
        Set<String> identifiers = new LinkedHashSet<>();
        identifiers.add(key);
        if (patientRepository == null) {
            return identifiers;
        }
        Patient matched = patientRepository.findById(key);
        if (matched == null) {
            matched = patientRepository.findAll().stream()
                    .filter(candidate -> key.equals(candidate.getHealthCardNumber()))
                    .findFirst()
                    .orElse(null);
        }
        if (matched != null) {
            identifiers.add(matched.getId());
            identifiers.add(matched.getHealthCardNumber());
        }
        return identifiers;
    }

    private static void validateRequired(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank");
        }
    }
}