package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.client.controller.ClientAdmissionsController;
import es.uclm.esi.iso2.client.controller.ClientBillingController;
import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.client.controller.ClientOrderController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionDto;
import es.uclm.esi.iso2.common.admissions.AdmissionStatus;
import es.uclm.esi.iso2.common.admissions.IAdmissionsService;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AdmissionsWorkspacePanel & MultiRoleNavigationContainer Swing tests")
class AdmissionsWorkspacePanelTest {

    private ClientOrderController orderController;
    private ClientNotificationController notificationController;
    private ClientAdmissionsController admissionsController;

    @BeforeEach
    void setUp() {
        ClientSessionContext.getInstance().clearSession();
        orderController = new ClientOrderController(new NoOpOrderService());
        notificationController = new ClientNotificationController(new NoOpNotificationService());
        admissionsController = new ClientAdmissionsController(new FakeAdmissionsService());
    }

    @Test
    void multiRoleNavigationActivatesAdmissionsWorkspaceForAdministrativeStaff() {
        MultiRoleNavigationContainer container = new MultiRoleNavigationContainer(
                orderController,
                notificationController,
                new ClientBillingController(new NoOpBillingService()),
                admissionsController);
        assertFalse(container.getAdmissionsNavButton().isEnabled());
        container.navigateTo(MultiRoleNavigationContainer.CARD_ADMISSIONS);
        assertTrue(container.getStatusLabel().getText().contains("ADMINISTRATIVE_STAFF role required"));

        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-adm", "adm.user", List.of(Role.ADMINISTRATIVE_STAFF), LocalDateTime.now().plusHours(1)));
        container.refreshForCurrentSession();

        assertTrue(container.getAdmissionsNavButton().isEnabled());
        container.getAdmissionsNavButton().doClick();
        assertEquals(MultiRoleNavigationContainer.CARD_ADMISSIONS, container.getActiveCardKey());
        assertNotNull(container.getAdmissionsWorkspace());
    }

    @Test
    void admissionsPanelSchedulesCalendarDispatchesWorklistAndHandlesErrors() {
        AdmissionsWorkspacePanel panel = new AdmissionsWorkspacePanel(admissionsController);

        // Unauthenticated error feedback check
        panel.getRoomField().setText("MRI-1");
        panel.getCalendarDateField().setText("2026-12-06");
        panel.triggerLoadCalendar();
        assertTrue(panel.getFeedbackLabel().getText().startsWith("Error:"));

        ClientSessionContext.getInstance().setSession(new AuthSessionDto(
                "tok-adm", "adm.user", List.of(Role.ADMINISTRATIVE_STAFF), LocalDateTime.now().plusHours(1)));

        // Allocate room slot via form fields
        panel.getRoomField().setText("MRI-1");
        panel.getRoomTypeComboBox().setSelectedItem(RoomType.MRI);
        panel.getStartField().setText("2026-12-06 09:00");
        panel.getEndField().setText("2026-12-06 09:30");
        panel.getOrderField().setText("ORD-101");
        panel.triggerScheduleSlot();
        assertEquals(1, panel.getScheduleTableModel().getRowCount());
        assertFalse(panel.getScheduleTableModel().isCellEditable(0, 0));
        assertTrue(panel.getFeedbackLabel().getText().contains("Scheduled"));

        // Load room calendar for date
        panel.triggerLoadCalendar();
        assertEquals(1, panel.getScheduleTableModel().getRowCount());

        // Dispatch worklist
        panel.getTechnicianIdField().setText("TECH-09");
        panel.getWorklistDateField().setText("2026-12-06");
        panel.triggerGenerateWorklist();
        assertEquals(1, panel.getWorklistTableModel().getRowCount());
        assertFalse(panel.getWorklistTableModel().isCellEditable(0, 0));

        // Admit and discharge patient
        panel.getPatientCipField().setText("CLM-555");
        panel.getBedNumberField().setText("W3-02");
        panel.triggerAdmitPatient();
        assertEquals("ADM-1", panel.getAdmissionIdField().getText());
        panel.triggerDischargePatient();
        assertTrue(panel.getFeedbackLabel().getText().contains("Discharged"));

        // Edge & helper coverage
        panel.showSchedules(null);
        panel.showWorklist(null);
        panel.showFeedback(null);
        panel.showError(null);
        assertEquals("Error: Unexpected error", panel.getFeedbackLabel().getText());
        assertNotNull(panel.getScheduleSlotButton());
        assertNotNull(panel.getLoadCalendarButton());
        assertNotNull(panel.getGenerateWorklistButton());
        assertNotNull(panel.getAdmitButton());
        assertNotNull(panel.getDischargeButton());
    }

    private static final class FakeAdmissionsService implements IAdmissionsService {
        private final List<RoomScheduleDto> slots = new ArrayList<>();

        @Override
        public AdmissionDto admitPatient(String patientCip, String bedNumber) {
            return new AdmissionDto("ADM-1", patientCip, AdmissionStatus.ADMITTED, LocalDateTime.now(), null, bedNumber);
        }

        @Override
        public AdmissionDto dischargePatient(String admissionId) {
            return new AdmissionDto(admissionId, "CLM-555", AdmissionStatus.DISCHARGED, LocalDateTime.now(), LocalDateTime.now(), "W3-02");
        }

        @Override
        public RoomScheduleDto scheduleRoom(
                String roomNumber, RoomType roomType, LocalDateTime start, LocalDateTime end, String orderNumber) {
            RoomScheduleDto dto = new RoomScheduleDto("SCH-1", roomNumber, roomType, start, end, orderNumber);
            slots.add(dto);
            return dto;
        }

        @Override
        public List<RoomScheduleDto> getRoomSchedules(String roomNumber, LocalDate date) {
            return slots;
        }

        @Override
        public WorklistDto generateWorklist(String technicianId, LocalDate date) {
            return new WorklistDto("WRK-1", technicianId, date, List.of("ORD-101"));
        }
    }
}
