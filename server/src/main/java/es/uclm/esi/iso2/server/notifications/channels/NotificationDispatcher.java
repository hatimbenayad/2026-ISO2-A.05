package es.uclm.esi.iso2.server.notifications.channels;

import es.uclm.esi.iso2.common.notifications.NotificationDto;
import java.util.List;
import java.util.Objects;

public final class NotificationDispatcher {
    private final List<INotificationChannel> channels;

    public NotificationDispatcher(List<INotificationChannel> channels) {
        Objects.requireNonNull(channels, "channels must not be null");
        this.channels = List.copyOf(channels);
    }

    public int dispatch(NotificationDto notification) {
        if (notification == null) {
            throw new IllegalArgumentException("Notification cannot be null");
        }
        int dispatchedCount = 0;
        for (INotificationChannel channel : channels) {
            if (channel.supports(notification.type())) {
                channel.dispatch(notification);
                dispatchedCount++;
            }
        }
        return dispatchedCount;
    }

    public List<INotificationChannel> getChannels() {
        return channels;
    }
}