package com.skybook.notifications.domain;

import java.util.UUID;

public interface NotificationPort {

    void notifyReservationConfirmed(UUID reservationId, String bookingCode);

    void notifyReservationCancelled(UUID reservationId, String bookingCode);
}
