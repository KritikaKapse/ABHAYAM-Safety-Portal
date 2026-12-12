package com.abhayam.demo.repository;

import com.abhayam.demo.entity.Incident;
import com.abhayam.demo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface IncidentRepository extends JpaRepository<Incident, Long> {

    // 1. Citizen ke apne incidents (Newest First)
    List<Incident> findByUserOrderByCreatedAtDesc(User user);

    // 2. Police ke liye SAARI complaints (Newest First)
    List<Incident> findAllByOrderByCreatedAtDesc();

    // 3. Status wise counts (Citizen Dashboard ke liye)
    long countByUserAndStatus(User user, String status);

    // 4. Global Status wise counts (Police Dashboard ke liye)
    long countByStatus(String status);

    // 5. Latest incident of a specific user (for attaching uploaded evidence metadata)
    Optional<Incident> findTopByUserOrderByIdDesc(User user);
}