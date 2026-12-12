package com.abhayam.demo.service;

import com.abhayam.demo.entity.User;
import com.abhayam.demo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.security.police-key}")
    private String policeSecretKey;

    @Value("${app.security.court-key}")
    private String courtSecretKey;

    @Value("${app.security.admin-key}")
    private String adminSecretKey;

    public String registerUser(String fullName, String email, String password, String role, String secretKey) {

        String cleanName = (fullName != null) ? fullName.trim() : "";
        String cleanEmail = (email != null) ? email.trim() : "";
        String cleanRole = (role != null) ? role.trim().toUpperCase() : "ROLE_CITIZEN";

        if (userRepository.existsByEmail(cleanEmail)) {
            return "EMAIL_EXISTS";
        }

        if ("ROLE_POLICE".equals(cleanRole)) {
            if (secretKey == null || !secretKey.trim().equals(policeSecretKey)) {
                return "INVALID_POLICE_KEY";
            }
        } else if ("ROLE_COURT".equals(cleanRole)) {
            if (secretKey == null || !secretKey.trim().equals(courtSecretKey)) {
                return "INVALID_COURT_KEY";
            }
        } else if ("ROLE_ADMIN".equals(cleanRole)) {
            if (secretKey == null || !secretKey.trim().equals(adminSecretKey)) {
                return "INVALID_ADMIN_KEY";
            }
        }

        String encodedPassword = passwordEncoder.encode(password);
        User user = new User(cleanName, cleanEmail, encodedPassword, cleanRole);
        userRepository.save(user);
        return "SUCCESS";
    }

    public boolean authenticateUser(String email, String rawPassword) {
        if (email == null || rawPassword == null) {
            return false;
        }

        String cleanEmail = email.trim();
        Optional<User> userOptional = userRepository.findByEmail(cleanEmail);
        if (userOptional.isEmpty()) {
            userOptional = userRepository.findAll().stream()
                    .filter(u -> u.getEmail() != null && u.getEmail().trim().equalsIgnoreCase(cleanEmail))
                    .findFirst();
        }

        if (userOptional.isPresent()) {
            User user = userOptional.get();
            String storedPassword = user.getPassword();
            if (storedPassword == null) {
                return false;
            }

            if (passwordEncoder.matches(rawPassword, storedPassword)) {
                return true;
            }

            // Purane plain-text passwords ke liye fallback + automatic BCrypt upgrade
            boolean isBcrypt = storedPassword.startsWith("$2a$")
                    || storedPassword.startsWith("$2b$")
                    || storedPassword.startsWith("$2y$");
            if (!isBcrypt && rawPassword.equals(storedPassword)) {
                user.setPassword(passwordEncoder.encode(rawPassword));
                userRepository.save(user);
                return true;
            }
        }

        return false;
    }
}