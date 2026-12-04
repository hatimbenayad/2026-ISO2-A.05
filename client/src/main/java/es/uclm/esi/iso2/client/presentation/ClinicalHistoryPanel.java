package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.common.notifications.ClinicalHistoryRecordDto;
import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.PreparationGuidelineDto;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/** Swing panel for patient notifications (CU05), clinical history (CU06), surveys (CU08), and guidelines (CU09). */
public class ClinicalHistoryPanel extends JPanel {
    private final ClientNotificationController controller;
    private final JTextField patientCipField = new JTextField(16);
    private final JButton loadHistoryButton = new JButton("Load History & Alerts");
    private final JButton openPdfButton = new JButton("Open Selected in PDF Viewer");
    private final DefaultTableModel historyTableModel = new DefaultTableModel(
            new Object[]{"Report ID", "Order", "Procedure", "Date", "Summary", "Radiologist"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable historyTable = new JTable(historyTableModel);
    private final DefaultListModel<String> notificationsModel = new DefaultListModel<>();
    private final JList<String> notificationsList = new JList<>(notificationsModel);
    private final JTextField procedureCodeField = new JTextField(12);
    private final JButton loadGuidelineButton = new JButton("Load Preparation");
    private final JTextArea guidelineArea = new JTextArea(4, 30);
    private final JComboBox<Integer> ratingComboBox = new JComboBox<>(new Integer[]{1, 2, 3, 4, 5});
    private final JTextField surveyCommentsField = new JTextField(20);
    private final JButton submitSurveyButton = new JButton("Submit Survey");
    private final JLabel feedbackLabel = new JLabel(" ");
    private final List<ClinicalHistoryRecordDto> loadedRecords = new ArrayList<>();
    private Consumer<ClinicalHistoryRecordDto> onOpenPdfViewer;

    public ClinicalHistoryPanel(ClientNotificationController controller) {
        super(new BorderLayout(8, 8));
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        buildUi();
    }

    private void buildUi() {
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        ratingComboBox.setSelectedItem(5);
        guidelineArea.setEditable(false);
        historyTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topBar.add(new JLabel("Patient CIP:"));
        topBar.add(patientCipField);
        topBar.add(loadHistoryButton);
        topBar.add(openPdfButton);
        add(topBar, BorderLayout.NORTH);

        JScrollPane tablePane = new JScrollPane(historyTable);
        tablePane.setBorder(BorderFactory.createTitledBorder("Signed Clinical History (CU06)"));
        JScrollPane notifPane = new JScrollPane(notificationsList);
        notifPane.setBorder(BorderFactory.createTitledBorder("Unread Notifications (CU05)"));
        JSplitPane centerSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tablePane, notifPane);
        centerSplit.setResizeWeight(0.68);
        add(centerSplit, BorderLayout.CENTER);

        JPanel bottomContainer = new JPanel(new BorderLayout(6, 6));
        JPanel toolsGrid = new JPanel(new GridLayout(1, 2, 8, 8));

        JPanel guidelinePanel = new JPanel(new BorderLayout(4, 4));
        guidelinePanel.setBorder(BorderFactory.createTitledBorder("Preparation Guidelines (CU09)"));
        JPanel guidelineInput = new JPanel(new FlowLayout(FlowLayout.LEFT));
        guidelineInput.add(new JLabel("Code:"));
        guidelineInput.add(procedureCodeField);
        guidelineInput.add(loadGuidelineButton);
        guidelinePanel.add(guidelineInput, BorderLayout.NORTH);
        guidelinePanel.add(new JScrollPane(guidelineArea), BorderLayout.CENTER);

        JPanel surveyPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        surveyPanel.setBorder(BorderFactory.createTitledBorder("Satisfaction Survey (CU08)"));
        surveyPanel.add(new JLabel("Rating (1-5):"));
        surveyPanel.add(ratingComboBox);
        surveyPanel.add(new JLabel("Comments:"));
        surveyPanel.add(surveyCommentsField);
        surveyPanel.add(submitSurveyButton);

        toolsGrid.add(guidelinePanel);
        toolsGrid.add(surveyPanel);
        bottomContainer.add(toolsGrid, BorderLayout.CENTER);
        bottomContainer.add(feedbackLabel, BorderLayout.SOUTH);
        add(bottomContainer, BorderLayout.SOUTH);

        loadHistoryButton.addActionListener(e -> loadPatientData());
        openPdfButton.addActionListener(e -> openSelectedInPdfViewer());
        loadGuidelineButton.addActionListener(e -> loadGuideline());
        submitSurveyButton.addActionListener(e -> submitSurvey());
    }

    public void setOnOpenPdfViewer(Consumer<ClinicalHistoryRecordDto> onOpenPdfViewer) {
        this.onOpenPdfViewer = onOpenPdfViewer;
    }

    public void loadPatientData() {
        try {
            String cip = patientCipField.getText();
            List<ClinicalHistoryRecordDto> history = controller.loadClinicalHistory(cip);
            List<NotificationDto> alerts = controller.loadUnreadNotifications(cip);
            setHistoryRecords(history);
            setUnreadNotifications(alerts);
            showFeedback("Loaded " + history.size() + " history records and " + alerts.size() + " alerts");
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void setHistoryRecords(List<ClinicalHistoryRecordDto> records) {
        loadedRecords.clear();
        historyTableModel.setRowCount(0);
        if (records == null) {
            return;
        }
        for (ClinicalHistoryRecordDto record : records) {
            loadedRecords.add(record);
            historyTableModel.addRow(new Object[]{
                    record.recordId(),
                    record.orderNumber(),
                    record.procedureName(),
                    record.procedureDate(),
                    record.diagnosticSummary(),
                    record.radiologistName()
            });
        }
    }

    public void setUnreadNotifications(List<NotificationDto> notifications) {
        notificationsModel.clear();
        if (notifications == null) {
            return;
        }
        for (NotificationDto notification : notifications) {
            notificationsModel.addElement("[" + notification.type() + "] " + notification.message());
        }
    }

    public void loadGuideline() {
        try {
            PreparationGuidelineDto guideline = controller.loadPreparationGuideline(procedureCodeField.getText());
            StringBuilder text = new StringBuilder();
            text.append(guideline.title()).append("\n");
            text.append(guideline.requiresFasting()
                    ? "Fasting required: " + guideline.fastingHours() + "h\n"
                    : "No fasting required\n");
            for (String step : guideline.instructions()) {
                text.append("- ").append(step).append("\n");
            }
            guidelineArea.setText(text.toString());
            showFeedback("Loaded preparation guideline: " + guideline.procedureCode());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void submitSurvey() {
        try {
            ClinicalHistoryRecordDto selected = getSelectedHistoryRecord();
            String orderNumber = selected != null ? selected.orderNumber() : "";
            Integer rating = (Integer) ratingComboBox.getSelectedItem();
            int score = rating != null ? rating : 5;
            controller.submitSatisfactionSurvey(
                    patientCipField.getText(),
                    orderNumber,
                    score,
                    surveyCommentsField.getText());
            showFeedback("Satisfaction survey submitted");
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void openSelectedInPdfViewer() {
        ClinicalHistoryRecordDto selected = getSelectedHistoryRecord();
        if (selected == null) {
            showError("Select a clinical history record first");
            return;
        }
        if (onOpenPdfViewer != null) {
            onOpenPdfViewer.accept(selected);
        }
        showFeedback("Opened report " + selected.recordId() + " in PDF viewer");
    }

    public ClinicalHistoryRecordDto getSelectedHistoryRecord() {
        int row = historyTable.getSelectedRow();
        if (row < 0 || row >= loadedRecords.size()) {
            return null;
        }
        return loadedRecords.get(row);
    }

    public void showFeedback(String message) {
        feedbackLabel.setText(message == null ? " " : message);
    }

    public void showError(String message) {
        feedbackLabel.setText("Error: " + (message == null ? "Unexpected error" : message));
    }

    public JTextField getPatientCipField() {
        return patientCipField;
    }

    public JButton getLoadHistoryButton() {
        return loadHistoryButton;
    }

    public JButton getOpenPdfButton() {
        return openPdfButton;
    }

    public JTable getHistoryTable() {
        return historyTable;
    }

    public DefaultTableModel getHistoryTableModel() {
        return historyTableModel;
    }

    public DefaultListModel<String> getNotificationsModel() {
        return notificationsModel;
    }

    public JTextField getProcedureCodeField() {
        return procedureCodeField;
    }

    public JButton getLoadGuidelineButton() {
        return loadGuidelineButton;
    }

    public JTextArea getGuidelineArea() {
        return guidelineArea;
    }

    public JComboBox<Integer> getRatingComboBox() {
        return ratingComboBox;
    }

    public JTextField getSurveyCommentsField() {
        return surveyCommentsField;
    }

    public JButton getSubmitSurveyButton() {
        return submitSurveyButton;
    }

    public JLabel getFeedbackLabel() {
        return feedbackLabel;
    }
}