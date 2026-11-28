package com.userservice.userservice.repository;

import com.userservice.userservice.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.awt.print.Pageable;
import java.util.Optional;

@Repository
public interface UserReository extends JpaRepository<User,Long> {
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);
    @Query(value="SELECT* FROM users WHERE email=?1 " ,nativeQuery = true)
    User getUserByEmail(String email);

    @Query(value="SELECT* FROM users WHERE id=?1 " ,nativeQuery = true)
    User getUserById(long id);


    @Modifying
    @Transactional
    @Query(value = "UPDATE users SET is_active = ?2 WHERE id = ?1", nativeQuery = true)
    int updateUserStatusById(Long id, boolean active);

}
