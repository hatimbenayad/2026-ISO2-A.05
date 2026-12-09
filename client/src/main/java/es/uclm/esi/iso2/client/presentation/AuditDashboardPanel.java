package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientAuditController;
import es.uclm.esi.iso2.common.admin.AdapterEndpointConfigDto;
import es.uclm.esi.iso2.common.admin.AuditEntryDto;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Administrator dashboard (CU30–CU32): a read-only viewer of the security audit log and a form to configure the
 * endpoint of an external adapter. The panel only reads the fields and shows results; the checks are done by
 * {@link ClientAuditController} and the server.
 */
public class AuditDashboardPanel extends JPanel {
    /** Format of the period fields, e.g. {@code 2026-12-07 08:00}. */
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ClientAuditController controller;

    private final JTextField fromField = new JTextField(12);
    private final JTextField toField = new JTextField(12);
    private final JTextField actorField = new JTextField(10);
    private final JButton loadButton = new JButton("Load audit log");
    private final DefaultTableModel auditTableModel = new DefaultTableModel(
            new Object[]{"Time", "User", "Action", "Entity", "IP address"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable auditTable = new JTable(auditTableModel);

    private final JComboBox<String> systemComboBox =
            new JComboBox<>(ClientAuditController.SYSTEM_CODES.toArray(new String[0]));
    private final JTextField urlField = new JTextField(22);
    private final JTextField timeoutField = new JTextField("5", 4);
    private final JTextField retriesField = new JTextField("2", 3);
    private final JCheckBox mockModeCheckBox = new JCheckBox("Mock adapter (D-012)", true);
    private final JButton applyEndpointButton = new JButton("Apply configuration");

    private final JLabel feedbackLabel = new JLabel(" ");

    public AuditDashboardPanel(ClientAuditController controller) {
        super(new BorderLayout(8, 8));
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        buildUi();
    }

    private void buildUi() {
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        auditTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        fromField.setToolTipText("yyyy-MM-dd HH:mm, empty for no start");
        toField.setToolTipText("yyyy-MM-dd HH:mm, empty for no end");
        actorField.setToolTipText("Empty for every user");

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        filterBar.setBorder(BorderFactory.createTitledBorder("Security audit log"));
        filterBar.add(new JLabel("From:"));
        filterBar.add(fromField);
        filterBar.add(new JLabel("To:"));
        filterBar.add(toField);
        filterBar.add(new JLabel("User:"));
        filterBar.add(actorField);
        filterBar.add(loadButton);
        add(filterBar, BorderLayout.NORTH);

        JScrollPane tablePane = new JScrollPane(auditTable);
        tablePane.setBorder(BorderFactory.createTitledBorder("Audit entries (read-only)"));
        add(tablePane, BorderLayout.CENTER);

        JPanel endpointForm = new JPanel(new FlowLayout(FlowLayout.LEFT));
        endpointForm.setBorder(BorderFactory.createTitledBorder("External adapter configuration"));
        endpointForm.add(new JLabel("System:"));
        endpointForm.add(systemComboBox);
        endpointForm.add(new JLabel("URL:"));
        endpointForm.add(urlField);
        endpointForm.add(new JLabel("Timeout (s):"));
        endpointForm.add(timeoutField);
        endpointForm.add(new JLabel("Retries:"));
        endpointForm.add(retriesField);
        endpointForm.add(mockModeCheckBox);
        endpointForm.add(applyEndpointButton);

        JPanel bottom = new JPanel(new BorderLayout(4, 4));
        bottom.add(endpointForm, BorderLayout.CENTER);
        bottom.add(feedbackLabel, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);

        loadButton.addActionListener(e -> loadAuditLog());
        applyEndpointButton.addActionListener(e -> applyEndpoint());
    }

    /** Reads the filter and shows the entries the server returns. */
    public void loadAuditLog() {
        try {
            LocalDateTime from = parseDateTime(fromField.getText(), "From");
            LocalDateTime to = parseDateTime(toField.getText(), "To");
            List<AuditEntryDto> entries = controller.loadAuditLog(from, to, actorField.getText());
            showEntries(entries);
            showFeedback("Loaded " + entries.size() + " audit entries");
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void showEntries(List<AuditEntryDto> entries) {
        auditTableModel.setRowCount(0);
        if (entries == null) {
            return;
        }
        for (AuditEntryDto entry : entries) {
            auditTableModel.addRow(new Object[]{
                    entry.timestamp().format(DATE_TIME),
                    entry.actorId(),
                    entry.action(),
                    entry.entityAffected() == null ? "" : entry.entityAffected(),
                    entry.ipAddress() == null ? "" : entry.ipAddress()
            });
        }
    }

    /** Reads the adapter form and sends it through the controller. */
    public void applyEndpoint() {
        try {
            int timeout = parseWholeNumber(timeoutField.getText(), "The timeout");
            int retries = parseWholeNumber(retriesField.getText(), "The retry attempts");
            AdapterEndpointConfigDto sent = controller.configureAdapterEndpoint(
                    (String) systemComboBox.getSelectedItem(), urlField.getText(), timeout, retries,
                    mockModeCheckBox.isSelected());
            showFeedback("Configuration of " + sent.adapterCode() + " sent: " + sent.serviceUrl());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    private static LocalDateTime parseDateTime(String text, String field) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.strip(), DATE_TIME);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(field + " must be written as yyyy-MM-dd HH:mm", e);
        }
    }

    private static int parseWholeNumber(String text, String field) {
        try {
            return Integer.parseInt(text == null ? "" : text.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be a whole number", e);
        }
    }

    public void showFeedback(String message) {
        feedbackLabel.setText(message == null ? " " : message);
    }

    public void showError(String message) {
        feedbackLabel.setText("Error: " + (message == null ? "Unexpected error" : message));
    }

    public JTextField getFromField() {
        return fromField;
    }

    public JTextField getToField() {
        return toField;
    }

    public JTextField getActorField() {
        return actorField;
    }

    public JButton getLoadButton() {
        return loadButton;
    }

    public JTable getAuditTable() {
        return auditTable;
    }

    public DefaultTableModel getAuditTableModel() {
        return auditTableModel;
    }

    public JComboBox<String> getSystemComboBox() {
        return systemComboBox;
    }

    public JTextField getUrlField() {
        return urlField;
    }

    public JTextField getTimeoutField() {
        return timeoutField;
    }

    public JTextField getRetriesField() {
        return retriesField;
    }

    public JCheckBox getMockModeCheckBox() {
        return mockModeCheckBox;
    }

    public JButton getApplyEndpointButton() {
        return applyEndpointButton;
    }

    public JLabel getFeedbackLabel() {
        return feedbackLabel;
    }
}
