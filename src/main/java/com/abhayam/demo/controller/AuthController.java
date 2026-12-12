package com.abhayam.demo.controller;

import com.abhayam.demo.entity.Incident;
import com.abhayam.demo.entity.User;
import com.abhayam.demo.repository.IncidentRepository;
import com.abhayam.demo.repository.UserRepository;
import com.abhayam.demo.service.IncidentService;
import com.abhayam.demo.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Controller
public class AuthController {

    private static final Path EVIDENCE_DIR = Paths.get("uploads/evidence").toAbsolutePath().normalize();
    private static final long MAX_EVIDENCE_BYTES = 25L * 1024 * 1024; // 25 MB
    private static final Set<String> ALLOWED_EVIDENCE_PREFIXES = Set.of("image/", "video/", "audio/");

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private IncidentService incidentService;

    @GetMapping("/")
    public String showAuthPage() {
        return "index";
    }

    @PostMapping("/register")
    public String handleRegister(@RequestParam("fullName") String fullName,
                                 @RequestParam("email") String email,
                                 @RequestParam("password") String password,
                                 @RequestParam(value = "role", defaultValue = "ROLE_CITIZEN") String role,
                                 @RequestParam(value = "secretKey", required = false) String secretKey,
                                 Model model) {

        String result = userService.registerUser(fullName, email, password, role, secretKey);

        if ("EMAIL_EXISTS".equals(result)) {
            model.addAttribute("errorMessage", "Email is already registered! Please Sign In.");
            return "index";
        }

        if ("INVALID_POLICE_KEY".equals(result)) {
            model.addAttribute("errorMessage", "Invalid Police Department Secret Key!");
            return "index";
        }

        if ("INVALID_COURT_KEY".equals(result)) {
            model.addAttribute("errorMessage", "Invalid Judicial Authority Secret Key!");
            return "index";
        }

        if ("INVALID_ADMIN_KEY".equals(result)) {
            model.addAttribute("errorMessage", "Invalid System Admin Secret Key!");
            return "index";
        }

        if ("SUCCESS".equals(result)) {
            model.addAttribute("successMessage", "Registration successful! Please sign in with your Email and Password.");
            return "index";
        }

        model.addAttribute("errorMessage", "Registration failed! Please try again.");
        return "index";
    }

    @PostMapping("/login")
    public String handleLogin(@RequestParam("email") String email,
                              @RequestParam("password") String password,
                              HttpSession session,
                              Model model) {

        System.out.println(">>> LOGIN ATTEMPT FOR: " + email);

        boolean isValidUser = userService.authenticateUser(email.trim(), password.trim());

        if (isValidUser) {
            Optional<User> userOpt = userRepository.findByEmail(email.trim());
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                session.setAttribute("loggedInUser", user);

                System.out.println(">>> LOGIN SUCCESS: " + user.getEmail() + " | ROLE: " + user.getRole());
                return matchRoleAndRedirect(user.getRole());
            }
        }

        System.out.println(">>> LOGIN FAILED FOR: " + email);
        model.addAttribute("loginError", "Invalid credentials! Please check your Email & Password.");
        return "index";
    }

    private String matchRoleAndRedirect(String role) {
        if (role == null) return "redirect:/citizen/dashboard";

        String cleanRole = role.trim().toUpperCase();

        return switch (cleanRole) {
            case "ROLE_POLICE", "POLICE" -> "redirect:/police/dashboard";
            case "ROLE_COURT", "COURT"   -> "redirect:/court/dashboard";
            case "ROLE_ADMIN", "ADMIN"   -> "redirect:/admin/dashboard";
            default                      -> "redirect:/citizen/dashboard";
        };
    }

    // --- COMMON PUBLIC & COURT ACCOUNTABILITY FEED ---

    @GetMapping("/public/cases")
    public String publicCasesFeed(HttpSession session, Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            model.addAttribute("user", user);
        }
        model.addAttribute("incidents", incidentService.getAllIncidents());
        return "public-cases";
    }

    // --- CITIZEN DASHBOARD ROUTES ---

    @GetMapping("/citizen/dashboard")
    public String citizenDashboard(HttpSession session, Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        model.addAttribute("user", user);
        model.addAttribute("incidents", incidentService.getUserIncidents(user));
        model.addAttribute("activeCount", incidentService.getActiveCount(user));
        model.addAttribute("investigationCount", incidentService.getInvestigationCount(user));
        model.addAttribute("resolvedCount", incidentService.getResolvedCount(user));

        return "citizen-dashboard";
    }

    @PostMapping("/citizen/report")
    public String handleIncidentSubmission(@RequestParam("category") String category,
                                           @RequestParam("location") String location,
                                           @RequestParam("description") String description,
                                           @RequestParam(value = "anonymous", defaultValue = "false") boolean anonymous,
                                           @RequestParam(value = "evidenceFile", required = false) MultipartFile evidenceFile,
                                           HttpSession session,
                                           RedirectAttributes redirectAttributes) throws IOException {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        String storedFileName = null;
        String contentType = null;

        if (evidenceFile != null && !evidenceFile.isEmpty()) {
            if (evidenceFile.getSize() > MAX_EVIDENCE_BYTES) {
                redirectAttributes.addFlashAttribute("errorMessage", "Evidence file size must be 25 MB or less.");
                return "redirect:/citizen/dashboard";
            }

            contentType = evidenceFile.getContentType();
            String finalContentType = contentType;
            boolean allowed = finalContentType != null &&
                    ALLOWED_EVIDENCE_PREFIXES.stream().anyMatch(finalContentType::startsWith);

            if (!allowed) {
                redirectAttributes.addFlashAttribute("errorMessage", "Only image, video, or audio evidence files are allowed.");
                return "redirect:/citizen/dashboard";
            }

            Files.createDirectories(EVIDENCE_DIR);

            String cleanedName = StringUtils.cleanPath(
                    evidenceFile.getOriginalFilename() != null ? evidenceFile.getOriginalFilename() : "evidence");
            String ext = "";
            int dotIdx = cleanedName.lastIndexOf('.');
            if (dotIdx > -1 && dotIdx < cleanedName.length() - 1) {
                ext = cleanedName.substring(dotIdx).replaceAll("[^a-zA-Z0-9.]", "");
            }

            storedFileName = UUID.randomUUID() + ext;
            Path targetPath = EVIDENCE_DIR.resolve(storedFileName).normalize();
            if (!targetPath.startsWith(EVIDENCE_DIR)) {
                throw new SecurityException("Invalid evidence file path");
            }

            Files.copy(evidenceFile.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
        }

        incidentService.saveIncident(category, location, description, user, anonymous, false);

        if (storedFileName != null) {
            Optional<Incident> latestIncidentOpt = incidentRepository.findTopByUserOrderByIdDesc(user);
            if (latestIncidentOpt.isPresent()) {
                Incident savedIncident = latestIncidentOpt.get();
                savedIncident.setEvidenceFileName(storedFileName);
                savedIncident.setEvidenceFileType(
                        (contentType != null && !contentType.isBlank())
                                ? contentType
                                : MediaType.APPLICATION_OCTET_STREAM_VALUE
                );
                incidentRepository.save(savedIncident);
            }
        }

        redirectAttributes.addFlashAttribute("successMessage", "Official complaint submitted successfully.");
        return "redirect:/citizen/dashboard";
    }

    @GetMapping("/evidence/{fileName:.+}")
    public ResponseEntity<Resource> serveEvidenceFile(@PathVariable String fileName, HttpSession session) throws IOException {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String safeFileName = Paths.get(fileName).getFileName().toString();
        Path filePath = EVIDENCE_DIR.resolve(safeFileName).normalize();

        if (!filePath.startsWith(EVIDENCE_DIR) || !Files.exists(filePath)) {
            return ResponseEntity.notFound().build();
        }

        if (!isAuthorizedForEvidence(user, safeFileName)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Resource resource = new UrlResource(filePath.toUri());
        String mimeType = Files.probeContentType(filePath);
        if (mimeType == null) {
            mimeType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mimeType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + safeFileName + "\"")
                .body(resource);
    }

    private boolean isAuthorizedForEvidence(User user, String safeFileName) {
        String role = user.getRole() != null ? user.getRole().trim().toUpperCase() : "";
        if (Set.of("ROLE_POLICE", "POLICE", "ROLE_COURT", "COURT", "ROLE_ADMIN", "ADMIN").contains(role)) {
            return true;
        }

        if (Set.of("ROLE_CITIZEN", "CITIZEN").contains(role)) {
            return incidentRepository.findAll().stream()
                    .filter(inc -> safeFileName.equals(inc.getEvidenceFileName()))
                    .anyMatch(inc -> inc.getUser() != null && inc.getUser().getId() != null
                            && inc.getUser().getId().equals(user.getId()));
        }

        return false;
    }

    @PostMapping("/citizen/sos")
    public String handleSosAlert(@RequestParam(value = "location", required = false) String location,
                                 @RequestParam(value = "note", required = false) String note,
                                 @RequestParam(value = "anonymous", defaultValue = "true") boolean anonymous,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        incidentService.triggerSosAlert(location, note, user, anonymous);
        redirectAttributes.addFlashAttribute("successMessage", "Emergency SOS alert dispatched to response team.");
        return "redirect:/citizen/dashboard";
    }

    // --- POLICE DASHBOARD ROUTES ---

    @GetMapping("/police/dashboard")
    public String policeDashboard(HttpSession session, Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        if (!"ROLE_POLICE".equalsIgnoreCase(user.getRole()) && !"POLICE".equalsIgnoreCase(user.getRole())) {
            return "redirect:/";
        }

        model.addAttribute("user", user);
        model.addAttribute("incidents", incidentService.getAllIncidents());
        model.addAttribute("pendingCount", incidentService.getTotalPendingCount());
        model.addAttribute("investigationCount", incidentService.getTotalInvestigationCount());
        model.addAttribute("resolvedCount", incidentService.getTotalResolvedCount());

        return "police-dashboard";
    }

    @PostMapping("/police/update-status")
    public String updateIncidentStatus(@RequestParam("incidentId") Long incidentId,
                                       @RequestParam("status") String status,
                                       HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        incidentService.updateStatus(incidentId, status);
        return "redirect:/police/dashboard";
    }

    // --- COURT DASHBOARD ROUTES ---

    @GetMapping("/court/dashboard")
    public String courtDashboard(HttpSession session, Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        if (!"ROLE_COURT".equalsIgnoreCase(user.getRole()) && !"COURT".equalsIgnoreCase(user.getRole())) {
            return "redirect:/";
        }

        model.addAttribute("user", user);
        model.addAttribute("incidents", incidentService.getAllIncidents());
        model.addAttribute("pendingCount", incidentService.getTotalPendingCount());
        model.addAttribute("investigationCount", incidentService.getTotalInvestigationCount());
        model.addAttribute("resolvedCount", incidentService.getTotalResolvedCount());

        return "court-dashboard";
    }

    @PostMapping("/court/update-hearing")
    public String updateJudicialHearingOrder(@RequestParam("incidentId") Long incidentId,
                                             @RequestParam("hearingStage") String hearingStage,
                                             @RequestParam(value = "nextHearingDate", required = false) String nextHearingDate,
                                             @RequestParam(value = "status", required = false) String status,
                                             @RequestParam("orderNote") String orderNote,
                                             HttpSession session,
                                             RedirectAttributes redirectAttributes) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        if (!"ROLE_COURT".equalsIgnoreCase(user.getRole()) && !"COURT".equalsIgnoreCase(user.getRole())) {
            return "redirect:/";
        }

        if (status != null && !status.isBlank()) {
            incidentService.updateStatus(incidentId, status.trim());
        }

        Optional<Incident> incidentOpt = incidentRepository.findById(incidentId);
        if (incidentOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Incident #ABH-" + incidentId + " not found.");
            return "redirect:/court/dashboard";
        }

        Incident inc = incidentOpt.get();
        String existingSummary = inc.getAiAnalysisSummary() != null ? inc.getAiAnalysisSummary() : "";
        String datePart = (nextHearingDate != null && !nextHearingDate.isBlank())
                ? " | Next Hearing: " + nextHearingDate.trim()
                : "";
        String courtUpdate = "[Court Stage: " + hearingStage.trim() + datePart + "] " + orderNote.trim();
        inc.setAiAnalysisSummary(existingSummary.isBlank() ? courtUpdate : existingSummary + " | " + courtUpdate);
        incidentRepository.save(inc);

        redirectAttributes.addFlashAttribute("successMessage", "Judicial hearing stage and order note recorded for #ABH-" + incidentId + ".");
        return "redirect:/court/dashboard";
    }

    // --- ADMIN DASHBOARD ROUTES ---

    @GetMapping("/admin/dashboard")
    public String adminDashboard(@RequestParam(value = "keyword", required = false) String keyword,
                                 HttpSession session,
                                 Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/";

        if (!"ROLE_ADMIN".equalsIgnoreCase(user.getRole()) && !"ADMIN".equalsIgnoreCase(user.getRole())) {
            return "redirect:/";
        }

        model.addAttribute("user", user);
        model.addAttribute("users", (keyword != null && !keyword.isBlank())
                ? userRepository.searchByNameOrEmail(keyword.trim())
                : userRepository.findAll());
        model.addAttribute("incidents", incidentService.getAllIncidents());
        model.addAttribute("citizenCount", userRepository.countByRole("ROLE_CITIZEN"));
        model.addAttribute("policeCount", userRepository.countByRole("ROLE_POLICE"));
        model.addAttribute("courtCount", userRepository.countByRole("ROLE_COURT"));
        model.addAttribute("keyword", keyword);

        return "admin-dashboard";
    }

    @GetMapping("/admin/user/{id}")
    public String adminUserDetails(@PathVariable("id") Long id,
                                   HttpSession session,
                                   Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) return "redirect:/";

        if (!"ROLE_ADMIN".equalsIgnoreCase(loggedInUser.getRole()) && !"ADMIN".equalsIgnoreCase(loggedInUser.getRole())) {
            return "redirect:/";
        }

        Optional<User> targetUserOpt = userRepository.findById(id);
        if (targetUserOpt.isEmpty()) {
            return "redirect:/admin/dashboard";
        }

        User targetUser = targetUserOpt.get();
        model.addAttribute("user", loggedInUser);
        model.addAttribute("selectedUser", targetUser);
        model.addAttribute("userIncidents", incidentService.getUserIncidents(targetUser));

        return "admin-user-details";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }
}