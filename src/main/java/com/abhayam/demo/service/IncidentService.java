package com.abhayam.demo.service;

import com.abhayam.demo.entity.Incident;
import com.abhayam.demo.entity.User;
import com.abhayam.demo.repository.IncidentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class IncidentService {

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private IncidentAiService incidentAiService;

    // Citizen ke apne incidents
    public List<Incident> getUserIncidents(User user) {
        return incidentRepository.findByUserOrderByCreatedAtDesc(user);
    }

    // Police ke liye SAARI complaints
    public List<Incident> getAllIncidents() {
        return incidentRepository.findAllByOrderByCreatedAtDesc();
    }

    // Backward-compatible overload
    public Incident saveIncident(String category, String location, String description, User user) {
        return saveIncident(category, location, description, user, false, false);
    }

    // One-tap SOS emergency alert
    public Incident triggerSosAlert(String location, String note, User user, boolean anonymous) {
        String safeLocation = (location != null && !location.isBlank()) ? location.trim() : "Live / Unspecified Location";
        String safeNote = (note != null && !note.isBlank())
                ? note.trim()
                : "Emergency SOS triggered by user requesting immediate safety response.";
        return saveIncident("EMERGENCY_SOS", safeLocation, safeNote, user, anonymous, true);
    }

    // Save Incident with Anonymous / SOS flags + Spring AI + Fallback Rule Engine
    public Incident saveIncident(String category,
                                   String location,
                                   String description,
                                   User user,
                                   boolean anonymous,
                                   boolean sosAlert) {
        String threatLevel;
        String analysisSummary;

        try {
            IncidentAiService.AiResult aiResult =
                    incidentAiService.analyzeIncident(category, location, description);

            String rawLevel = (aiResult != null && aiResult.threatLevel() != null)
                    ? aiResult.threatLevel().trim().toUpperCase()
                    : "";
            threatLevel = normalizeThreatLevel(rawLevel, category, description, sosAlert);

            String rawSummary = (aiResult != null) ? aiResult.analysisSummary() : null;
            analysisSummary = (rawSummary != null && !rawSummary.isBlank())
                    ? rawSummary.trim()
                    : buildFallbackSummary(threatLevel, sosAlert);
        } catch (Exception e) {
            threatLevel = evaluateThreatLevel(category, description, sosAlert);
            analysisSummary = buildFallbackSummary(threatLevel, sosAlert);
        }

        if (sosAlert) {
            threatLevel = "HIGH";
        }

        Incident incident = new Incident();
        incident.setCategory(category);
        incident.setLocation(location);
        incident.setDescription(description);
        incident.setUser(user);
        incident.setAnonymous(anonymous);
        incident.setSosAlert(sosAlert);
        incident.setStatus("PENDING");
        incident.setAiThreatLevel(threatLevel);
        incident.setAiAnalysisSummary(analysisSummary);

        return incidentRepository.save(incident);
    }

    // Citizen Specific Counts
    public long getActiveCount(User user) {
        return incidentRepository.countByUserAndStatus(user, "PENDING");
    }

    public long getInvestigationCount(User user) {
        return incidentRepository.countByUserAndStatus(user, "UNDER_INVESTIGATION");
    }

    public long getResolvedCount(User user) {
        return incidentRepository.countByUserAndStatus(user, "RESOLVED");
    }

    // Global Stats for Police & Court Dashboards
    public long getTotalPendingCount() {
        return incidentRepository.countByStatus("PENDING");
    }

    public long getTotalInvestigationCount() {
        return incidentRepository.countByStatus("UNDER_INVESTIGATION");
    }

    public long getTotalResolvedCount() {
        return incidentRepository.countByStatus("RESOLVED");
    }

    // Status Update Logic
    public boolean updateStatus(Long incidentId, String newStatus) {
        if (incidentId == null || newStatus == null || newStatus.isBlank()) {
            return false;
        }

        Optional<Incident> optional = incidentRepository.findById(incidentId);
        if (optional.isPresent()) {
            Incident incident = optional.get();
            incident.setStatus(newStatus.trim().toUpperCase());
            incidentRepository.save(incident);
            return true;
        }
        return false;
    }

    private String normalizeThreatLevel(String rawLevel, String category, String description, boolean sosAlert) {
        if (sosAlert) {
            return "HIGH";
        }
        if (rawLevel.contains("HIGH") || rawLevel.contains("CRITICAL")) {
            return "HIGH";
        }
        if (rawLevel.contains("MEDIUM") || rawLevel.contains("MODERATE")) {
            return "MEDIUM";
        }
        if (rawLevel.contains("LOW")) {
            return "LOW";
        }
        return evaluateThreatLevel(category, description, false);
    }

    private String buildFallbackSummary(String threatLevel, boolean sosAlert) {
        if (sosAlert) {
            return "Emergency SOS Alert: Flagged as HIGH priority for immediate attention.";
        }
        return "Automated System Flag: Categorized as " + threatLevel
                + " priority based on incident context and keyword matching.";
    }

    private String evaluateThreatLevel(String category, String description, boolean sosAlert) {
        if (sosAlert) return "HIGH";
        if (category == null) return "LOW";

        String categoryUpper = category.toUpperCase();
        String descLower = (description != null) ? description.toLowerCase() : "";

        if (categoryUpper.contains("WOMEN_SAFETY") || categoryUpper.contains("HARASSMENT") ||
            categoryUpper.contains("SOS") || descLower.contains("stalking") ||
            descLower.contains("attack") || descLower.contains("emergency")) {
            return "HIGH";
        } else if (categoryUpper.contains("CYBER_CRIME") || categoryUpper.contains("THEFT") ||
                   descLower.contains("stolen") || descLower.contains("fraud")) {
            return "MEDIUM";
        } else {
            return "LOW";
        }
    }
}