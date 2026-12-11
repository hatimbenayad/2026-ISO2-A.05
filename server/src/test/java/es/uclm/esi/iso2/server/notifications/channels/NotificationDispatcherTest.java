package es.uclm.esi.iso2.server.notifications.channels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class NotificationDispatcherTest {

    @Test
    void dispatchesReminderToBothEmailAndSmsChannels() {
        MockEmailNotificationChannel email = new MockEmailNotificationChannel();
        MockSmsNotificationChannel sms = new MockSmsNotificationChannel();
        NotificationDispatcher dispatcher = new NotificationDispatcher(List.of(email, sms));

        NotificationDto reminder = new NotificationDto(
                "N-1", "CIP-001", NotificationType.REMINDER, "Appointment tomorrow", LocalDateTime.now(), false);

        int count = dispatcher.dispatch(reminder);

        assertEquals(2, count);
        assertEquals(2, dispatcher.getChannels().size());
        assertEquals("MOCK_EMAIL", email.getChannelName());
        assertEquals("MOCK_SMS", sms.getChannelName());
        assertEquals(1, email.getDeliveredNotifications().size());
        assertEquals(1, sms.getDeliveredNotifications().size());
    }

    @Test
    void dispatchesReportPublishedOnlyToEmailChannel() {
        MockEmailNotificationChannel email = new MockEmailNotificationChannel();
        MockSmsNotificationChannel sms = new MockSmsNotificationChannel();
        NotificationDispatcher dispatcher = new NotificationDispatcher(List.of(email, sms));

        NotificationDto reportAlert = new NotificationDto(
                "N-2", "CIP-001", NotificationType.REPORT_PUBLISHED, "Signed report ready", LocalDateTime.now(), false);

        assertEquals(1, dispatcher.dispatch(reportAlert));
        assertEquals(1, email.getDeliveredNotifications().size());
        assertTrue(sms.getDeliveredNotifications().isEmpty());
        assertFalse(email.supports(null));
        assertTrue(sms.supports(NotificationType.APPOINTMENT_RESCHEDULED));
        assertTrue(sms.supports(NotificationType.PREPARATION_ALERT));
    }

    @Test
    void rejectsNullNotificationAndBlankRecipient() {
        MockEmailNotificationChannel email = new MockEmailNotificationChannel();
        MockSmsNotificationChannel sms = new MockSmsNotificationChannel();
        NotificationDispatcher dispatcher = new NotificationDispatcher(List.of(email, sms));

        assertThrows(IllegalArgumentException.class, () -> dispatcher.dispatch(null));
        NotificationDto blankRecipient = new NotificationDto(
                "N-3", "   ", NotificationType.REMINDER, "Hello", LocalDateTime.now(), false);
        assertThrows(IllegalArgumentException.class, () -> email.dispatch(blankRecipient));
        assertThrows(IllegalArgumentException.class, () -> sms.dispatch(blankRecipient));
    }
}