package com.pict.gatesecurity.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pict.gatesecurity.dto.auth.LoginRequest;
import com.pict.gatesecurity.dto.faculty.FacultyRegisterRequest;
import com.pict.gatesecurity.dto.student.StudentRegisterRequest;
import com.pict.gatesecurity.entity.User;
import com.pict.gatesecurity.entity.enums.UserRole;
import com.pict.gatesecurity.repository.AuthorizedStudentRepository;
import com.pict.gatesecurity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AuthLoginIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthorizedStudentRepository authorizedStudentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void login_succeedsForAllSeededPortalsAndFaculty() throws Exception {
        assertLoginSuccess("Guard001", "Guard123!", "SECURITY_GUARD", "GUARD");
        assertLoginSuccess("guard1", "Guard123!", "SECURITY_GUARD", "GUARD");
        assertLoginSuccess("admin", "ChangeMe@123", "ADMIN", "ADMIN");
        assertLoginSuccess("warden1", "Warden123!", "HOSTEL_WARDEN", "HOSTEL_WARDEN");
        assertLoginSuccess("student1", "Student123!", "STUDENT", "STUDENT");

        FacultyRegisterRequest facultyReg = FacultyRegisterRequest.builder()
                .empNo("376")
                .fullName("RACHNA AMISH KARNAVAT")
                .email("rachna376.test@pict.edu")
                .password("Faculty123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/faculty/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(facultyReg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("FACULTY"));

        assertLoginSuccess("376", "Faculty123!", "FACULTY", "FACULTY");
    }

    @Test
    void login_returns401ForInvalidPasswordInsteadOf500() throws Exception {
        LoginRequest req = LoginRequest.builder()
                .username("Guard001")
                .password("WrongPass!")
                .expectedRole("SECURITY_GUARD")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    @Test
    void login_returns401ForDisabledAccountInsteadOf500() throws Exception {
        if (userRepository.findFirstByUsernameIgnoreCase("disabled_guard").isEmpty()) {
            userRepository.save(User.builder()
                    .username("disabled_guard")
                    .passwordHash(passwordEncoder.encode("Secret123!"))
                    .role(UserRole.SECURITY_GUARD)
                    .fullName("Disabled Guard")
                    .email("disabled.guard@pict.edu")
                    .active(false)
                    .build());
        }

        LoginRequest req = LoginRequest.builder()
                .username("disabled_guard")
                .password("Secret123!")
                .expectedRole("SECURITY_GUARD")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Account is disabled"));
    }

    @Test
    void login_returns400OnRoleMismatchInsteadOf500() throws Exception {
        LoginRequest req = LoginRequest.builder()
                .username("student1")
                .password("Student123!")
                .expectedRole("ADMIN")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void excelRoster_loads2026StudentsAndSupportsVerifyRegisterLoginAndProfile() throws Exception {
        assertEquals(4197L, authorizedStudentRepository.count());

        mockMvc.perform(get("/api/v1/auth/student/verify-id")
                        .param("studentId", "F260164"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.studentId").value("F260164"))
                .andExpect(jsonPath("$.data.department").value("IT"))
                .andExpect(jsonPath("$.data.email").doesNotExist());

        StudentRegisterRequest reg = StudentRegisterRequest.builder()
                .studentId("F260164")
                .fullName("TARUN KUMAR")
                .email("tarunkumar.test@pict.edu")
                .password("Student@2026")
                .build();

        mockMvc.perform(post("/api/v1/auth/student/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("STUDENT"));

        LoginRequest loginReq = LoginRequest.builder()
                .username("F260164")
                .password("Student@2026")
                .expectedRole("STUDENT")
                .build();

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("STUDENT"))
                .andReturn();

        JsonNode root = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = root.path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/student/my-profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enrollmentNo").value("F260164"))
                .andExpect(jsonPath("$.data.rollNumber").value("10101"))
                .andExpect(jsonPath("$.data.department").value("IT"))
                .andExpect(jsonPath("$.data.className").value("F Y. B.Tech."));
    }

    private void assertLoginSuccess(String username, String password, String expectedRole, String returnedRole) throws Exception {
        LoginRequest req = LoginRequest.builder()
                .username(username)
                .password(password)
                .expectedRole(expectedRole)
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value(returnedRole));
    }
}
