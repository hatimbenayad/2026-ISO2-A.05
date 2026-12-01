package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.common.appointments.AppointmentDto;
import java.awt.GridLayout;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Confirmation receipt shown after a self-service action (CU02 confirmed, CU03 request pending, CU04 cancelled): the
 * appointment's key data and a short message about what happens next.
 */
public class AppointmentConfirmationPanel extends JPanel {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final JLabel titleLabel = new JLabel(" ");
    private final JLabel appointmentLabel = new JLabel(" ");
    private final JLabel timeLabel = new JLabel(" ");
    private final JLabel roomLabel = new JLabel(" ");
    private final JLabel statusLabel = new JLabel(" ");
    private final JLabel noteLabel = new JLabel(" ");

    public AppointmentConfirmationPanel() {
        setLayout(new GridLayout(0, 1));
        setBorder(BorderFactory.createTitledBorder("Confirmation"));
        add(titleLabel);
        add(appointmentLabel);
        add(timeLabel);
        add(roomLabel);
        add(statusLabel);
        add(noteLabel);
        clear();
    }

    /** CU02 step 6. */
    public void showConfirmed(AppointmentDto appointment) {
        show("Appointment confirmed", appointment, "Please arrive 15 minutes before your appointment.");
    }

    /** CU03 step 7: the current slot is kept until Admissions answers. */
    public void showRequestPending(AppointmentDto appointment) {
        show("Reschedule request sent", appointment,
                "Admissions will review it; your current appointment stays booked until then.");
    }

    /** CU04 step 6. */
    public void showCancelled(AppointmentDto appointment) {
        String reason = appointment == null ? null : appointment.cancellationReason();
        show("Appointment cancelled", appointment, reason == null ? " " : "Reason: " + reason);
    }

    public void clear() {
        titleLabel.setText("No action yet");
        appointmentLabel.setText(" ");
        timeLabel.setText(" ");
        roomLabel.setText(" ");
        statusLabel.setText(" ");
        noteLabel.setText(" ");
    }

    private void show(String title, AppointmentDto appointment, String note) {
        if (appointment == null) {
            clear();
            return;
        }
        titleLabel.setText(title);
        appointmentLabel.setText("Appointment: " + appointment.appointmentId());
        timeLabel.setText("Date: " + formatTime(appointment));
        roomLabel.setText("Room: " + (appointment.roomNumber() == null ? "to be assigned" : appointment.roomNumber()));
        statusLabel.setText("Status: " + appointment.status());
        noteLabel.setText(note);
    }

    static String formatTime(AppointmentDto appointment) {
        return appointment.scheduledTime() == null ? "to be assigned" : FORMAT.format(appointment.scheduledTime());
    }

    public JLabel getTitleLabel() {
        return titleLabel;
    }

    public JLabel getAppointmentLabel() {
        return appointmentLabel;
    }

    public JLabel getTimeLabel() {
        return timeLabel;
    }

    public JLabel getRoomLabel() {
        return roomLabel;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }

    public JLabel getNoteLabel() {
        return noteLabel;
    }
}
