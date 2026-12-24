package com.pict.gatesecurity.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pict.gatesecurity.dto.auth.LoginRequest;
import com.pict.gatesecurity.dto.student.StudentRegisterRequest;
import com.pict.gatesecurity.repository.AuthorizedStudentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests verifying the updated main student dataset and student registration flow.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class StudentAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthorizedStudentRepository authorizedStudentRepository;

    @Test
    void datasetLoadedFromAttachedSheet_andAllowsF24CE342Registration() throws Exception {
        assertThat(authorizedStudentRepository.count()).isEqualTo(4198L);
        assertThat(authorizedStudentRepository.existsByStudentIdIgnoreCase("F24IT32")).isFalse();

        mockMvc.perform(get("/api/v1/auth/student/verify-id")
                        .param("studentId", "F24CE342"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.studentId").value("F24CE342"))
                .andExpect(jsonPath("$.data.fullName").value("DESHMUKH RIYA NILESH"))
                .andExpect(jsonPath("$.data.department").value("CE"))
                .andExpect(jsonPath("$.data.academicYear").value("TE"))
                .andExpect(jsonPath("$.data.division").value("2"));

        StudentRegisterRequest reg = StudentRegisterRequest.builder()
                .studentId("F24CE342")
                .fullName("Deshmukh Riya Nilesh")
                .email("f24ce342@pict.edu")
                .phone("8862053028")
                .password("Student123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/student/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value("F24CE342"))
                .andExpect(jsonPath("$.data.user.role").value("STUDENT"));

        LoginRequest login = LoginRequest.builder()
                .username("F24CE342")
                .password("Student123!")
                .expectedRole("STUDENT")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("STUDENT"));
    }

    @Test
    void verifyId_supportsFirstYearSevenCharAndPhdStudents() throws Exception {
        mockMvc.perform(get("/api/v1/auth/student/verify-id")
                        .param("studentId", "F260164"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.department").value("IT"))
                .andExpect(jsonPath("$.data.academicYear").value("FE"))
                .andExpect(jsonPath("$.data.division").value("1"));

        mockMvc.perform(get("/api/v1/auth/student/verify-id")
                        .param("studentId", "P24CE004"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.department").value("CE"))
                .andExpect(jsonPath("$.data.academicYear").value("PhD"));
    }
}
