package com.notificationservice.notificationservice.services;

import com.notificationservice.notificationservice.dto.NotificationDto;
import com.notificationservice.notificationservice.dto.NotificationLogDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface NotificationServices {

    // read
    Page<NotificationDto> getMyNotifications(Long userId, Pageable pageable);
    Page<NotificationDto> getAllNotifications(Pageable pageable);
    List<NotificationLogDto> getLogs(Long notificationId);

    // update
    String markAsRead(Long notificationId, Long userId);
    String markAllAsRead(Long userId);
    NotificationDto retry(Long notificationId);

    // delete
    String delete(Long notificationId);
}
