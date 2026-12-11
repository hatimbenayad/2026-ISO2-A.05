package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientBillingController;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Desktop Swing workspace for billing actions. */
public class BillingWorkspacePanel extends JPanel {
    private final ClientBillingController controller;

    private final JTextField tariffProcedureCodeField = new JTextField(12);
    private final JCheckBox urgentCheckBox = new JCheckBox("Urgent");
    private final JButton calculateTariffButton = new JButton("Calculate");

    private final JTextField insurancePolicyNumberField = new JTextField(12);
    private final JTextField insuranceProcedureCodeField = new JTextField(12);
    private final JButton verifyInsuranceButton = new JButton("Verify");

    private final JTextField invoicePatientCipField = new JTextField(12);
    private final JTextField invoiceOrderNumberField = new JTextField(12);
    private final JTextField invoicePolicyNumberField = new JTextField(12);
    private final JButton generateInvoiceButton = new JButton("Generate Invoice");

    private final JTextField incidentAdmissionIdField = new JTextField(12);
    private final JTextField incidentDescriptionField = new JTextField(12);
    private final JTextField incidentReportedByField = new JTextField(12);
    private final JButton recordIncidentButton = new JButton("Record Incident");

    private final JLabel feedbackLabel = new JLabel(" ");

    public BillingWorkspacePanel(ClientBillingController controller) {
        super(new BorderLayout(8, 8));
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        controller.bind(this);
        buildUi();
        wireActions();
    }

    private void buildUi() {
        setBorder(BorderFactory.createTitledBorder("Billing"));

        JPanel sectionsPanel = new JPanel(new GridLayout(2, 2, 8, 8));
        sectionsPanel.add(createSection("Procedure Tariff",
                new String[]{"Procedure code:", "Urgent:"},
                new java.awt.Component[]{tariffProcedureCodeField, urgentCheckBox},
                calculateTariffButton));
        sectionsPanel.add(createSection("Insurance Authorization",
                new String[]{"Policy number:", "Procedure code:"},
                new java.awt.Component[]{insurancePolicyNumberField, insuranceProcedureCodeField},
                verifyInsuranceButton));
        sectionsPanel.add(createSection("Invoice",
                new String[]{"Patient CIP:", "Order number:", "Policy number (optional):"},
                new java.awt.Component[]{invoicePatientCipField, invoiceOrderNumberField, invoicePolicyNumberField},
                generateInvoiceButton));
        sectionsPanel.add(createSection("Admission Incident",
                new String[]{"Admission ID:", "Description:", "Reported by:"},
                new java.awt.Component[]{incidentAdmissionIdField, incidentDescriptionField, incidentReportedByField},
                recordIncidentButton));
        add(sectionsPanel, BorderLayout.CENTER);
        add(feedbackLabel, BorderLayout.SOUTH);
    }

    private static JPanel createSection(
            String title, String[] labels, java.awt.Component[] fields, JButton button) {
        JPanel section = new JPanel(new GridBagLayout());
        section.setBorder(BorderFactory.createTitledBorder(title));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(3, 4, 3, 4);
        constraints.anchor = GridBagConstraints.WEST;

        for (int row = 0; row < labels.length; row++) {
            constraints.gridx = 0;
            constraints.gridy = row;
            constraints.weightx = 0;
            constraints.fill = GridBagConstraints.NONE;
            section.add(new JLabel(labels[row]), constraints);

            constraints.gridx = 1;
            constraints.weightx = 1;
            constraints.fill = GridBagConstraints.HORIZONTAL;
            section.add(fields[row], constraints);
        }

        constraints.gridx = 1;
        constraints.gridy = labels.length;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.NONE;
        section.add(button, constraints);
        return section;
    }

    private void wireActions() {
        calculateTariffButton.addActionListener(e -> triggerCalculateTariff());
        verifyInsuranceButton.addActionListener(e -> triggerVerifyInsurance());
        generateInvoiceButton.addActionListener(e -> triggerGenerateInvoice());
        recordIncidentButton.addActionListener(e -> triggerRecordIncident());
    }

    public void triggerCalculateTariff() {
        try {
            controller.calculateTariff(tariffProcedureCodeField.getText(), urgentCheckBox.isSelected());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void triggerVerifyInsurance() {
        try {
            controller.verifyInsurance(insurancePolicyNumberField.getText(), insuranceProcedureCodeField.getText());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void triggerGenerateInvoice() {
        try {
            controller.generateInvoice(
                    invoicePatientCipField.getText(),
                    invoiceOrderNumberField.getText(),
                    invoicePolicyNumberField.getText());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void triggerRecordIncident() {
        try {
            controller.recordAdmissionIncident(
                    incidentAdmissionIdField.getText(),
                    incidentDescriptionField.getText(),
                    incidentReportedByField.getText());
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    public void showFeedback(String message) {
        feedbackLabel.setText(message == null ? " " : message);
    }

    public void showError(String message) {
        feedbackLabel.setText("Error: " + (message == null ? "Unexpected error" : message));
    }

    public JTextField getTariffProcedureCodeField() {
        return tariffProcedureCodeField;
    }

    public JCheckBox getUrgentCheckBox() {
        return urgentCheckBox;
    }

    public JButton getCalculateTariffButton() {
        return calculateTariffButton;
    }

    public JTextField getInsurancePolicyNumberField() {
        return insurancePolicyNumberField;
    }

    public JTextField getInsuranceProcedureCodeField() {
        return insuranceProcedureCodeField;
    }

    public JButton getVerifyInsuranceButton() {
        return verifyInsuranceButton;
    }

    public JTextField getInvoicePatientCipField() {
        return invoicePatientCipField;
    }

    public JTextField getInvoiceOrderNumberField() {
        return invoiceOrderNumberField;
    }

    public JTextField getInvoicePolicyNumberField() {
        return invoicePolicyNumberField;
    }

    public JButton getGenerateInvoiceButton() {
        return generateInvoiceButton;
    }

    public JTextField getIncidentAdmissionIdField() {
        return incidentAdmissionIdField;
    }

    public JTextField getIncidentDescriptionField() {
        return incidentDescriptionField;
    }

    public JTextField getIncidentReportedByField() {
        return incidentReportedByField;
    }

    public JButton getRecordIncidentButton() {
        return recordIncidentButton;
    }

    public JLabel getFeedbackLabel() {
        return feedbackLabel;
    }
}
