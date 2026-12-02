package com.skybook.notifications.infrastructure;

import com.skybook.notifications.domain.NotificationPort;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingNotificationAdapter implements NotificationPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationAdapter.class);

    @Override
    public void notifyReservationConfirmed(UUID reservationId, String bookingCode) {
        log.info("Notification dispatched [SANDBOX]: reservation={} bookingCode={} event=CONFIRMED",
                reservationId, bookingCode);
    }

    @Override
    public void notifyReservationCancelled(UUID reservationId, String bookingCode) {
        log.info("Notification dispatched [SANDBOX]: reservation={} bookingCode={} event=CANCELLED",
                reservationId, bookingCode);
    }
}
