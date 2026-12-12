package com.abhayam.demo.repository;

import com.abhayam.demo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    // 1. Existing Methods for Auth
    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);

    // 2. Fetch Users by Role (e.g., Fetch all "ROLE_POLICE" or "ROLE_CITIZEN")
    List<User> findByRole(String role);

    // 3. Count Total Users by Role (For Admin & Police Stat Cards)
    long countByRole(String role);

    // 4. Search Users by Name or Email (For Admin User Management Table Search)
    @Query("SELECT u FROM User u WHERE LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    List<User> searchByNameOrEmail(@Param("keyword") String keyword);
}