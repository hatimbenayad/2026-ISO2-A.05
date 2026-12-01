package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientAppointmentController;
import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * PatientAppointmentView of the CU01–CU04 analysis: the patient's own appointments with the actions consult (CU01),
 * confirm (CU02), request reschedule (CU03) and cancel (CU04), plus the confirmation receipt.
 */
public class PatientAppointmentView extends JPanel {
    private static final String[] COLUMNS = {"Appointment", "Date", "Room", "Order", "Status", "Cancellation reason"};

    private final DefaultTableModel tableModel = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable appointmentsTable = new JTable(tableModel);
    private final JButton refreshButton = new JButton("Refresh");
    private final JButton confirmButton = new JButton("Confirm attendance");
    private final JButton rescheduleButton = new JButton("Request reschedule");
    private final JButton cancelButton = new JButton("Cancel appointment");
    private final JTextField requestedTimeField = new JTextField(14);
    private final JTextField justificationField = new JTextField(24);
    private final JLabel feedbackLabel = new JLabel(" ");
    private final AppointmentConfirmationPanel confirmationPanel = new AppointmentConfirmationPanel();
    private final ClientAppointmentController controller;

    public PatientAppointmentView(ClientAppointmentController controller) {
        if (controller == null) {
            throw new IllegalArgumentException("A controller is required");
        }
        this.controller = controller;
        controller.bind(this);
        buildUi();
        refreshButton.addActionListener(event -> consultAppointments());
        confirmButton.addActionListener(event -> confirmSelected());
        rescheduleButton.addActionListener(event -> requestRescheduleSelected());
        cancelButton.addActionListener(event -> cancelSelected());
    }

    private void buildUi() {
        setLayout(new BorderLayout(5, 5));
        setBorder(BorderFactory.createTitledBorder("My appointments"));
        appointmentsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(refreshButton);
        actions.add(confirmButton);
        actions.add(cancelButton);

        JPanel rescheduleRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        rescheduleRow.add(new JLabel("New date (yyyy-MM-dd HH:mm)"));
        rescheduleRow.add(requestedTimeField);
        rescheduleRow.add(new JLabel("Reason"));
        rescheduleRow.add(justificationField);
        rescheduleRow.add(rescheduleButton);

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(actions);
        top.add(rescheduleRow);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(feedbackLabel, BorderLayout.NORTH);
        bottom.add(confirmationPanel, BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(appointmentsTable), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
    }

    // ---------------------------------------------------------------- patient actions

    /** CU01 step 1. */
    public void consultAppointments() {
        try {
            controller.consultAppointments();
        } catch (RuntimeException exception) {
            showError(exception.getMessage());
        }
    }

    /** CU02 step 1. */
    public void confirmSelected() {
        try {
            controller.confirmAppointment(selectedAppointmentId());
        } catch (RuntimeException exception) {
            showError(exception.getMessage());
        }
    }

    /** CU03 step 1. */
    public void requestRescheduleSelected() {
        try {
            controller.requestReschedule(selectedAppointmentId(), requestedTimeField.getText(),
                    justificationField.getText());
        } catch (RuntimeException exception) {
            showError(exception.getMessage());
        }
    }

    /** CU04 step 1; the reason is taken from the same field as the reschedule reason. */
    public void cancelSelected() {
        try {
            controller.cancelAppointment(selectedAppointmentId(), justificationField.getText());
        } catch (RuntimeException exception) {
            showError(exception.getMessage());
        }
    }

    /** The id in the selected row, or {@code null} when no row is selected. */
    public String selectedAppointmentId() {
        int row = appointmentsTable.getSelectedRow();
        return row < 0 ? null : String.valueOf(tableModel.getValueAt(row, 0));
    }

    // ---------------------------------------------------------------- answers from the controller

    /** CU01 step 6. */
    public void showAppointments(List<AppointmentDto> appointments) {
        tableModel.setRowCount(0);
        if (appointments == null) {
            return;
        }
        for (AppointmentDto appointment : appointments) {
            tableModel.addRow(new Object[]{
                    appointment.appointmentId(),
                    AppointmentConfirmationPanel.formatTime(appointment),
                    appointment.roomNumber() == null ? "" : appointment.roomNumber(),
                    appointment.orderNumber() == null ? "" : appointment.orderNumber(),
                    appointment.status(),
                    appointment.cancellationReason() == null ? "" : appointment.cancellationReason()
            });
        }
    }

    /** CU02 step 6. */
    public void showConfirmation(AppointmentDto appointment) {
        confirmationPanel.showConfirmed(appointment);
        showFeedback("Appointment confirmed");
    }

    /** CU03 step 7. */
    public void showRequestPending(AppointmentDto appointment) {
        confirmationPanel.showRequestPending(appointment);
        requestedTimeField.setText("");
        justificationField.setText("");
        showFeedback("Reschedule request sent to Admissions");
    }

    /** CU04 step 6. */
    public void showCancellation(AppointmentDto appointment) {
        confirmationPanel.showCancelled(appointment);
        justificationField.setText("");
        showFeedback("Appointment cancelled");
    }

    public void showFeedback(String message) {
        feedbackLabel.setText(message == null ? " " : message);
    }

    public void showError(String message) {
        feedbackLabel.setText("Error: " + (message == null ? "Unknown error" : message));
    }

    // ---------------------------------------------------------------- accessors for tests

    public JTable getAppointmentsTable() {
        return appointmentsTable;
    }

    public DefaultTableModel getTableModel() {
        return tableModel;
    }

    public JButton getRefreshButton() {
        return refreshButton;
    }

    public JButton getConfirmButton() {
        return confirmButton;
    }

    public JButton getRescheduleButton() {
        return rescheduleButton;
    }

    public JButton getCancelButton() {
        return cancelButton;
    }

    public JTextField getRequestedTimeField() {
        return requestedTimeField;
    }

    public JTextField getJustificationField() {
        return justificationField;
    }

    public JLabel getFeedbackLabel() {
        return feedbackLabel;
    }

    public AppointmentConfirmationPanel getConfirmationPanel() {
        return confirmationPanel;
    }

    public ClientAppointmentController getController() {
        return controller;
    }
}
