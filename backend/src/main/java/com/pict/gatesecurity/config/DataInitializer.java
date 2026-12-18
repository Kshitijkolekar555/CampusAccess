package com.pict.gatesecurity.config;

import com.pict.gatesecurity.entity.FacultyProfile;
import com.pict.gatesecurity.entity.Gate;
import com.pict.gatesecurity.entity.User;
import com.pict.gatesecurity.entity.enums.UserRole;
import com.pict.gatesecurity.repository.FacultyProfileRepository;
import com.pict.gatesecurity.repository.GateRepository;
import com.pict.gatesecurity.repository.UserRepository;
import com.pict.gatesecurity.entity.Visitor;
import com.pict.gatesecurity.repository.VisitorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final GateRepository gateRepository;
    private final UserRepository userRepository;
    private final FacultyProfileRepository facultyProfileRepository;
    private final VisitorRepository visitorRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    @Override
    @Transactional
    public void run(String... args) {
        // Seed default gates if none exist
        if (gateRepository.count() == 0) {
            log.info("Seeding default campus gates...");
            gateRepository.save(Gate.builder()
                    .name("Gate 1 - Main Entrance")
                    .location("PICT Main Entrance — Trimurti Chowk, Dhankawadi")
                    .active(true)
                    .build());

            gateRepository.save(Gate.builder()
                    .name("Gate 2 - Hostel Entrance")
                    .location("PICT Student Hostel Gate")
                    .active(true)
                    .build());

            gateRepository.save(Gate.builder()
                    .name("Gate 3 - Rear Entrance")
                    .location("PICT Back Gate")
                    .active(true)
                    .build());
            log.info("Successfully seeded campus gates.");
        }

        // Ensure non-login system account for self-service visitor portal exists in every environment
        if (userRepository.findByUsername("visitor_portal").isEmpty()) {
            userRepository.save(User.builder()
                    .username("visitor_portal")
                    .passwordHash("$2a$12$DisabledSystemAccountNeverUsedForLogin000000000000000")
                    .role(UserRole.VISITOR)
                    .fullName("Self-Service Visitor Portal")
                    .active(false)
                    .isLateComerPermitted(false)
                    .build());
        }

        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (isProd) {
            log.info("Production profile active: skipping demo user & sample visitor seeding.");
            return;
        }

        // Seed single authorized admin user if missing
        if (userRepository.findByUsername("revansutar56@gmail.com").isEmpty()) {
            log.info("Seeding authorized admin user (revansutar56@gmail.com)...");
            userRepository.save(User.builder()
                    .username("revansutar56@gmail.com")
                    .passwordHash(passwordEncoder.encode("revansutar@56_"))
                    .role(UserRole.ADMIN)
                    .fullName("Revan Sutar (Admin)")
                    .email("revansutar56@gmail.com")
                    .active(true)
                    .build());
        }

        // Seed default guard user if missing
        if (userRepository.findByUsername("guard1").isEmpty()) {
            log.info("Seeding default guard user...");
            userRepository.save(User.builder()
                    .username("guard1")
                    .passwordHash(passwordEncoder.encode("Guard123!"))
                    .role(UserRole.GUARD)
                    .fullName("Security Guard Ramesh")
                    .email("guard1@pict.edu")
                    .active(true)
                    .build());
        }

        if (userRepository.findByUsername("Guard001").isEmpty()) {
            log.info("Seeding Guard001 user...");
            userRepository.save(User.builder()
                    .username("Guard001")
                    .passwordHash(passwordEncoder.encode("Guard123!"))
                    .role(UserRole.GUARD)
                    .fullName("Security Guard 001")
                    .email("guard001@pict.edu")
                    .active(true)
                    .build());
        }

        if (userRepository.findByUsername("guard1@123").isEmpty()) {
            log.info("Seeding guard1@123 user...");
            userRepository.save(User.builder()
                    .username("guard1@123")
                    .passwordHash(passwordEncoder.encode("Guard123_"))
                    .role(UserRole.SECURITY_GUARD)
                    .fullName("Security Guard 123")
                    .email("guard1123@pict.edu")
                    .active(true)
                    .build());
        }

        // Legacy hardcoded TE E&TCE student account (student1) removed;
        // students authenticate and register exclusively from All On-roll FE to Phd Students list 2026-27.xlsx.

        if (userRepository.findFirstByUsernameIgnoreCase("faculty1").isEmpty()) {
            log.info("Seeding default faculty user...");
            User f1 = userRepository.save(User.builder()
                    .username("faculty1")
                    .passwordHash(passwordEncoder.encode("Faculty123!"))
                    .role(UserRole.FACULTY)
                    .fullName("Prof. A. K. Joshi")
                    .email("faculty1@pict.edu")
                    .phone("9876543211")
                    .active(true)
                    .build());
            facultyProfileRepository.save(FacultyProfile.builder()
                    .user(f1)
                    .empNo("faculty1")
                    .department("Computer Engineering")
                    .staffType("Teaching")
                    .active(true)
                    .build());
        }

        if (userRepository.findByUsername("warden1").isEmpty()) {
            log.info("Seeding default warden user...");
            userRepository.save(User.builder()
                    .username("warden1")
                    .passwordHash(passwordEncoder.encode("Warden123!"))
                    .role(UserRole.HOSTEL_WARDEN)
                    .fullName("Mrs. S. Kulkarni (Warden Block B)")
                    .email("warden.kulkarni@pict.edu")
                    .phone("9812345678")
                    .active(true)
                    .build());
        }

        // Ensure visitor records for enrolled face IDs exist and are properly mapped
        String truptiFaceId = "0656d574-aaf1-4908-9226-a2827b50913f";
        Gate defaultGate = gateRepository.findAll().stream().findFirst().orElse(null);
        User defaultUser = userRepository.findFirstByOrderByIdAsc().orElse(null);

        var existingTrupti = visitorRepository.findFirstByMobileOrderByTimeInDesc("8767359653");
        if (existingTrupti.isPresent()) {
            Visitor v = existingTrupti.get();
            if (v.getFaceId() == null || !v.getFaceId().equals(truptiFaceId)) {
                v.setFaceId(truptiFaceId);
                if (v.getPhotoPath() == null && v.getPhotoUrl() == null) {
                    v.setPhotoUrl("/uploads/visitor-photos/visitor_1792387071192_aef83a0f.jpg");
                    v.setPhotoPath("/uploads/visitor-photos/visitor_1792387071192_aef83a0f.jpg");
                }
                visitorRepository.save(v);
                log.info("Linked existing visitor {} to enrolled faceId {}", v.getName(), truptiFaceId);
            }
        } else if (visitorRepository.findFirstByFaceIdOrderByTimeInDesc(truptiFaceId).isEmpty() && defaultGate != null) {
            log.info("Seeding default visitor record for enrolled faceId {}...", truptiFaceId);
            visitorRepository.save(Visitor.builder()
                    .name("Trupti")
                    .mobile("8767359653")
                    .purpose("Campus Visit")
                    .hostName("General Inquiry")
                    .hostType(com.pict.gatesecurity.entity.enums.HostType.OTHER)
                    .hostDepartment(com.pict.gatesecurity.entity.enums.HostDepartment.ADMIN)
                    .gate(defaultGate)
                    .timeIn(java.time.OffsetDateTime.now().minusHours(2))
                    .timeOut(java.time.OffsetDateTime.now().minusHours(1))
                    .idProofType("Digital Pass")
                    .idProofNumber("VT-77278")
                    .photoUrl("/uploads/visitor-photos/visitor_1792387071192_aef83a0f.jpg")
                    .photoPath("/uploads/visitor-photos/visitor_1792387071192_aef83a0f.jpg")
                    .faceId(truptiFaceId)
                    .status(com.pict.gatesecurity.entity.enums.PassStatus.COMPLETED)
                    .createdBy(defaultUser)
                    .build());
        }
    }
}
