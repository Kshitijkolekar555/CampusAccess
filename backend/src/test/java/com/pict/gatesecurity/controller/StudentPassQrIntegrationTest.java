package com.pict.gatesecurity.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pict.gatesecurity.dto.auth.LoginRequest;
import com.pict.gatesecurity.dto.outpass.HostelOutpassApprovalRequest;
import com.pict.gatesecurity.dto.outpass.HostelOutpassRequest;
import com.pict.gatesecurity.dto.studentpass.StudentGatePassApprovalRequest;
import com.pict.gatesecurity.dto.studentpass.StudentGatePassRequest;
import com.pict.gatesecurity.entity.HostelOutpass;
import com.pict.gatesecurity.entity.StudentGatePass;
import com.pict.gatesecurity.entity.enums.OutpassStatus;
import com.pict.gatesecurity.entity.enums.PassStatus;
import com.pict.gatesecurity.repository.HostelOutpassRepository;
import com.pict.gatesecurity.repository.StudentGatePassRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class StudentPassQrIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private StudentGatePassRepository studentGatePassRepository;
    @Autowired private HostelOutpassRepository hostelOutpassRepository;

    @Test
    void studentGatePassQrLifecycle_shouldFollowEligibilityAndStayStable() throws Exception {
        String studentToken = loginAndGetToken("student1", "Student123!");
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        OffsetDateTime departure = OffsetDateTime.now().plusHours(1);
        OffsetDateTime expectedReturn = departure.plusHours(4);

        StudentGatePassRequest createReq = StudentGatePassRequest.builder()
                .studentName("Test Student")
                .studentPrn("STUDENT1")
                .studentMobile("9822012345")
                .studentDepartment("CE")
                .studentClass("BE")
                .studentDivision("1")
                .purpose("Medical Appointment")
                .destination("City Clinic")
                .departureTime(departure)
                .expectedReturnTime(expectedReturn)
                .build();

        // 1. Create pending pass -> NO usable QR
        MvcResult createRes = mockMvc.perform(post("/api/v1/student-passes")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();

        JsonNode createdData = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("data");
        long passId = createdData.get("id").asLong();
        assertTrue(createdData.path("qrCodeDataUrl").isNull() || createdData.path("qrCodeDataUrl").asText().isBlank());
        assertFalse(createdData.has("qrToken"), "API response must not expose internal qrToken");

        StudentGatePass pendingEntity = studentGatePassRepository.findById(passId).orElseThrow();
        assertNull(pendingEntity.getQrToken());

        // 2. Approve pass -> generates persisted qrToken and returns QR image
        StudentGatePassApprovalRequest approveReq = StudentGatePassApprovalRequest.builder()
                .approved(true)
                .notes("Verified by guard")
                .build();

        MvcResult approveRes = mockMvc.perform(put("/api/v1/student-passes/" + passId + "/approve")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(approveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();

        String approvedQr = objectMapper.readTree(approveRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText();
        assertTrue(approvedQr.startsWith("data:image/png;base64,"));

        StudentGatePass approvedEntity = studentGatePassRepository.findById(passId).orElseThrow();
        assertNotNull(approvedEntity.getQrToken());
        assertNotNull(approvedEntity.getQrIssuedAt());

        // 3. Reopening / refreshing pass returns the exact same QR
        MvcResult getRes = mockMvc.perform(get("/api/v1/student-passes/" + passId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();

        String reopenedQr = objectMapper.readTree(getRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText();
        assertEquals(approvedQr, reopenedQr);

        // 4. Existing gate exit workflow preserves QR while ACTIVE
        MvcResult exitRes = mockMvc.perform(put("/api/v1/student-passes/" + passId + "/exit/1")
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();
        assertEquals(approvedQr, objectMapper.readTree(exitRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText());

        // 5. Existing gate entry workflow marks COMPLETED and disables usable QR
        MvcResult entryRes = mockMvc.perform(put("/api/v1/student-passes/" + passId + "/entry")
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();
        assertTrue(objectMapper.readTree(entryRes.getResponse().getContentAsString())
                .get("data").path("qrCodeDataUrl").isNull());

        // 6. Rejected pass receives no QR
        StudentGatePass rejectedPass = StudentGatePass.builder()
                .studentName("Test Student")
                .studentPrn("STUDENT1")
                .purpose("Shopping")
                .destination("Mall")
                .departureTime(departure)
                .expectedReturnTime(expectedReturn)
                .status(PassStatus.PENDING)
                .createdBy(pendingEntity.getCreatedBy())
                .build();
        rejectedPass = studentGatePassRepository.save(rejectedPass);

        MvcResult rejectRes = mockMvc.perform(put("/api/v1/student-passes/" + rejectedPass.getId() + "/approve")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(StudentGatePassApprovalRequest.builder()
                                .approved(false).rejectionReason("Invalid reason").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();
        assertTrue(objectMapper.readTree(rejectRes.getResponse().getContentAsString())
                .get("data").path("qrCodeDataUrl").isNull());
    }

    @Test
    void hostelOutpassQrLifecycle_shouldFollowEligibilityAndStayStable() throws Exception {
        String studentToken = loginAndGetToken("student1", "Student123!");
        String wardenToken = loginAndGetToken("warden1", "Warden123!");
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        OffsetDateTime departure = OffsetDateTime.now().plusHours(2);
        OffsetDateTime expectedReturn = departure.plusDays(1);

        HostelOutpassRequest createReq = HostelOutpassRequest.builder()
                .studentName("Test Student")
                .studentPrn("STUDENT1")
                .studentMobile("9822012345")
                .studentHostel("Block A")
                .studentRoom("101")
                .reason("Weekend Home Visit")
                .destination("Nashik")
                .departureTime(departure)
                .expectedReturnTime(expectedReturn)
                .parentContact("9822054321")
                .build();

        // 1. Create pending outpass -> NO usable QR
        MvcResult createRes = mockMvc.perform(post("/api/v1/hostel-outpasses")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();

        JsonNode createdData = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("data");
        long outpassId = createdData.get("id").asLong();
        assertTrue(createdData.path("qrCodeDataUrl").isNull());
        assertFalse(createdData.has("qrToken"), "API response must not expose internal qrToken");

        HostelOutpass pendingEntity = hostelOutpassRepository.findById(outpassId).orElseThrow();
        assertNull(pendingEntity.getQrToken());

        // 2. Approve outpass -> generates persisted qrToken and returns QR image
        HostelOutpassApprovalRequest approveReq = HostelOutpassApprovalRequest.builder()
                .approved(true)
                .remarks("Approved for weekend")
                .build();

        MvcResult approveRes = mockMvc.perform(put("/api/v1/hostel-outpasses/" + outpassId + "/approve")
                        .header("Authorization", "Bearer " + wardenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(approveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();

        String approvedQr = objectMapper.readTree(approveRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText();
        assertTrue(approvedQr.startsWith("data:image/png;base64,"));

        HostelOutpass approvedEntity = hostelOutpassRepository.findById(outpassId).orElseThrow();
        assertNotNull(approvedEntity.getQrToken());
        assertNotNull(approvedEntity.getQrIssuedAt());

        // 3. Reopening / refreshing outpass returns the exact same QR
        MvcResult getRes = mockMvc.perform(get("/api/v1/hostel-outpasses/" + outpassId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();
        assertEquals(approvedQr, objectMapper.readTree(getRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText());

        // 4. Existing gate exit workflow preserves QR while EXITED
        MvcResult exitRes = mockMvc.perform(put("/api/v1/hostel-outpasses/" + outpassId + "/exit/1")
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("EXITED"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();
        assertEquals(approvedQr, objectMapper.readTree(exitRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText());

        // 5. Existing gate return workflow marks RETURNED and disables usable QR
        MvcResult entryRes = mockMvc.perform(put("/api/v1/hostel-outpasses/" + outpassId + "/entry")
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();
        assertTrue(objectMapper.readTree(entryRes.getResponse().getContentAsString())
                .get("data").path("qrCodeDataUrl").isNull());

        // 6. Rejected outpass receives no QR
        HostelOutpass rejectedOutpass = HostelOutpass.builder()
                .studentName("Test Student")
                .studentPrn("STUDENT1_REJ")
                .reason("Other")
                .destination("Pune")
                .departureTime(departure)
                .expectedReturnTime(expectedReturn)
                .status(OutpassStatus.PENDING)
                .isLateReturn(false)
                .createdBy(pendingEntity.getCreatedBy())
                .build();
        rejectedOutpass = hostelOutpassRepository.save(rejectedOutpass);

        MvcResult rejectRes = mockMvc.perform(put("/api/v1/hostel-outpasses/" + rejectedOutpass.getId() + "/approve")
                        .header("Authorization", "Bearer " + wardenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(HostelOutpassApprovalRequest.builder()
                                .approved(false).rejectionReason("Incomplete info").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();
        assertTrue(objectMapper.readTree(rejectRes.getResponse().getContentAsString())
                .get("data").path("qrCodeDataUrl").isNull());
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        LoginRequest req = LoginRequest.builder().username(username).password(password).build();
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }
}
