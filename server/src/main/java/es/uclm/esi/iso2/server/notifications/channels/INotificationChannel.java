package es.uclm.esi.iso2.server.notifications.channels;

import es.uclm.esi.iso2.common.notifications.NotificationDto;
import es.uclm.esi.iso2.common.notifications.NotificationType;

public interface INotificationChannel {
    String getChannelName();

    boolean supports(NotificationType type);

    void dispatch(NotificationDto notification);
}