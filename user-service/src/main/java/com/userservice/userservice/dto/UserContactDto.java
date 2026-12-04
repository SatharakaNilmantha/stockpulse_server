package com.userservice.userservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Minimal user data for internal (service-to-service) calls. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserContactDto {
    private Long id;
    private String email;
    private String fullName;
}
