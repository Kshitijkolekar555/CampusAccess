package com.pict.gatesecurity.service;

import com.pict.gatesecurity.dto.student.StudentRegisterRequest;
import com.pict.gatesecurity.dto.student.StudentVerifyResponse;
import com.pict.gatesecurity.entity.AuthorizedStudent;
import com.pict.gatesecurity.exception.BadRequestException;
import com.pict.gatesecurity.mapper.UserMapper;
import com.pict.gatesecurity.repository.AuthorizedStudentRepository;
import com.pict.gatesecurity.repository.RefreshTokenRepository;
import com.pict.gatesecurity.repository.StudentProfileRepository;
import com.pict.gatesecurity.repository.UserRepository;
import com.pict.gatesecurity.security.JwtUtil;
import com.pict.gatesecurity.service.impl.StudentAuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentAuthServiceImplTest {

    @Mock private AuthorizedStudentRepository authorizedStudentRepository;
    @Mock private UserRepository userRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;
    @Mock private UserMapper userMapper;
    @Mock private AuditLogService auditLogService;
    @Mock private NotificationService notificationService;

    private StudentAuthServiceImpl studentAuthService;

    @BeforeEach
    void setUp() {
        studentAuthService = new StudentAuthServiceImpl(
                authorizedStudentRepository, userRepository, studentProfileRepository,
                refreshTokenRepository, passwordEncoder, jwtUtil, userMapper,
                auditLogService, notificationService
        );
        ReflectionTestUtils.setField(studentAuthService, "refreshTokenExpiryMs", 604800000L);
    }

    @Test
    void verifyStudentId_redactsSensitivePiiFields() {
        AuthorizedStudent auth = AuthorizedStudent.builder()
                .studentId("F24IT001")
                .enrollmentNo("EN12345")
                .prn("F24IT001")
                .rollNumber("32101")
                .fullName("Rohan Rajesh Patil")
                .department("IT")
                .academicYear("TE")
                .email("rohan.secret@pict.edu")
                .mobile("9876543210")
                .build();

        when(authorizedStudentRepository.findAuthorizedByIdentifier("F24IT001")).thenReturn(Optional.of(auth));
        when(userRepository.findFirstByUsernameIgnoreCase("F24IT001")).thenReturn(Optional.empty());
        when(studentProfileRepository.findFirstByPrnIgnoreCase("F24IT001")).thenReturn(Optional.empty());

        StudentVerifyResponse response = studentAuthService.verifyStudentId("F24IT001");

        assertTrue(response.isEligible());
        assertNull(response.getEmail());
        assertNull(response.getMobile());
        assertNull(response.getEnrollmentNo());
        assertNull(response.getRollNumber());
        assertNull(response.getPrn());
        assertNotEquals("Rohan Rajesh Patil", response.getFullName());
        assertTrue(response.getFullName().contains("*"));
    }

    @Test
    void registerStudent_rejectsPartialNameSubstringBypass() {
        AuthorizedStudent auth = AuthorizedStudent.builder()
                .studentId("F24IT001")
                .fullName("Rohan Rajesh Patil")
                .build();

        StudentRegisterRequest req = new StudentRegisterRequest();
        req.setStudentId("F24IT001");
        req.setFullName("Patil");
        req.setPassword("Secret@123");

        when(authorizedStudentRepository.findAuthorizedByIdentifier("F24IT001")).thenReturn(Optional.of(auth));

        assertThrows(BadRequestException.class, () -> studentAuthService.registerStudent(req));
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void getMyProfile_returnsFullStudentDirectoryDetailsForAuthenticatedStudent() {
        var user = com.pict.gatesecurity.entity.User.builder()
                .id(10L)
                .username("F260164")
                .fullName("TARUN KUMAR")
                .email("tarunkumar70067@gmail.com")
                .phone("7006727631")
                .role(com.pict.gatesecurity.entity.enums.UserRole.STUDENT)
                .build();
        var profile = com.pict.gatesecurity.entity.StudentProfile.builder()
                .user(user)
                .prn("F260164")
                .rollNumber("10101")
                .department("IT")
                .academicYear("FE")
                .division("FE")
                .build();
        var auth = AuthorizedStudent.builder()
                .studentId("F260164")
                .enrollmentNo("F260164")
                .rollNumber("10101")
                .fullName("TARUN KUMAR")
                .department("IT")
                .academicYear("FE")
                .className("F Y. B.Tech.")
                .division("FE")
                .mobile("7006727631")
                .email("tarunkumar70067@gmail.com")
                .build();

        when(userRepository.findFirstByUsernameIgnoreCase("F260164")).thenReturn(Optional.of(user));
        when(studentProfileRepository.findByUserId(10L)).thenReturn(Optional.of(profile));
        when(authorizedStudentRepository.findAuthorizedByIdentifier("F260164")).thenReturn(Optional.of(auth));

        StudentVerifyResponse response = studentAuthService.getMyProfile("F260164");

        assertEquals("F260164", response.getEnrollmentNo());
        assertEquals("10101", response.getRollNumber());
        assertEquals("IT", response.getDepartment());
        assertEquals("F Y. B.Tech.", response.getClassName());
        assertEquals("7006727631", response.getMobile());
    }
}
