package com.userservice.userservice.services;

import com.userservice.userservice.dto.AuthRequest;
import com.userservice.userservice.dto.AuthResponse;
import com.userservice.userservice.dto.RegisterRequest;
import com.userservice.userservice.dto.RoleUpdateRequest;
import com.userservice.userservice.dto.UserDto;

import java.util.List;

public interface UserServices {

    // auth
    public AuthResponse login(AuthRequest authRequest);
    public AuthResponse refresh(String refreshToken);
    public String register(RegisterRequest registerRequest);

    // read
   public UserDto getById(Long id);
   public UserDto getByEmail(String email);
   public List<UserDto> getAllUsers();



    // update
    public String updateUserById(Long id, UserDto userDto);
    public String updateRoles(Long id, RoleUpdateRequest roleUpdateRequest);
    public String updateStatus(Long id, boolean active);
    public void softDelete(Long id);
}