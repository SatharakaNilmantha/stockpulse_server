package com.notificationservice.notificationservice.controller;

import com.notificationservice.notificationservice.dto.NotificationDto;
import com.notificationservice.notificationservice.dto.NotificationLogDto;
import com.notificationservice.notificationservice.services.NotificationServices;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    @Autowired
    private NotificationServices notificationServices;

    /** user id comes from the X-User-Id header (set by the gateway) - see SecurityConfig.GatewayHeaderFilter */
    private Long getCurrentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getCredentials();
    }

    // READ (own) - any logged in user: SELECT WHERE recipient_id = JWT.userId (paginated)
    // e.g. GET /api/notifications/my?page=0&size=20
    @GetMapping("/my")
    public ResponseEntity<Page<NotificationDto>> getMyNotifications(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(notificationServices.getMyNotifications(getCurrentUserId(), pageable));
    }

    // READ (all) - ADMIN (audit, paginated)
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<NotificationDto>> getAllNotifications(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(notificationServices.getAllNotifications(pageable));
    }

    // UPDATE (read all) - any logged in user (own notifications only)
    @PatchMapping("/read-all")
    public ResponseEntity<String> markAllAsRead() {
        return ResponseEntity.ok(notificationServices.markAllAsRead(getCurrentUserId()));
    }

    // UPDATE (read) - owner only (403 for somebody else's notification)
    @PatchMapping("/{id}/read")
    public ResponseEntity<String> markAsRead(@PathVariable Long id) {
        return ResponseEntity.ok(notificationServices.markAsRead(id, getCurrentUserId()));
    }

    // UPDATE (retry) - ADMIN: re-send the e-mail, new notification_logs row, status SENT / FAILED
    @PostMapping("/{id}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<NotificationDto> retry(@PathVariable Long id) {
        return ResponseEntity.ok(notificationServices.retry(id));
    }

    // READ (logs, optional) - ADMIN: delivery audit trail of one notification
    @GetMapping("/{id}/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<NotificationLogDto>> getLogs(@PathVariable Long id) {
        return ResponseEntity.ok(notificationServices.getLogs(id));
    }

    // DELETE - ADMIN: physical delete (logs are removed with it)
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> delete(@PathVariable Long id) {
        return ResponseEntity.ok(notificationServices.delete(id));
    }
}
