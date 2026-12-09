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
import java.awt.CardLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Multi-role desktop navigation container for Physician, Billing, Admissions, Clinical History, PDF Viewer and System
 * Administrator audit dashboard workspaces.
 */
public class MultiRoleNavigationContainer extends JPanel {
    public static final String CARD_PHYSICIAN = "PHYSICIAN";
    public static final String CARD_BILLING = "BILLING";
    public static final String CARD_ADMISSIONS = "ADMISSIONS";
    public static final String CARD_HISTORY = "PATIENT_HISTORY";
    public static final String CARD_PDF = "PDF_VIEWER";
    public static final String CARD_AUDIT = "AUDIT_DASHBOARD";

    private final PhysicianWorkspacePanel physicianWorkspace;
    private final BillingWorkspacePanel billingWorkspace;
    private final AdmissionsWorkspacePanel admissionsWorkspace;
    private final ClinicalHistoryPanel clinicalHistoryPanel;
    private final PdfExportViewerPanel pdfExportViewerPanel;
    private final AuditDashboardPanel auditDashboardPanel;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentDeck = new JPanel(cardLayout);
    private final JLabel sessionHeaderLabel = new JLabel("Session: Guest");
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton physicianNavButton = new JButton("Physician Workspace");
    private final JButton billingNavButton = new JButton("Billing & Incidents");
    private final JButton admissionsNavButton = new JButton("Admissions Workspace");
    private final JButton historyNavButton = new JButton("Clinical History & Alerts");
    private final JButton pdfNavButton = new JButton("PDF Export Viewer");
    private final JButton auditNavButton = new JButton("Audit Log & Adapters");
    private String activeCardKey = CARD_HISTORY;

    public MultiRoleNavigationContainer(
            ClientOrderController orderController,
            ClientNotificationController notificationController) {
        this(
                orderController,
                notificationController,
                new ClientBillingController(new NoOpBillingService()),
                new ClientAdmissionsController(new NoOpAdmissionsService()));
    }

    public MultiRoleNavigationContainer(
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController) {
        this(
                orderController,
                notificationController,
                billingController,
                new ClientAdmissionsController(new NoOpAdmissionsService()));
    }

    public MultiRoleNavigationContainer(
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController,
            ClientAdmissionsController admissionsController) {
        this(orderController, notificationController, billingController, admissionsController,
                new ClientAuditController(new NoOpAdminService()));
    }

    public MultiRoleNavigationContainer(
            ClientOrderController orderController,
            ClientNotificationController notificationController,
            ClientBillingController billingController,
            ClientAdmissionsController admissionsController,
            ClientAuditController auditController) {
        super(new BorderLayout(8, 8));
        Objects.requireNonNull(orderController, "orderController must not be null");
        Objects.requireNonNull(notificationController, "notificationController must not be null");
        Objects.requireNonNull(billingController, "billingController must not be null");
        Objects.requireNonNull(admissionsController, "admissionsController must not be null");
        Objects.requireNonNull(auditController, "auditController must not be null");
        this.physicianWorkspace = new PhysicianWorkspacePanel(orderController);
        this.billingWorkspace = new BillingWorkspacePanel(billingController);
        this.admissionsWorkspace = new AdmissionsWorkspacePanel(admissionsController);
        this.clinicalHistoryPanel = new ClinicalHistoryPanel(notificationController);
        this.pdfExportViewerPanel = new PdfExportViewerPanel(notificationController);
        this.auditDashboardPanel = new AuditDashboardPanel(auditController);
        buildUi();
    }

    private void buildUi() {
        setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        headerPanel.add(sessionHeaderLabel, BorderLayout.WEST);
        add(headerPanel, BorderLayout.NORTH);

        JPanel navButtons = new JPanel(new GridLayout(6, 1, 6, 6));
        navButtons.setBorder(BorderFactory.createTitledBorder("Navigation"));
        navButtons.add(physicianNavButton);
        navButtons.add(billingNavButton);
        navButtons.add(admissionsNavButton);
        navButtons.add(historyNavButton);
        navButtons.add(pdfNavButton);
        navButtons.add(auditNavButton);
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.add(navButtons, BorderLayout.NORTH);
        add(sidebar, BorderLayout.WEST);

        contentDeck.add(physicianWorkspace, CARD_PHYSICIAN);
        contentDeck.add(billingWorkspace, CARD_BILLING);
        contentDeck.add(admissionsWorkspace, CARD_ADMISSIONS);
        contentDeck.add(clinicalHistoryPanel, CARD_HISTORY);
        contentDeck.add(pdfExportViewerPanel, CARD_PDF);
        contentDeck.add(auditDashboardPanel, CARD_AUDIT);
        add(contentDeck, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);

        clinicalHistoryPanel.setOnOpenPdfViewer(record -> {
            pdfExportViewerPanel.loadFromHistoryRecord(record);
            navigateTo(CARD_PDF);
        });

        physicianNavButton.addActionListener(e -> navigateTo(CARD_PHYSICIAN));
        billingNavButton.addActionListener(e -> navigateTo(CARD_BILLING));
        admissionsNavButton.addActionListener(e -> navigateTo(CARD_ADMISSIONS));
        historyNavButton.addActionListener(e -> navigateTo(CARD_HISTORY));
        pdfNavButton.addActionListener(e -> navigateTo(CARD_PDF));
        auditNavButton.addActionListener(e -> navigateTo(CARD_AUDIT));

        refreshForCurrentSession();
    }

    public void refreshForCurrentSession() {
        ClientSessionContext context = ClientSessionContext.getInstance();
        AuthSessionDto session = context.getSession();
        if (!context.isAuthenticated() || session == null) {
            sessionHeaderLabel.setText("Session: Guest (Not Authenticated)");
            physicianNavButton.setEnabled(false);
            billingNavButton.setEnabled(false);
            admissionsNavButton.setEnabled(false);
            auditNavButton.setEnabled(false);
            navigateTo(CARD_HISTORY);
            return;
        }
        sessionHeaderLabel.setText("User: " + session.username() + " | Roles: " + context.getRoles());
        boolean physician = context.isPhysician();
        boolean administrativeStaff = context.hasRole(Role.ADMINISTRATIVE_STAFF);
        boolean administrator = context.hasRole(Role.SYSTEM_ADMINISTRATOR);
        physicianNavButton.setEnabled(physician);
        billingNavButton.setEnabled(administrativeStaff);
        admissionsNavButton.setEnabled(administrativeStaff);
        auditNavButton.setEnabled(administrator);
        if (physician) {
            navigateTo(CARD_PHYSICIAN);
        } else if (administrativeStaff) {
            navigateTo(CARD_BILLING);
        } else if (administrator) {
            navigateTo(CARD_AUDIT);
        } else {
            navigateTo(CARD_HISTORY);
        }
    }

    public void navigateTo(String cardKey) {
        if (!getAvailableCards().contains(cardKey)) {
            throw new IllegalArgumentException("Unknown workspace card: " + cardKey);
        }
        if (CARD_PHYSICIAN.equals(cardKey) && !physicianNavButton.isEnabled()) {
            showStatus("Access denied: PHYSICIAN role required");
            return;
        }
        if ((CARD_BILLING.equals(cardKey) || CARD_ADMISSIONS.equals(cardKey)) && !admissionsNavButton.isEnabled()) {
            showStatus("Access denied: ADMINISTRATIVE_STAFF role required");
            return;
        }
        if (CARD_AUDIT.equals(cardKey) && !auditNavButton.isEnabled()) {
            showStatus("Access denied: SYSTEM_ADMINISTRATOR role required");
            return;
        }
        cardLayout.show(contentDeck, cardKey);
        activeCardKey = cardKey;
        showStatus("Active view: " + cardKey);
    }

    public void showStatus(String message) {
        statusLabel.setText(message == null ? " " : message);
        physicianWorkspace.showStatus(message);
    }

    public List<String> getAvailableCards() {
        return List.of(CARD_PHYSICIAN, CARD_BILLING, CARD_ADMISSIONS, CARD_HISTORY, CARD_PDF, CARD_AUDIT);
    }

    public String getActiveCardKey() {
        return activeCardKey;
    }

    public PhysicianWorkspacePanel getPhysicianWorkspace() {
        return physicianWorkspace;
    }

    public BillingWorkspacePanel getBillingWorkspace() {
        return billingWorkspace;
    }

    public AdmissionsWorkspacePanel getAdmissionsWorkspace() {
        return admissionsWorkspace;
    }

    public ClinicalHistoryPanel getClinicalHistoryPanel() {
        return clinicalHistoryPanel;
    }

    public PdfExportViewerPanel getPdfExportViewerPanel() {
        return pdfExportViewerPanel;
    }

    public AuditDashboardPanel getAuditDashboardPanel() {
        return auditDashboardPanel;
    }

    public JLabel getSessionHeaderLabel() {
        return sessionHeaderLabel;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }

    public JButton getPhysicianNavButton() {
        return physicianNavButton;
    }

    public JButton getBillingNavButton() {
        return billingNavButton;
    }

    public JButton getAdmissionsNavButton() {
        return admissionsNavButton;
    }

    public JButton getAuditNavButton() {
        return auditNavButton;
    }

    public JButton getHistoryNavButton() {
        return historyNavButton;
    }

    public JButton getPdfNavButton() {
        return pdfNavButton;
    }
}