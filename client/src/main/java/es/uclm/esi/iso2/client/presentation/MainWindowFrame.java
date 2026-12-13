package es.uclm.esi.iso2.client.presentation;

import es.uclm.esi.iso2.client.controller.ClientAdmissionsController;
import es.uclm.esi.iso2.client.controller.ClientAuditController;
import es.uclm.esi.iso2.client.controller.ClientBillingController;
import es.uclm.esi.iso2.client.controller.ClientNotificationController;
import es.uclm.esi.iso2.client.controller.ClientOrderController;
import es.uclm.esi.iso2.client.controller.ClientSessionContext;
import es.uclm.esi.iso2.common.access.domain.Role;
import es.uclm.esi.iso2.common.access.dto.AuthSessionDto;
import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.SwingConstants;

/** Main desktop container hosting the multi-role navigation workspace. */
public class MainWindowFrame extends JFrame {
    private final MultiRoleNavigationContainer navigationContainer;
    private final JLabel statusBar = new JLabel(" ");
    private final JMenuItem signOutItem = new JMenuItem("Clear session");

    public MainWindowFrame(
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController,
            ClientAdmissionsController admissionsController) {
        this(orderController, notificationController, billingController, admissionsController,
                new ClientAuditController(new NoOpAdminService()));
    }

    public MainWindowFrame(
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController,
            ClientAdmissionsController admissionsController,
            ClientAuditController auditController) {
        super("SESCAM Radiodiagnostics");
        this.navigationContainer = new MultiRoleNavigationContainer(
                orderController, notificationController, billingController, admissionsController, auditController);
        buildUi();
    }

    public MainWindowFrame(
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController) {
        this(
                orderController,
                notificationController,
                billingController,
                new ClientAdmissionsController(new NoOpAdmissionsService()));
    }

    public MainWindowFrame(
            ClientOrderController orderController,
            ClientNotificationController notificationController) {
        this(
                orderController,
                notificationController,
                new ClientBillingController(new NoOpBillingService()),
                new ClientAdmissionsController(new NoOpAdmissionsService()));
    }

    public MainWindowFrame(ClientOrderController controller) {
        this(controller, new ClientNotificationController(new NoOpNotificationService()));
    }

    public MainWindowFrame() {
        this(new ClientOrderController(new NoOpOrderService()));
    }

    public static MainWindowFrame createIfSupported(ClientOrderController controller) {
        if (GraphicsEnvironment.isHeadless()) {
            return null;
        }
        return new MainWindowFrame(controller);
    }

    public static MainWindowFrame createIfSupported(
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController,
            ClientAdmissionsController admissionsController,
            ClientAuditController auditController) {
        if (GraphicsEnvironment.isHeadless()) {
            return null;
        }
        return new MainWindowFrame(
                orderController, notificationController, billingController, admissionsController, auditController);
    }

    private void buildUi() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        setJMenuBar(createMenuBar());
        add(navigationContainer, BorderLayout.CENTER);
        statusBar.setHorizontalAlignment(SwingConstants.LEFT);
        add(statusBar, BorderLayout.SOUTH);
        setSize(960, 640);
        setLocationRelativeTo(null);
        signOutItem.addActionListener(event -> {
            ClientSessionContext.getInstance().clearSession();
            navigationContainer.refreshForCurrentSession();
            showStatus("Session cleared");
        });
        updateSessionStatus();
    }

    public JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();
        JMenu fileMenu = new JMenu("File");
        JMenuItem exitItem = new JMenuItem("Exit");
        exitItem.addActionListener(event -> dispose());
        fileMenu.add(exitItem);

        JMenu sessionMenu = new JMenu("Session");
        JMenu demoRoleMenu = new JMenu("Demo Role");
        demoRoleMenu.add(createDemoRoleItem("Switch to Patient (CU01-CU09)", Role.PATIENT, "CIP-DEMO-001"));
        demoRoleMenu.add(createDemoRoleItem("Switch to Physician (CU10-CU18)", Role.PHYSICIAN, "dr.demo"));
        demoRoleMenu.add(createDemoRoleItem(
                "Switch to Admissions Staff (CU19-CU26)", Role.ADMINISTRATIVE_STAFF, "admissions.demo"));
        demoRoleMenu.add(createDemoRoleItem(
                "Switch to System Administrator (CU27-CU32)", Role.SYSTEM_ADMINISTRATOR, "admin.demo"));
        sessionMenu.add(demoRoleMenu);
        sessionMenu.addSeparator();
        sessionMenu.add(signOutItem);

        JMenu helpMenu = new JMenu("Help");
        JMenuItem aboutItem = new JMenuItem("About");
        aboutItem.addActionListener(event ->
                JOptionPane.showMessageDialog(this,
                        "SESCAM Radiodiagnostics - Multi-Role Desktop Client",
                        "About",
                        JOptionPane.INFORMATION_MESSAGE));
        helpMenu.add(aboutItem);

        menuBar.add(fileMenu);
        menuBar.add(sessionMenu);
        menuBar.add(helpMenu);
        return menuBar;
    }

    public MultiRoleNavigationContainer getNavigationContainer() {
        return navigationContainer;
    }

    public PhysicianWorkspacePanel getWorkspace() {
        return navigationContainer.getPhysicianWorkspace();
    }

    public JLabel getStatusBar() {
        return statusBar;
    }

    public void showStatus(String message) {
        statusBar.setText(message == null ? " " : message);
        navigationContainer.showStatus(message);
    }

    public void updateSessionStatus() {
        navigationContainer.refreshForCurrentSession();
        AuthSessionDto session = ClientSessionContext.getInstance().getSession();
        if (session == null) {
            showStatus("No active session");
        } else {
            showStatus("User: " + session.username() + " | Roles: " + session.roles());
        }
    }

    private JMenuItem createDemoRoleItem(String label, Role role, String username) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(event -> switchDemoRole(role, username));
        return item;
    }

    /** Switches the active in-memory demo session role and refreshes visible workspaces. */
    public void switchDemoRole(Role role, String username) {
        if (role == null) {
            ClientSessionContext.getInstance().clearSession();
            updateSessionStatus();
            return;
        }
        String actor = username == null || username.isBlank()
                ? role.name().toLowerCase(Locale.ROOT)
                : username.trim();
        AuthSessionDto demoSession = new AuthSessionDto(
                "demo-token-" + role.name().toLowerCase(Locale.ROOT),
                actor,
                List.of(role),
                LocalDateTime.now().plusHours(4));
        ClientSessionContext.getInstance().setSession(demoSession);
        updateSessionStatus();
    }
}