package es.uclm.esi.iso2.server.notifications.channels;

import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

public class MockSmsNotificationChannel implements INotificationChannel {
    private final List<NotificationDto> delivered = new CopyOnWriteArrayList<>();

    @Override
    public String getChannelName() {
        return "MOCK_SMS";
    }

    @Override
    public boolean supports(NotificationType type) {
        return type == NotificationType.REMINDER
                || type == NotificationType.APPOINTMENT_RESCHEDULED
                || type == NotificationType.PREPARATION_ALERT;
    }

    @Override
    public void dispatch(NotificationDto notification) {
        Objects.requireNonNull(notification, "notification must not be null");
        if (notification.recipientCip().isBlank()) {
            throw new IllegalArgumentException("Recipient CIP cannot be blank");
        }
        delivered.add(notification);
    }

    public List<NotificationDto> getDeliveredNotifications() {
        return List.copyOf(delivered);
    }
}