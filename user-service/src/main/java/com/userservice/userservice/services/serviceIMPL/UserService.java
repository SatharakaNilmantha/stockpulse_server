package com.userservice.userservice.services.serviceIMPL;

import com.userservice.userservice.exception.DuplicateException;
import com.userservice.userservice.exception.NotFoundException;
import com.userservice.userservice.config.JwtService;
import com.userservice.userservice.dto.*;
import com.userservice.userservice.entity.Role;
import com.userservice.userservice.entity.User;
import com.userservice.userservice.repository.RoleRepository;
import com.userservice.userservice.repository.UserReository;
import com.userservice.userservice.services.UserServices;
import org.modelmapper.ModelMapper;
import org.modelmapper.TypeToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class UserService implements UserServices {

    @Autowired
    private UserReository userReository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ModelMapper modelMapper;

    @Autowired
    private JwtService jwtService;

    // ==========================================================
    // REGISTER — creates account as INACTIVE (pending approval)
    // ==========================================================
    @Override
    public String register(RegisterRequest registerRequest) {
        try {
            // Check if user already exists
            if (userReository.existsByEmail(registerRequest.getEmail())) {
                throw new DuplicateException("A User with this email already exists.");
            }
            registerRequest.setPassword(passwordEncoder.encode(registerRequest.getPassword()));

            //  Find the default role
            Role buyerRole = roleRepository.findByName("BUYER");
            if (buyerRole == null) {
                throw new NotFoundException("Default role BUYER missing — seed it first");
            }

            //  Map DTO to entity using ModelMapper
            User user = modelMapper.map(registerRequest, User.class);

            // Set fields that are not mapped automatically
            user.setIsActive(false); // pending admin approval
            user.setRoles(Set.of(buyerRole));

            // 6. Save to database
            userReository.save(user);

            return "User registered successfully. Please wait for admin approval.";

        } catch (DuplicateException | NotFoundException e) {
            throw e;
        } catch (Exception e) {
            return "An error occurred while saving the user: " + e.getMessage();
        }
    }

    // ==========================================================
    // LOGIN — block if isActive == false
    // ==========================================================
    @Override
    public AuthResponse login(AuthRequest authRequest) {
        try {
            User user = userReository.getUserByEmail(authRequest.getEmail());

            if (user == null) {
                throw new NotFoundException("User not found with email: " + authRequest.getEmail());
            }
            if (!passwordEncoder.matches(authRequest.getPassword(), user.getPassword())) {
                throw new RuntimeException("Invalid password");
            }

            // BLOCK pending / deactivated users
            if (Boolean.FALSE.equals(user.getIsActive())) {
                throw new RuntimeException("Account is not active. Please wait for admin approval.");
            }

            List<String> roleNames = user.getRoles().stream()
                    .map(Role::getName)
                    .collect(Collectors.toList());

            String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), roleNames);
            String refreshToken = jwtService.generateRefreshToken(user.getEmail());

            return AuthResponse.builder()
                    .accessToken(accessToken)
                    .refreshToken(refreshToken)
                    .tokenType("Bearer")
                    .userId(user.getId())
                    .email(user.getEmail())
                    .fullName(user.getFullName())
                    .roles(roleNames)
                    .build();

        } catch (NotFoundException e) {
            throw e;
        } catch (Exception e) {
            // Re-throw cleanly so GlobalExceptionHandler returns the real message
            throw new RuntimeException(e.getMessage());
        }
    }



    // ==========================================================
    // REFRESH
    // ==========================================================
    @Override
    public AuthResponse refresh(String refreshToken) {
        if (refreshToken == null || !jwtService.isTokenValid(refreshToken)) {
            throw new RuntimeException("Invalid refresh token");
        }
        String email = jwtService.extractEmail(refreshToken);
        User user = userReository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found"));

        // Also block refresh if user was deactivated/rejected
        if (Boolean.FALSE.equals(user.getIsActive())) {
            throw new RuntimeException("Account is not active.");
        }

        List<String> roleNames = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toList());

        return AuthResponse.builder()
                .accessToken(jwtService.generateAccessToken(user.getId(), user.getEmail(), roleNames))
                .refreshToken(jwtService.generateRefreshToken(user.getEmail()))
                .tokenType("Bearer")
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .roles(roleNames)
                .build();
    }



    // ==========================================================
    // READ
    // ==========================================================
    @Override
    public UserDto getById(Long id) {
        try {
            User user = userReository.getUserById(id);
            return  modelMapper.map(user, UserDto.class);
        }catch (Exception e){
            throw  new NotFoundException("User with ID " + id + " not found or couldn't be getten.");
        }
    }

    @Override
    public UserDto getByEmail(String email) {
        try {
            User user = userReository.getUserByEmail(email);
            return  modelMapper.map(user, UserDto.class);
        }catch (Exception e){
            throw  new NotFoundException("User with Email " + email + " not found or couldn't be getten.");
        }
    }

    @Override
    public List<UserDto> getAllUsers() {
        List<User> users = userReository.findAll();
        return modelMapper.map(users, new TypeToken<List<UserDto>>() {}.getType());
    }



    // ==========================================================
    // UPDATE
    // ==========================================================
    @Override
    public String updateUserById(Long id, UserDto userDto) {

        try {
            User user = find(id);
            if (user==null) {
                throw new NotFoundException("User not found with ID: " + id);
            }
            if (userDto.getFullName() != null) user.setFullName(userDto.getFullName());
            if (userDto.getPhone() != null) user.setPhone(userDto.getPhone());
            if (userDto.getIsActive() != null) user.setIsActive(userDto.getIsActive());
            if (userDto.getRoles() != null) {
                Set<Role> newRoles = userDto.getRoles().stream()
                        .map(name -> {
                            Role role = roleRepository.findByName(name);
                            if (role == null) {
                                throw new NotFoundException("Role not found: " + name);
                            }
                            return role;
                        })
                        .collect(Collectors.toSet());
                user.setRoles(newRoles);
            }

           return "User updated successfully with ID: " + id;

        }catch (NotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Failed to update user: " + e.getMessage());
        }

    }

    @Override
    public String updateRoles(Long id, RoleUpdateRequest roleUpdateRequest) {
        User user = find(id);

        Set<Role> newRoles = roleUpdateRequest.getRoles().stream()
                .map(name -> {
                    Role role = roleRepository.findByName(name);

                    if (role == null) {
                        throw new NotFoundException("Role not found: " + name);
                    }
                    return role;
                })
                .collect(Collectors.toSet());

        user.setRoles(newRoles);

        return "User roles updated successfully for ID: " + id;
    }

    @Override
    public String updateStatus(Long id, boolean active) {
        try {
            // 1. Check if user exists
            if (!userReository.existsById(id)) {
                throw new NotFoundException("User not found with ID: " + id);
            }

            // 2. Update status
            userReository.updateUserStatusById(id, active);

            // 3. Return success
            return "User status updated successfully for ID: " + id;

        } catch (NotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Failed to update user status: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public void softDelete(Long id) {
        User user = find(id);
        user.setIsActive(false);
        userReository.save(user);
    }

    // ==========================================================
    // HELPERS
    // ==========================================================
    private User find(Long id) {
        return userReository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found: " + id));
    }


}