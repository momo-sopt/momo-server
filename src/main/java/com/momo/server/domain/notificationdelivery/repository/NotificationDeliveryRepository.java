package com.momo.server.domain.notificationdelivery.repository;

import com.momo.server.domain.notificationdelivery.entity.NotificationDelivery;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {
}
