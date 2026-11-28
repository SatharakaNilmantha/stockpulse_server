package com.userservice.userservice.controller;

import com.userservice.userservice.dto.RoleUpdateRequest;
import com.userservice.userservice.dto.UserDto;
import com.userservice.userservice.services.UserServices;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    @Autowired
    private UserServices userServices;

    // ---------- /me ----------
    @GetMapping("/me/{email}")
    public ResponseEntity<UserDto> me (@PathVariable String email) {
       return ResponseEntity.ok(userServices.getByEmail(email));
    }

    // ---------- admin endpoints ----------
    @GetMapping("/getAll")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserDto>> getAllUsers() {
        List<UserDto> users = userServices.getAllUsers();
        return ResponseEntity.ok(users);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserDto> getById(@PathVariable Long id) {
        UserDto user = userServices.getById(id);
        return ResponseEntity.ok(user);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> updateUser(@PathVariable Long id, @RequestBody UserDto userDto) {
        String updatedResponse = userServices.updateUserById(id, userDto);
        return ResponseEntity.ok(updatedResponse);
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> updateRoles(@PathVariable Long id, @RequestBody RoleUpdateRequest roleUpdateRequest) {
        String updatedResponse = userServices.updateRoles(id, roleUpdateRequest);
        return ResponseEntity.ok(updatedResponse);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> updateStatus(@PathVariable Long id, @RequestParam boolean active) {
        String updatedResponse = userServices.updateStatus(id, active);
        return ResponseEntity.ok(updatedResponse);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        userServices.softDelete(id);
        return ResponseEntity.noContent().build();
    }
}