package com.notificationservice.notificationservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationLogDto {
    private Long id;
    private Long notificationId;
    private String kafkaTopic;
    private Integer attempt;
    private String response;
    private Boolean success;
    private LocalDateTime createdAt;
}
