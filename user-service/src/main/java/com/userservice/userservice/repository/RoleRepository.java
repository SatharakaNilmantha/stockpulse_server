package com.userservice.userservice.repository;


import com.userservice.userservice.entity.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    @Transactional
    @Query(value="SELECT * FROM roles WHERE name = ?1",nativeQuery = true)
    Role findByName(String name);
}