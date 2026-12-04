package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientAdmissionsController;
import es.uclm.esi.iso2.common.admissions.RoomScheduleDto;
import es.uclm.esi.iso2.common.admissions.RoomType;
import es.uclm.esi.iso2.common.admissions.WorklistDto;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Desktop Swing workspace for Admissions personnel (CU20–CU23):
 * room slot booking calendar, staff worklist dispatching, and bed allocation intake.
 */
public class AdmissionsWorkspacePanel extends JPanel {
    private static final String[] SCHEDULE_COLUMNS = {"Schedule ID", "Room", "Type", "Start", "End", "Order"};
    private static final String[] WORKLIST_COLUMNS = {"Priority Order #", "Worklist ID", "Technician", "Shift Date"};

    private final ClientAdmissionsController controller;

    private final DefaultTableModel scheduleTableModel = new DefaultTableModel(SCHEDULE_COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final DefaultTableModel worklistTableModel = new DefaultTableModel(WORKLIST_COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JTable scheduleTable = new JTable(scheduleTableModel);
    private final JTable worklistTable = new JTable(worklistTableModel);

    // Booking calendar fields
    private final JTextField roomField = new JTextField(8);
    private final JComboBox<RoomType> roomTypeComboBox = new JComboBox<>(RoomType.values());
    private final JTextField startField = new JTextField(14);
    private final JTextField endField = new JTextField(14);
    private final JTextField orderField = new JTextField(10);
    private final JTextField calendarDateField = new JTextField(10);
    private final JButton scheduleSlotButton = new JButton("Allocate Slot");
    private final JButton loadCalendarButton = new JButton("Load Room Calendar");

    // Staff worklist fields
    private final JTextField technicianIdField = new JTextField(10);
    private final JTextField worklistDateField = new JTextField(10);
    private final JButton generateWorklistButton = new JButton("Dispatch Worklist");

    // Admission & bed allocation fields
    private final JTextField patientCipField = new JTextField(10);
    private final JTextField bedNumberField = new JTextField(8);
    private final JTextField admissionIdField = new JTextField(10);
    private final JButton admitButton = new JButton("Admit Patient");
    private final JButton dischargeButton = new JButton("Discharge Admission");

    private final JLabel feedbackLabel = new JLabel(" ");

    public AdmissionsWorkspacePanel(ClientAdmissionsController controller) {
        super(new BorderLayout(8, 8));
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        controller.bind(this);
        buildUi();
        wireActions();
    }

    private void buildUi() {
        setBorder(BorderFactory.createTitledBorder("Admissions Booking Calendar & Worklists (CU20–CU23)"));
        scheduleTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        worklistTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JPanel formsTop = new JPanel();
        formsTop.setLayout(new BoxLayout(formsTop, BoxLayout.Y_AXIS));

        // Row 1: Booking slot controls
        JPanel bookingPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bookingPanel.setBorder(BorderFactory.createTitledBorder("Room Slot Allocation Calendar (CU20–CU22)"));
        bookingPanel.add(new JLabel("Room:"));
        bookingPanel.add(roomField);
        bookingPanel.add(new JLabel("Modality:"));
        bookingPanel.add(roomTypeComboBox);
        bookingPanel.add(new JLabel("Start (yyyy-MM-dd HH:mm):"));
        bookingPanel.add(startField);
        bookingPanel.add(new JLabel("End (yyyy-MM-dd HH:mm):"));
        bookingPanel.add(endField);
        bookingPanel.add(new JLabel("Order:"));
        bookingPanel.add(orderField);
        bookingPanel.add(scheduleSlotButton);
        bookingPanel.add(new JLabel("Date (yyyy-MM-dd):"));
        bookingPanel.add(calendarDateField);
        bookingPanel.add(loadCalendarButton);

        // Row 2: Worklist + Admission intake controls
        JPanel worklistFormPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        worklistFormPanel.setBorder(BorderFactory.createTitledBorder("Staff Worklist Dispatching (CU23) & Bed Intake"));
        worklistFormPanel.add(new JLabel("Technician ID:"));
        worklistFormPanel.add(technicianIdField);
        worklistFormPanel.add(new JLabel("Shift Date (yyyy-MM-dd):"));
        worklistFormPanel.add(worklistDateField);
        worklistFormPanel.add(generateWorklistButton);
        worklistFormPanel.add(new JLabel("Patient CIP:"));
        worklistFormPanel.add(patientCipField);
        worklistFormPanel.add(new JLabel("Bed:"));
        worklistFormPanel.add(bedNumberField);
        worklistFormPanel.add(admitButton);
        worklistFormPanel.add(new JLabel("Admission ID:"));
        worklistFormPanel.add(admissionIdField);
        worklistFormPanel.add(dischargeButton);

        formsTop.add(bookingPanel);
        formsTop.add(worklistFormPanel);
        add(formsTop, BorderLayout.NORTH);

        JPanel tablesPanel = new JPanel(new GridLayout(1, 2, 8, 8));
        JScrollPane scheduleScroll = new JScrollPane(scheduleTable);
        scheduleScroll.setBorder(BorderFactory.createTitledBorder("Room Schedule Calendar"));
        JScrollPane worklistScroll = new JScrollPane(worklistTable);
        worklistScroll.setBorder(BorderFactory.createTitledBorder("Staff Worklist Orders"));
        tablesPanel.add(scheduleScroll);
        tablesPanel.add(worklistScroll);
        add(tablesPanel, BorderLayout.CENTER);

        add(feedbackLabel, BorderLayout.SOUTH);
    }

    private void wireActions() {
        scheduleSlotButton.addActionListener(e -> triggerScheduleSlot());
        loadCalendarButton.addActionListener(e -> triggerLoadCalendar());
        generateWorklistButton.addActionListener(e -> triggerGenerateWorklist());
        admitButton.addActionListener(e -> triggerAdmitPatient());
        dischargeButton.addActionListener(e -> triggerDischargePatient());
    }

    public void triggerScheduleSlot() {
        try {
            controller.scheduleRoom(
                    roomField.getText(),
                    (RoomType) roomTypeComboBox.getSelectedItem(),
                    startField.getText(),
                    endField.getText(),
                    orderField.getText());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void triggerLoadCalendar() {
        try {
            controller.loadRoomSchedules(roomField.getText(), calendarDateField.getText());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void triggerGenerateWorklist() {
        try {
            controller.generateWorklist(technicianIdField.getText(), worklistDateField.getText());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void triggerAdmitPatient() {
        try {
            var admission = controller.admitPatient(patientCipField.getText(), bedNumberField.getText());
            admissionIdField.setText(admission.admissionId());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void triggerDischargePatient() {
        try {
            controller.dischargePatient(admissionIdField.getText());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void showSchedules(List<RoomScheduleDto> schedules) {
        scheduleTableModel.setRowCount(0);
        if (schedules == null) {
            return;
        }
        for (RoomScheduleDto slot : schedules) {
            scheduleTableModel.addRow(new Object[]{
                    slot.scheduleId(),
                    slot.roomNumber(),
                    slot.roomType(),
                    slot.startTime(),
                    slot.endTime(),
                    slot.assignedOrderNumber()
            });
        }
    }

    public void showWorklist(WorklistDto worklist) {
        worklistTableModel.setRowCount(0);
        if (worklist == null) {
            return;
        }
        for (String orderNumber : worklist.assignedOrderNumbers()) {
            worklistTableModel.addRow(new Object[]{
                    orderNumber,
                    worklist.worklistId(),
                    worklist.technicianId(),
                    worklist.shiftDate()
            });
        }
    }

    public void showFeedback(String message) {
        feedbackLabel.setText(message == null ? " " : message);
    }

    public void showError(String message) {
        feedbackLabel.setText("Error: " + (message == null ? "Unexpected error" : message));
    }

    public DefaultTableModel getScheduleTableModel() {
        return scheduleTableModel;
    }

    public DefaultTableModel getWorklistTableModel() {
        return worklistTableModel;
    }

    public JTextField getRoomField() {
        return roomField;
    }

    public JComboBox<RoomType> getRoomTypeComboBox() {
        return roomTypeComboBox;
    }

    public JTextField getStartField() {
        return startField;
    }

    public JTextField getEndField() {
        return endField;
    }

    public JTextField getOrderField() {
        return orderField;
    }

    public JTextField getCalendarDateField() {
        return calendarDateField;
    }

    public JTextField getTechnicianIdField() {
        return technicianIdField;
    }

    public JTextField getWorklistDateField() {
        return worklistDateField;
    }

    public JTextField getPatientCipField() {
        return patientCipField;
    }

    public JTextField getBedNumberField() {
        return bedNumberField;
    }

    public JTextField getAdmissionIdField() {
        return admissionIdField;
    }

    public JLabel getFeedbackLabel() {
        return feedbackLabel;
    }

    public JButton getScheduleSlotButton() {
        return scheduleSlotButton;
    }

    public JButton getLoadCalendarButton() {
        return loadCalendarButton;
    }

    public JButton getGenerateWorklistButton() {
        return generateWorklistButton;
    }

    public JButton getAdmitButton() {
        return admitButton;
    }

    public JButton getDischargeButton() {
        return dischargeButton;
    }
}
