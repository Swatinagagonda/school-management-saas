package com.schoolmanagement.communication;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Data access for {@link NotificationDelivery}.
 *
 * <p>Thin today because nothing retries yet. It exists now so that the
 * delivery record is written from the first channel rather than retrofitted
 * around the second.
 */
public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    List<NotificationDelivery> findByNotificationId(Long notificationId);

    @Query("SELECT d.channel, d.status, COUNT(d) FROM NotificationDelivery d "
            + "WHERE d.notification.id IN :notificationIds GROUP BY d.channel, d.status")
    List<Object[]> summariseFor(@Param("notificationIds") List<Long> notificationIds);
}
