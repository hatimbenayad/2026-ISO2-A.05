package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientAdminController;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.admin.UserAccountDto;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/** Desktop Swing workspace for system-administrator user and maintenance management (CU27–CU29). */
public class SystemAdminWorkspacePanel extends JPanel {
    private static final String[] USER_COLUMNS = {"ID", "Username", "Email", "Role", "Active"};

    private final ClientAdminController controller;
    private final JTabbedPane tabs = new JTabbedPane();
    private final DefaultTableModel userTableModel = new DefaultTableModel(USER_COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JTable userTable = new JTable(userTableModel);
    private final JTextField usernameField = new JTextField(10);
    private final JTextField emailField = new JTextField(16);
    private final JComboBox<Role> roleComboBox = new JComboBox<>(Role.values());
    private final JButton createUserButton = new JButton("Create user");
    private final JButton deactivateUserButton = new JButton("Deactivate selected");
    private final JTextField roomField = new JTextField(10);
    private final JTextField startField = new JTextField(16);
    private final JTextField endField = new JTextField(16);
    private final JTextField reasonField = new JTextField(18);
    private final JButton registerWindowButton = new JButton("Register window");
    private final JLabel statusLabel = new JLabel(" ");

    public SystemAdminWorkspacePanel(ClientAdminController controller) {
        super(new BorderLayout(8, 8));
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        buildUi();
        wireActions();
    }

    private void buildUi() {
        setBorder(BorderFactory.createTitledBorder("System Administration (CU27–CU29)"));
        userTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JPanel usersPanel = new JPanel(new BorderLayout(8, 8));
        JPanel userForm = new JPanel(new FlowLayout(FlowLayout.LEFT));
        userForm.add(new JLabel("Username:"));
        userForm.add(usernameField);
        userForm.add(new JLabel("Email:"));
        userForm.add(emailField);
        userForm.add(new JLabel("Role:"));
        userForm.add(roleComboBox);
        userForm.add(createUserButton);
        userForm.add(deactivateUserButton);
        usersPanel.add(userForm, BorderLayout.NORTH);
        usersPanel.add(new JScrollPane(userTable), BorderLayout.CENTER);

        JPanel maintenancePanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        maintenancePanel.add(new JLabel("Room:"));
        maintenancePanel.add(roomField);
        maintenancePanel.add(new JLabel("Start (yyyy-MM-dd HH:mm):"));
        maintenancePanel.add(startField);
        maintenancePanel.add(new JLabel("End (yyyy-MM-dd HH:mm):"));
        maintenancePanel.add(endField);
        maintenancePanel.add(new JLabel("Reason:"));
        maintenancePanel.add(reasonField);
        maintenancePanel.add(registerWindowButton);

        tabs.addTab("Users", usersPanel);
        tabs.addTab("Maintenance", maintenancePanel);
        add(tabs, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
    }

    private void wireActions() {
        createUserButton.addActionListener(event -> triggerCreateUser());
        deactivateUserButton.addActionListener(event -> triggerDeactivateSelectedUser());
        registerWindowButton.addActionListener(event -> triggerRegisterMaintenanceWindow());
    }

    public void triggerCreateUser() {
        try {
            controller.createUser(usernameField.getText(), emailField.getText(),
                    (Role) roleComboBox.getSelectedItem());
            showUsers(controller.getSessionAccounts());
            showFeedback("User created");
        } catch (RuntimeException exception) {
            showError(exception.getMessage());
        }
    }

    public void triggerDeactivateSelectedUser() {
        int selectedRow = userTable.getSelectedRow();
        if (selectedRow < 0) {
            showError("Select a user to deactivate");
            return;
        }
        String userId = (String) userTableModel.getValueAt(userTable.convertRowIndexToModel(selectedRow), 0);
        try {
            controller.deactivateUser(userId);
            showUsers(controller.getSessionAccounts());
            showFeedback("User deactivated");
        } catch (RuntimeException exception) {
            showError(exception.getMessage());
        }
    }

    public void triggerRegisterMaintenanceWindow() {
        try {
            controller.registerMaintenanceWindow(
                    roomField.getText(), startField.getText(), endField.getText(), reasonField.getText());
            showFeedback("Maintenance window registered");
        } catch (RuntimeException exception) {
            showError(exception.getMessage());
        }
    }

    public void showUsers(List<UserAccountDto> users) {
        userTableModel.setRowCount(0);
        if (users == null) {
            return;
        }
        for (UserAccountDto user : users) {
            userTableModel.addRow(new Object[] {
                    user.userId(), user.username(), user.email(), user.role(), user.isActive()
            });
        }
    }

    public void showFeedback(String message) {
        statusLabel.setText(message == null ? " " : message);
    }

    public void showError(String message) {
        statusLabel.setText("Error: " + (message == null ? "Unexpected error" : message));
    }

    public JTabbedPane getTabs() {
        return tabs;
    }

    public DefaultTableModel getUserTableModel() {
        return userTableModel;
    }

    public JTable getUserTable() {
        return userTable;
    }

    public JTextField getUsernameField() {
        return usernameField;
    }

    public JTextField getEmailField() {
        return emailField;
    }

    public JComboBox<Role> getRoleComboBox() {
        return roleComboBox;
    }

    public JButton getCreateUserButton() {
        return createUserButton;
    }

    public JButton getDeactivateUserButton() {
        return deactivateUserButton;
    }

    public JTextField getRoomField() {
        return roomField;
    }

    public JTextField getStartField() {
        return startField;
    }

    public JTextField getEndField() {
        return endField;
    }

    public JTextField getReasonField() {
        return reasonField;
    }

    public JButton getRegisterWindowButton() {
        return registerWindowButton;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }
}
