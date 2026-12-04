package es.uclm.esi.iso2.client.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import es.uclm.esi.iso2.client.controller.ClientAppointmentController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.client.controller.StubAppointmentService;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import es.uclm.esi.iso2.common.appointments.AppointmentStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Headless patient appointment views (CU01–CU04)")
class PatientAppointmentViewTest {
    private static final String CIP = "CLM-0001";
    private static final LocalDateTime SLOT = LocalDateTime.of(2026, 12, 20, 9, 30);

    private StubAppointmentService service;
    private ClientAppointmentController controller;
    private PatientAppointmentView view;

    @BeforeEach
    void setUp() {
        ClientSessionContext context = ClientSessionContext.getInstance();
        context.setSession(new AuthSessionDto("token", "ana", List.of(Role.PATIENT),
                LocalDateTime.now().plusHours(1)));
        service = new StubAppointmentService();
        service.appointments.add(new AppointmentDto("APT-0001", CIP, "ORD-1", SLOT, AppointmentStatus.SCHEDULED,
                "RX-1", null));
        service.appointments.add(new AppointmentDto("APT-0002", CIP, null, null, AppointmentStatus.REQUESTED,
                null, null));
        controller = new ClientAppointmentController(service, context);
        controller.setSessionPatientCip(CIP);
        view = new PatientAppointmentView(controller);
    }

    private void selectFirstRow() {
        view.getAppointmentsTable().setRowSelectionInterval(0, 0);
    }

    @Test
    @DisplayName("the view needs a controller and exposes its widgets")
    void widgets() {
        assertThrows(IllegalArgumentException.class, () -> new PatientAppointmentView(null));
        assertSame(controller, view.getController());
        assertNotNull(view.getRefreshButton());
        assertNotNull(view.getConfirmButton());
        assertNotNull(view.getRescheduleButton());
        assertNotNull(view.getCancelButton());
        assertNotNull(view.getConfirmationPanel());
        assertEquals("No action yet", view.getConfirmationPanel().getTitleLabel().getText());
    }

    @Test
    @DisplayName("CU01: Refresh fills the table, unscheduled data shown as 'to be assigned'")
    void consult() {
        view.getRefreshButton().doClick();
        assertEquals(2, view.getTableModel().getRowCount());
        assertEquals("APT-0001", view.getTableModel().getValueAt(0, 0));
        assertEquals("20/12/2026 09:30", view.getTableModel().getValueAt(0, 1));
        assertEquals("RX-1", view.getTableModel().getValueAt(0, 2));
        assertEquals("to be assigned", view.getTableModel().getValueAt(1, 1));
        assertEquals("", view.getTableModel().getValueAt(1, 2));
        assertEquals("", view.getTableModel().getValueAt(1, 3));
        assertEquals("2 appointments", view.getFeedbackLabel().getText());
    }

    @Test
    @DisplayName("CU01: feedback for one and for no appointments; null list clears the table")
    void consultCounts() {
        service.appointments.remove(1);
        view.consultAppointments();
        assertEquals("1 appointment", view.getFeedbackLabel().getText());
        service.appointments.clear();
        view.consultAppointments();
        assertEquals("You have no appointments", view.getFeedbackLabel().getText());
        view.showAppointments(null);
        assertEquals(0, view.getTableModel().getRowCount());
    }

    @Test
    @DisplayName("CU02: confirm the selected row and show the receipt")
    void confirm() {
        view.consultAppointments();
        selectFirstRow();
        view.getConfirmButton().doClick();
        assertEquals("Appointment confirmed", view.getFeedbackLabel().getText());
        AppointmentConfirmationPanel receipt = view.getConfirmationPanel();
        assertEquals("Appointment confirmed", receipt.getTitleLabel().getText());
        assertEquals("Appointment: APT-0001", receipt.getAppointmentLabel().getText());
        assertEquals("Date: 20/12/2026 09:30", receipt.getTimeLabel().getText());
        assertEquals("Room: RX-1", receipt.getRoomLabel().getText());
        assertEquals("Status: CONFIRMED", receipt.getStatusLabel().getText());
        assertEquals(AppointmentStatus.CONFIRMED, view.getTableModel().getValueAt(0, 4));
    }

    @Test
    @DisplayName("actions without a selected row show an error")
    void noSelection() {
        view.consultAppointments();
        assertNull(view.selectedAppointmentId());
        view.confirmSelected();
        assertEquals("Error: Select an appointment first", view.getFeedbackLabel().getText());
        view.cancelSelected();
        assertEquals("Error: Select an appointment first", view.getFeedbackLabel().getText());
        view.requestRescheduleSelected();
        assertEquals("Error: Select an appointment first", view.getFeedbackLabel().getText());
    }

    @Test
    @DisplayName("CU03: request reschedule, then the fields are cleared and the receipt explains the next step")
    void reschedule() {
        view.consultAppointments();
        selectFirstRow();
        view.getRequestedTimeField().setText("2026-12-28 10:15");
        view.getJustificationField().setText("Exam week");
        view.getRescheduleButton().doClick();
        assertEquals("Reschedule request sent to Admissions", view.getFeedbackLabel().getText());
        assertEquals("Reschedule request sent", view.getConfirmationPanel().getTitleLabel().getText());
        assertEquals("", view.getRequestedTimeField().getText());
        assertEquals("", view.getJustificationField().getText());
    }

    @Test
    @DisplayName("CU03: a badly written date shows the expected format")
    void rescheduleBadDate() {
        view.consultAppointments();
        selectFirstRow();
        view.getRequestedTimeField().setText("tomorrow");
        view.getJustificationField().setText("Exam week");
        view.requestRescheduleSelected();
        assertEquals("Error: Use the format yyyy-MM-dd HH:mm", view.getFeedbackLabel().getText());
    }

    @Test
    @DisplayName("CU04: cancel with a reason; the row stays as CANCELLED with its reason")
    void cancel() {
        view.consultAppointments();
        selectFirstRow();
        view.getJustificationField().setText("Feeling better");
        view.getCancelButton().doClick();
        assertEquals("Appointment cancelled", view.getFeedbackLabel().getText());
        assertEquals("Reason: Feeling better", view.getConfirmationPanel().getNoteLabel().getText());
        assertEquals(AppointmentStatus.CANCELLED, view.getTableModel().getValueAt(0, 4));
        assertEquals("Feeling better", view.getTableModel().getValueAt(0, 5));
        assertEquals(2, view.getTableModel().getRowCount());
    }

    @Test
    @DisplayName("CU04 without a reason and a session error are reported in the feedback label")
    void errors() {
        view.consultAppointments();
        selectFirstRow();
        view.cancelSelected();
        assertEquals("Error: Justification is required", view.getFeedbackLabel().getText());
        ClientSessionContext.getInstance().clearSession();
        view.consultAppointments();
        assertEquals("Error: An authenticated session is required", view.getFeedbackLabel().getText());
        view.showError(null);
        assertEquals("Error: Unknown error", view.getFeedbackLabel().getText());
        view.showFeedback(null);
        assertEquals(" ", view.getFeedbackLabel().getText());
    }

    @Test
    @DisplayName("receipt: unscheduled appointment, null appointment and cancellation without reason")
    void receiptEdgeCases() {
        AppointmentConfirmationPanel panel = new AppointmentConfirmationPanel();
        AppointmentDto requested = new AppointmentDto("APT-0002", CIP, null, null, AppointmentStatus.REQUESTED,
                null, null);
        panel.showRequestPending(requested);
        assertEquals("Date: to be assigned", panel.getTimeLabel().getText());
        assertEquals("Room: to be assigned", panel.getRoomLabel().getText());
        panel.showCancelled(requested);
        assertEquals(" ", panel.getNoteLabel().getText());
        panel.showConfirmed(null);
        assertEquals("No action yet", panel.getTitleLabel().getText());
        panel.showCancelled(null);
        assertEquals("No action yet", panel.getTitleLabel().getText());
    }
}
