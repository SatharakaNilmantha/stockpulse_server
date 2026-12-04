package com.notificationservice.notificationservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

/** What user-service returns from /internal/users/** (only the fields we need). */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserContact {
    private Long id;
    private String email;
    private String fullName;
}
