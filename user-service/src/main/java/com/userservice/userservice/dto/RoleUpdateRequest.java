package com.userservice.userservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotEmpty;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoleUpdateRequest {
    @NotEmpty
    private List<String> roles;   // ["ROLE_MANAGER", "ROLE_BUYER"]
}