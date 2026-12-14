package es.uclm.esi.iso2.app;

import es.uclm.esi.iso2.client.controller.ClientAdmissionsController;
import es.uclm.esi.iso2.client.controller.ClientAppointmentController;
import es.uclm.esi.iso2.client.controller.ClientAuditController;
import es.uclm.esi.iso2.client.controller.ClientBillingController;
import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.client.controller.ClientOrderController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.client.presentation.MainWindowFrame;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.ModalityConfigDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.billing.TariffDto;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;
import es.uclm.esi.iso2.common.orders.domain.Priority;
import es.uclm.esi.iso2.common.orders.dto.ExaminationOrderDto;
import es.uclm.esi.iso2.common.orders.dto.ExaminationOrderRequest;
import es.uclm.esi.iso2.common.patients.contracts.PatientRegistryException;
import es.uclm.esi.iso2.common.patients.domain.Gender;
import es.uclm.esi.iso2.common.patients.dto.PatientDto;
import es.uclm.esi.iso2.common.patients.dto.PatientRegistrationRequest;
import es.uclm.esi.iso2.common.reports.DiagnosticReportDto;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryMaintenanceWindowRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryModalityRepository;
import es.uclm.esi.iso2.server.admin.persistence.InMemoryUserAccountRepository;
import es.uclm.esi.iso2.server.admin.service.AdminException;
import es.uclm.esi.iso2.server.admin.service.ModalityCatalogService;
import es.uclm.esi.iso2.server.admin.service.UserAccountService;
import es.uclm.esi.iso2.server.admissions.persistence.InMemoryAdmissionsRepository;
import es.uclm.esi.iso2.server.admissions.service.AdmissionsService;
import es.uclm.esi.iso2.server.appointments.persistence.InMemoryAppointmentRepository;
import es.uclm.esi.iso2.server.appointments.service.AdmissionsRescheduleQueue;
import es.uclm.esi.iso2.server.appointments.service.AppointmentService;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAdapterEndpointRepository;
import es.uclm.esi.iso2.server.audit.persistence.InMemoryAuditRepository;
import es.uclm.esi.iso2.server.audit.service.AdapterConfigurationService;
import es.uclm.esi.iso2.server.audit.service.AuditTrailService;
import es.uclm.esi.iso2.server.billing.domain.InsurancePolicy;
import es.uclm.esi.iso2.server.billing.persistence.InMemoryBillingRepository;
import es.uclm.esi.iso2.server.billing.service.BillingService;
import es.uclm.esi.iso2.server.notifications.channels.MockEmailNotificationChannel;
import es.uclm.esi.iso2.server.notifications.channels.NotificationDispatcher;
import es.uclm.esi.iso2.server.notifications.pdf.ReportPdfGenerator;
import es.uclm.esi.iso2.server.notifications.persistence.InMemoryNotificationRepository;
import es.uclm.esi.iso2.server.notifications.service.NotificationHistoryService;
import es.uclm.esi.iso2.server.orders.persistence.InMemoryOrderRepository;
import es.uclm.esi.iso2.server.orders.service.ExaminationOrderService;
import es.uclm.esi.iso2.server.patients.persistence.InMemoryPatientRepository;
import es.uclm.esi.iso2.server.patients.service.PatientRegistryService;
import es.uclm.esi.iso2.server.reports.persistence.InMemoryReportRepository;
import es.uclm.esi.iso2.server.reports.service.DiagnosticReportService;
import java.awt.GraphicsEnvironment;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * Runnable desktop assembly and entry point wiring all client Swing views and controllers to the in-memory server
 * services (D-030) while preserving module isolation between client and server (D-017).
 */
public final class RadiodiagnosticsDesktopApp {

    private RadiodiagnosticsDesktopApp() {
    }

    /** Complete live application wiring exposed for launcher bootstrap and end-to-end integration tests. */
    public record ApplicationBundle(
            PatientRegistryService patientRegistryService,
            ExaminationOrderService orderService,
            DiagnosticReportService reportService,
            AppointmentService appointmentService,
            AdmissionsService admissionsService,
            BillingService billingService,
            NotificationHistoryService notificationService,
            ServerAdminFacade adminFacade,
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController,
            ClientAdmissionsController admissionsController,
            ClientAuditController auditController,
            ClientAppointmentController appointmentController,
            InMemoryBillingRepository billingRepository) {
    }

    /** Desktop JAR entrypoint. Skips opening a Swing window when headless or when {@code --no-gui} is supplied. */
    public static void main(String[] args) {
        start(args, GraphicsEnvironment.isHeadless(),
                bundle -> SwingUtilities.invokeLater(() -> {
                    MainWindowFrame frame = launchFrame(bundle);
                    if (frame != null) {
                        frame.setVisible(true);
                    }
                }));
    }

    static boolean start(String[] args, boolean headless, Consumer<ApplicationBundle> guiLauncher) {
        ApplicationBundle bundle = createApplicationBundle();
        if (!shouldLaunchGui(args, headless)) {
            return false;
        }
        guiLauncher.accept(bundle);
        return true;
    }

    static boolean shouldLaunchGui(String[] args, boolean headless) {
        return !headless && (args == null || !hasNoGuiFlag(args));
    }

    private static boolean hasNoGuiFlag(String[] args) {
        for (String arg : args) {
            if ("--no-gui".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    /** Creates an assembled desktop application bundle seeded with sample SESCAM clinical records. */
    public static ApplicationBundle createApplicationBundle() {
        return createApplicationBundle(Clock.systemDefaultZone());
    }

    /** Creates an assembled desktop application bundle using the supplied clock and seeds sample SESCAM data. */
    public static ApplicationBundle createApplicationBundle(Clock clock) {
        Clock safeClock = Objects.requireNonNull(clock, "clock must not be null");
        InMemoryPatientRepository patientRepo = new InMemoryPatientRepository();
        InMemoryOrderRepository orderRepo = new InMemoryOrderRepository();
        InMemoryReportRepository reportRepo = new InMemoryReportRepository();
        InMemoryAppointmentRepository appointmentRepo = new InMemoryAppointmentRepository();
        InMemoryAdmissionsRepository admissionsRepo = new InMemoryAdmissionsRepository();
        InMemoryBillingRepository billingRepo = new InMemoryBillingRepository();
        InMemoryNotificationRepository notificationRepo = new InMemoryNotificationRepository();

        PatientRegistryService patientRegistryService = new PatientRegistryService(patientRepo, safeClock);
        ExaminationOrderService orderService = new ExaminationOrderService(orderRepo, patientRepo, safeClock);
        DiagnosticReportService reportService = new DiagnosticReportService(reportRepo, orderRepo, safeClock);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepo, patientRepo, new AdmissionsRescheduleQueue(), safeClock);
        AdmissionsService admissionsService = new AdmissionsService(
                admissionsRepo, appointmentRepo, orderRepo, patientRepo, safeClock);
        BillingService billingService = new BillingService(billingRepo, orderRepo, safeClock);
        NotificationHistoryService notificationService = new NotificationHistoryService(
                notificationRepo,
                new NotificationDispatcher(List.of(new MockEmailNotificationChannel())),
                reportRepo,
                new ReportPdfGenerator(),
                patientRepo);

        ServerAdminFacade adminFacade = buildAdminFacade(appointmentRepo, safeClock);

        ClientOrderController orderController = new ClientOrderController(orderService);
        ClientNotificationController notificationController = new ClientNotificationController(notificationService);
        ClientBillingController billingController = new ClientBillingController(billingService);
        ClientAdmissionsController admissionsController = new ClientAdmissionsController(admissionsService);
        ClientAuditController auditController = new ClientAuditController(adminFacade);
        ClientAppointmentController appointmentController = new ClientAppointmentController(appointmentService);

        ApplicationBundle bundle = new ApplicationBundle(
                patientRegistryService, orderService, reportService, appointmentService, admissionsService,
                billingService, notificationService, adminFacade, orderController, notificationController,
                billingController, admissionsController, auditController, appointmentController, billingRepo);
        seedDemoData(bundle, safeClock);
        return bundle;
    }

    /** Creates and initializes the Swing desktop window in supported (non-headless) environments. */
    public static MainWindowFrame launchFrame(ApplicationBundle bundle) {
        Objects.requireNonNull(bundle, "bundle must not be null");
        MainWindowFrame frame = MainWindowFrame.createIfSupported(
                bundle.orderController(),
                bundle.notificationController(),
                bundle.billingController(),
                bundle.admissionsController(),
                bundle.auditController());
        if (frame != null) {
            frame.switchDemoRole(Role.PHYSICIAN, "dr.demo");
            frame.getWorkspace().getManagementView().refresh();
            var historyPanel = frame.getNavigationContainer().getClinicalHistoryPanel();
            historyPanel.getPatientCipField().setText("CIP-DEMO-001");
            historyPanel.loadPatientData();
        }
        return frame;
    }

    private static ServerAdminFacade buildAdminFacade(
            InMemoryAppointmentRepository appointmentRepo, Clock clock) {
        UserAccountService userAccountService = new UserAccountService(new InMemoryUserAccountRepository(), clock);
        ModalityCatalogService modalityCatalogService = new ModalityCatalogService(
                new InMemoryModalityRepository(), new InMemoryMaintenanceWindowRepository(), appointmentRepo, clock);
        AuditTrailService auditTrailService = new AuditTrailService(new InMemoryAuditRepository(), clock);
        AdapterConfigurationService adapterConfigurationService = new AdapterConfigurationService(
                new InMemoryAdapterEndpointRepository(), auditTrailService, clock);
        try {
            modalityCatalogService.saveModality(
                    new ModalityConfigDto("MRI", "Magnetic Resonance", 30, LocalTime.of(8, 0), LocalTime.of(20, 0), true),
                    "MRI-ROOM-1");
            modalityCatalogService.saveModality(
                    new ModalityConfigDto("CT", "Computed Tomography", 20, LocalTime.of(8, 0), LocalTime.of(20, 0), true),
                    "CT-ROOM-1");
        } catch (AdminException ex) {
            throw new IllegalStateException("Failed to seed modality catalog", ex);
        }
        return new ServerAdminFacade(
                userAccountService, modalityCatalogService, auditTrailService, adapterConfigurationService);
    }

    private static void seedDemoData(ApplicationBundle bundle, Clock clock) {
        ClientSessionContext.getInstance().clearSession();
        bundle.billingRepository().saveTariff(
                new TariffDto("MRI-01", "MRI", new BigDecimal("240.00"), new BigDecimal("1.50")));
        bundle.billingRepository().saveTariff(
                new TariffDto("CT-01", "CT", new BigDecimal("180.00"), new BigDecimal("1.50")));
        bundle.billingRepository().saveTariff(
                new TariffDto("XRAY-01", "XRAY", new BigDecimal("65.00"), new BigDecimal("1.25")));
        bundle.billingRepository().saveInsurancePolicy(
                new InsurancePolicy("POL-SESCAM-100", "SESCAM Salud Plus", new BigDecimal("80"), true));

        PatientDto primaryPatient = registerDemoPatient(
                bundle.patientRegistryService(),
                "12345678A", "CIP-DEMO-001", "Lucia", "Martinez", LocalDate.of(1985, 4, 12), Gender.FEMALE);
        PatientDto secondaryPatient = registerDemoPatient(
                bundle.patientRegistryService(),
                "87654321B", "CIP-DEMO-002", "Carlos", "Ruiz", LocalDate.of(1978, 9, 23), Gender.MALE);

        ExaminationOrderDto completedOrder = bundle.orderService().createOrder(new ExaminationOrderRequest(
                primaryPatient.id(), "dr.demo", "MRI", "Suspected lumbar disc herniation", Priority.URGENT));
        LocalDateTime slotStart = LocalDateTime.now(clock).plusDays(1).withHour(9).withMinute(0).withSecond(0)
                .withNano(0);
        bundle.admissionsService().bookAppointment(
                primaryPatient.healthCardNumber(),
                completedOrder.orderId(),
                "MRI-ROOM-1",
                RoomType.MRI,
                slotStart,
                slotStart.plusMinutes(30));
        bundle.orderService().registerExecution(completedOrder.orderId(), 1.8, 12.0, "MRI-GE-01");
        DiagnosticReportDto draftReport = bundle.reportService().createReport(
                completedOrder.orderId(),
                "Mild L4-L5 disc protrusion without nerve root compression.",
                "Mild degenerative lumbar disc disease.");
        bundle.reportService().finalizeReport(draftReport.reportId(), "SIG-DR-DEMO-901");

        bundle.orderService().createOrder(new ExaminationOrderRequest(
                secondaryPatient.id(), "dr.demo", "CT", "Follow-up thoracic nodule assessment", Priority.ROUTINE));

        bundle.notificationService().sendNotification(new NotificationDto(
                "NOTIF-001", primaryPatient.healthCardNumber(), NotificationType.REMINDER,
                "Reminder: MRI exam scheduled in MRI-ROOM-1.", LocalDateTime.now(clock), false));
        bundle.notificationService().sendNotification(new NotificationDto(
                "NOTIF-002", primaryPatient.healthCardNumber(), NotificationType.REPORT_PUBLISHED,
                "Signed diagnostic report " + draftReport.reportId() + " is ready.", LocalDateTime.now(clock), false));

        bundle.adminFacade().createUser("dr.demo", "dr.demo@sescam.demo", Role.PHYSICIAN);
        bundle.adminFacade().createUser("admissions.demo", "admissions@sescam.demo", Role.ADMINISTRATIVE_STAFF);
        bundle.adminFacade().createUser("admin.demo", "admin@sescam.demo", Role.SYSTEM_ADMINISTRATOR);
        bundle.adminFacade().configureAdapterEndpoint(
                new AdapterEndpointConfigDto("SSO", "https://sso.sescam.demo/auth", 10, 2, true));
        bundle.adminFacade().configureAdapterEndpoint(
                new AdapterEndpointConfigDto("PACS", "https://pacs.sescam.demo/dicom", 15, 3, true));
    }

    private static PatientDto registerDemoPatient(
            PatientRegistryService registry,
            String nationalId,
            String cip,
            String firstName,
            String lastName,
            LocalDate birthDate,
            Gender gender) {
        try {
            return registry.register(new PatientRegistrationRequest(
                    nationalId, cip, firstName, lastName, birthDate, gender, null, null, null));
        } catch (PatientRegistryException ex) {
            throw new IllegalStateException("Failed to register demo patient " + cip, ex);
        }
    }
}
