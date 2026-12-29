package com.pict.gatesecurity.service;

import com.pict.gatesecurity.dto.faculty.FacultyOutpassRequest;
import com.pict.gatesecurity.dto.faculty.FacultyOutpassResponse;
import com.pict.gatesecurity.dto.faculty.FacultyReturnConfirmRequest;
import com.pict.gatesecurity.entity.FacultyOutpass;
import com.pict.gatesecurity.entity.FacultyProfile;
import com.pict.gatesecurity.entity.User;
import com.pict.gatesecurity.entity.enums.FacultyOutpassStatus;
import com.pict.gatesecurity.entity.enums.UserRole;
import com.pict.gatesecurity.mapper.UserMapper;
import com.pict.gatesecurity.repository.*;
import com.pict.gatesecurity.security.JwtUtil;
import com.pict.gatesecurity.service.impl.FacultyOutpassServiceImpl;
import com.pict.gatesecurity.util.QrCodeGenerator;
import com.pict.gatesecurity.util.StudentQrTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FacultyQrEligibilityTest {

    @Mock private AuthorizedFacultyRepository authorizedFacultyRepository;
    @Mock private FacultyProfileRepository facultyProfileRepository;
    @Mock private FacultyOutpassRepository facultyOutpassRepository;
    @Mock private UserRepository userRepository;
    @Mock private GateRepository gateRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;
    @Mock private UserMapper userMapper;
    @Mock private AuditLogService auditLogService;

    private StudentQrTokenService studentQrTokenService;
    private QrCodeGenerator qrCodeGenerator;
    private FacultyOutpassServiceImpl facultyOutpassService;

    private User facultyUser;
    private User guardUser;

    @BeforeEach
    void setUp() {
        studentQrTokenService = new StudentQrTokenService("test-faculty-qr-signing-secret-32-chars");
        qrCodeGenerator = new QrCodeGenerator();
        facultyOutpassService = new FacultyOutpassServiceImpl(
                authorizedFacultyRepository,
                facultyProfileRepository,
                facultyOutpassRepository,
                userRepository,
                gateRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtUtil,
                userMapper,
                auditLogService,
                qrCodeGenerator,
                studentQrTokenService
        );

        facultyUser = User.builder()
                .id(10L)
                .username("510")
                .fullName("Prof. Dipali Kadam")
                .role(UserRole.FACULTY)
                .active(true)
                .build();

        guardUser = User.builder()
                .id(20L)
                .username("Guard001")
                .fullName("Security Guard 001")
                .role(UserRole.GUARD)
                .active(true)
                .build();
    }

    @Test
    void generateOutpass_shouldPersistTokenAndReturnStableQrWhileActive() {
        OffsetDateTime generatedAt = OffsetDateTime.now();
        FacultyProfile profile = FacultyProfile.builder()
                .id(1L).user(facultyUser).empNo("510").department("IT").build();

        when(userRepository.findByUsername("510")).thenReturn(Optional.of(facultyUser));
        when(facultyOutpassRepository.existsByFacultyIdAndStatus(10L, FacultyOutpassStatus.OUTPASS_GENERATED)).thenReturn(false);
        when(facultyOutpassRepository.existsByQrToken(anyString())).thenReturn(false);
        when(facultyProfileRepository.findByUserId(10L)).thenReturn(Optional.of(profile));
        when(facultyOutpassRepository.save(any(FacultyOutpass.class))).thenAnswer(inv -> {
            FacultyOutpass saved = inv.getArgument(0);
            saved.setId(55L);
            saved.setCreatedAt(generatedAt);
            return saved;
        });

        FacultyOutpassResponse created = facultyOutpassService.generateOutpass(
                FacultyOutpassRequest.builder().reason("Official Duty").explanation("Bank").build(),
                "510"
        );

        assertTrue(Boolean.TRUE.equals(created.getQrEligible()));
        assertNotNull(created.getQrCodeDataUrl());
        assertTrue(created.getQrCodeDataUrl().startsWith("data:image/png;base64,"));
        assertNotNull(created.getQrIssuedAt());

        FacultyOutpass persisted = FacultyOutpass.builder()
                .id(55L)
                .passNumber(created.getPassNumber())
                .faculty(facultyUser)
                .facultyEmpNo("510")
                .facultyName("Prof. Dipali Kadam")
                .department("IT")
                .reason("Official Duty")
                .status(FacultyOutpassStatus.OUTPASS_GENERATED)
                .qrToken("PersistedFacultyQrToken1234567890")
                .qrIssuedAt(generatedAt)
                .generatedAt(generatedAt)
                .createdAt(generatedAt)
                .build();

        when(facultyOutpassRepository.findFirstByFacultyIdAndStatusOrderByIdDesc(10L, FacultyOutpassStatus.OUTPASS_GENERATED))
                .thenReturn(Optional.of(persisted));

        FacultyOutpassResponse read1 = facultyOutpassService.getMyActiveOutpass("510");
        FacultyOutpassResponse read2 = facultyOutpassService.getMyActiveOutpass("510");
        assertEquals(read1.getQrCodeDataUrl(), read2.getQrCodeDataUrl());
        assertTrue(Boolean.TRUE.equals(read1.getQrEligible()));

        // Transition to RETURNED_TO_CAMPUS disables QR
        when(userRepository.findByUsername("Guard001")).thenReturn(Optional.of(guardUser));
        when(facultyOutpassRepository.findById(55L)).thenReturn(Optional.of(persisted));
        when(facultyOutpassRepository.save(any(FacultyOutpass.class))).thenAnswer(inv -> inv.getArgument(0));

        FacultyOutpassResponse returned = facultyOutpassService.confirmFacultyReturn(
                55L, new FacultyReturnConfirmRequest("Verified", 1L), "Guard001");

        assertEquals(FacultyOutpassStatus.RETURNED_TO_CAMPUS, returned.getStatus());
        assertFalse(Boolean.TRUE.equals(returned.getQrEligible()));
        assertNull(returned.getQrCodeDataUrl());
        assertNull(returned.getQrIssuedAt());
    }
}
