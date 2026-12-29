package com.pict.gatesecurity.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.pict.gatesecurity.dto.auth.LoginRequest;
import com.pict.gatesecurity.dto.faculty.FacultyOutpassRequest;
import com.pict.gatesecurity.dto.faculty.FacultyRegisterRequest;
import com.pict.gatesecurity.dto.outpass.HostelOutpassApprovalRequest;
import com.pict.gatesecurity.dto.outpass.HostelOutpassRequest;
import com.pict.gatesecurity.dto.qr.QrScanRequest;
import com.pict.gatesecurity.dto.qr.QrVerifyRequest;
import com.pict.gatesecurity.dto.studentpass.StudentGatePassApprovalRequest;
import com.pict.gatesecurity.dto.studentpass.StudentGatePassRequest;
import com.pict.gatesecurity.dto.visitor.VisitorCheckInRequest;
import com.pict.gatesecurity.dto.visitor.VisitorCheckOutRequest;
import com.pict.gatesecurity.entity.AuthorizedFaculty;
import com.pict.gatesecurity.entity.FacultyOutpass;
import com.pict.gatesecurity.entity.Gate;
import com.pict.gatesecurity.entity.HostelOutpass;
import com.pict.gatesecurity.entity.StudentGatePass;
import com.pict.gatesecurity.entity.Visitor;
import com.pict.gatesecurity.entity.enums.FacultyOutpassStatus;
import com.pict.gatesecurity.entity.enums.HostDepartment;
import com.pict.gatesecurity.entity.enums.HostType;
import com.pict.gatesecurity.entity.enums.OutpassStatus;
import com.pict.gatesecurity.entity.enums.PassStatus;
import com.pict.gatesecurity.repository.AuthorizedFacultyRepository;
import com.pict.gatesecurity.repository.FacultyOutpassRepository;
import com.pict.gatesecurity.repository.GateRepository;
import com.pict.gatesecurity.repository.HostelOutpassRepository;
import com.pict.gatesecurity.repository.StudentGatePassRepository;
import com.pict.gatesecurity.repository.VisitorRepository;
import com.pict.gatesecurity.util.StudentQrTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class GateQrScanIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private GateRepository gateRepository;
    @Autowired private StudentGatePassRepository studentGatePassRepository;
    @Autowired private HostelOutpassRepository hostelOutpassRepository;
    @Autowired private AuthorizedFacultyRepository authorizedFacultyRepository;
    @Autowired private FacultyOutpassRepository facultyOutpassRepository;
    @Autowired private VisitorRepository visitorRepository;
    @Autowired private StudentQrTokenService studentQrTokenService;

    @Test
    void studentGatePassQrScan_validOutThenInAndDuplicateRejected() throws Exception {
        Long gateId = ensureActiveGateId();
        String studentToken = loginAndGetToken("student1", "Student123!");
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        OffsetDateTime departure = OffsetDateTime.now().plusMinutes(30);
        StudentGatePassRequest req = StudentGatePassRequest.builder()
                .studentName("Test Student")
                .studentPrn("STUDENT1")
                .studentMobile("9822012345")
                .studentDepartment("CE")
                .studentClass("BE")
                .studentDivision("1")
                .purpose("Library Research")
                .destination("City Library")
                .departureTime(departure)
                .expectedReturnTime(departure.plusHours(4))
                .build();

        long passId = objectMapper.readTree(mockMvc.perform(post("/api/v1/student-passes")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("data").get("id").asLong();

        String qrDataUrl = objectMapper.readTree(mockMvc.perform(put("/api/v1/student-passes/" + passId + "/approve")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(StudentGatePassApprovalRequest.builder()
                                .approved(true).notes("Approved").build())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("data").get("qrCodeDataUrl").asText();
        String qrPayload = decodeQrPngDataUrl(qrDataUrl);

        // 1. Verify returns preview without mutating DB
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(qrPayload))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passType").value("SGP"))
                .andExpect(jsonPath("$.data.currentStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.suggestedAction").value("OUT"))
                .andExpect(jsonPath("$.data.resultingStatus").value("ACTIVE"));
        assertEquals(PassStatus.APPROVED, studentGatePassRepository.findById(passId).orElseThrow().getStatus());

        // 2. Scan OUT -> APPROVED -> ACTIVE
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).action("OUT").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.direction").value("OUT"))
                .andExpect(jsonPath("$.data.previousStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.updatedStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.data.gateId").value(gateId));

        StudentGatePass afterOut = studentGatePassRepository.findById(passId).orElseThrow();
        assertEquals(PassStatus.ACTIVE, afterOut.getStatus());
        assertNotNull(afterOut.getGateExitAt());

        // Duplicate OUT rejected
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).action("OUT").build())))
                .andExpect(status().isConflict());

        // 3. Verify suggests IN -> Scan IN -> COMPLETED
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(qrPayload))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.suggestedAction").value("IN"))
                .andExpect(jsonPath("$.data.resultingStatus").value("COMPLETED"));

        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).action("IN").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.direction").value("IN"))
                .andExpect(jsonPath("$.data.updatedStatus").value("COMPLETED"));

        StudentGatePass afterIn = studentGatePassRepository.findById(passId).orElseThrow();
        assertEquals(PassStatus.COMPLETED, afterIn.getStatus());
        assertNotNull(afterIn.getGateEntryAt());

        // Post-completion verify & scan rejected
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(qrPayload))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).build())))
                .andExpect(status().isConflict());
    }

    @Test
    void hostelOutpassQrScan_validOutThenInPreservesWorkflow() throws Exception {
        Long gateId = ensureActiveGateId();
        String studentToken = loginAndGetToken("student1", "Student123!");
        String wardenToken = loginAndGetToken("warden1", "Warden123!");
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        OffsetDateTime departure = OffsetDateTime.now().plusHours(1);
        HostelOutpassRequest req = HostelOutpassRequest.builder()
                .studentName("Test Student")
                .studentPrn("STUDENT1")
                .studentMobile("9822012345")
                .studentHostel("Block B")
                .studentRoom("204")
                .reason("Family Visit")
                .destination("Pune")
                .departureTime(departure)
                .expectedReturnTime(departure.plusHours(8))
                .parentContact("9822054321")
                .build();

        long outpassId = objectMapper.readTree(mockMvc.perform(post("/api/v1/hostel-outpasses")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("data").get("id").asLong();

        String qrDataUrl = objectMapper.readTree(mockMvc.perform(put("/api/v1/hostel-outpasses/" + outpassId + "/approve")
                        .header("Authorization", "Bearer " + wardenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(HostelOutpassApprovalRequest.builder()
                                .approved(true).remarks("Allowed").build())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("data").get("qrCodeDataUrl").asText();
        String qrPayload = decodeQrPngDataUrl(qrDataUrl);

        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).action("OUT").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passType").value("HOP"))
                .andExpect(jsonPath("$.data.direction").value("OUT"))
                .andExpect(jsonPath("$.data.updatedStatus").value("EXITED"));

        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).action("IN").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.direction").value("IN"))
                .andExpect(jsonPath("$.data.updatedStatus").value("RETURNED"));

        HostelOutpass returned = hostelOutpassRepository.findById(outpassId).orElseThrow();
        assertEquals(OutpassStatus.RETURNED, returned.getStatus());
        assertNotNull(returned.getGateExitAt());
        assertNotNull(returned.getGateEntryAt());
    }

    @Test
    void facultyOutpassQrScan_inOnlyRecordsReturnRejectsOutAndPreventsDuplicates() throws Exception {
        Long gateId = ensureActiveGateId();
        String empNo = "FACSCAN01";
        if (!authorizedFacultyRepository.existsByEmpNo(empNo)) {
            authorizedFacultyRepository.save(AuthorizedFaculty.builder()
                    .empNo(empNo)
                    .fullName("Prof. Scanner Test")
                    .staffType("Teaching")
                    .department("IT")
                    .email("facscan01@pict.edu")
                    .build());
        }
        String facultyToken = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/faculty/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(FacultyRegisterRequest.builder()
                                .empNo(empNo)
                                .fullName("Prof. Scanner Test")
                                .email("facscan01@pict.edu")
                                .password("FacultyScan1!")
                                .phone("9876543299")
                                .build())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("data").get("accessToken").asText();
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api/v1/faculty-outpasses")
                        .header("Authorization", "Bearer " + facultyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(FacultyOutpassRequest.builder()
                                .reason("University Meeting").build())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("data");
        long outpassId = created.get("id").asLong();
        String qrPayload = decodeQrPngDataUrl(created.get("qrCodeDataUrl").asText());

        // 1. Verify always suggests IN only (never OUT)
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(qrPayload))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passType").value("FAC"))
                .andExpect(jsonPath("$.data.suggestedAction").value("IN"))
                .andExpect(jsonPath("$.data.actionLabel").value("Confirm Faculty Re-Entry (IN Only)"))
                .andExpect(jsonPath("$.data.resultingStatus").value("RETURNED_TO_CAMPUS"));

        // 2. Explicit OUT scan on Faculty QR must be rejected
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).action("OUT").build())))
                .andExpect(status().isBadRequest());
        assertEquals(FacultyOutpassStatus.OUTPASS_GENERATED, facultyOutpassRepository.findById(outpassId).orElseThrow().getStatus());

        // 3. Scan IN -> uses confirmFacultyReturn, records actualReturnTime, gate, guard, and RETURNED_TO_CAMPUS
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).action("IN").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passType").value("FAC"))
                .andExpect(jsonPath("$.data.direction").value("IN"))
                .andExpect(jsonPath("$.data.previousStatus").value("OUTPASS_GENERATED"))
                .andExpect(jsonPath("$.data.updatedStatus").value("RETURNED_TO_CAMPUS"))
                .andExpect(jsonPath("$.data.gateId").value(gateId));

        FacultyOutpass returned = facultyOutpassRepository.findById(outpassId).orElseThrow();
        assertEquals(FacultyOutpassStatus.RETURNED_TO_CAMPUS, returned.getStatus());
        assertNotNull(returned.getActualReturnTime());
        assertNotNull(returned.getConfirmedByGuard());
        assertNotNull(returned.getGate());
        assertEquals(gateId, returned.getGate().getId());

        // 4. Subsequent verify or scan after return must be rejected (duplicate prevention)
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(qrPayload))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(qrPayload).gateId(gateId).build())))
                .andExpect(status().isConflict());

        // 5. Faculty role cannot access guard scanner endpoints
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + facultyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(qrPayload))))
                .andExpect(status().isForbidden());
    }

    @Test
    void visitorQrScan_executesCheckoutConcurrentSafeAndPreservesPictPassCheckout() throws Exception {
        Long gateId = ensureActiveGateId();
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        // Create approved visitor for QR scan OUT
        VisitorCheckInRequest req = VisitorCheckInRequest.builder()
                .name("Vikram Mehta")
                .mobile("9823456810")
                .purpose("Seminar")
                .hostName("Dr. Kulkarni")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.CE)
                .gateId(gateId)
                .build();

        JsonNode checkedIn = objectMapper.readTree(mockMvc.perform(post("/api/v1/visitors/check-in")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("data");
        long visitorId = checkedIn.get("id").asLong();
        String qrPayload = decodeQrPngDataUrl(checkedIn.get("qrCodeDataUrl").asText());

        // Verify visitor -> suggestedAction = OUT (no second IN)
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(qrPayload))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passType").value("VIS"))
                .andExpect(jsonPath("$.data.suggestedAction").value("OUT"))
                .andExpect(jsonPath("$.data.resultingStatus").value("COMPLETED"));

        // Concurrent scan test: 2 simultaneous scans on same visitor QR -> strictly 1 succeeds, 1 rejected
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger okCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        String scanBody = objectMapper.writeValueAsString(QrScanRequest.builder()
                .qrPayload(qrPayload).gateId(gateId).action("OUT").build());

        List<Future<?>> futures = List.of(0, 1).stream().<Future<?>>map(i -> pool.submit(() -> {
            ready.countDown();
            try {
                start.await();
                int status = mockMvc.perform(post("/api/v1/gate/qr/scan")
                                .header("Authorization", "Bearer " + guardToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(scanBody))
                        .andReturn().getResponse().getStatus();
                if (status == 200) okCount.incrementAndGet();
                else failCount.incrementAndGet();
            } catch (Exception e) {
                failCount.incrementAndGet();
            }
        })).toList();

        ready.await();
        start.countDown();
        for (Future<?> f : futures) f.get();
        pool.shutdown();

        assertEquals(1, okCount.get(), "Exactly one concurrent QR scan must succeed");
        assertEquals(1, failCount.get(), "Second concurrent QR scan must be rejected");

        Visitor closed = visitorRepository.findById(visitorId).orElseThrow();
        assertEquals(PassStatus.COMPLETED, closed.getStatus());
        assertNotNull(closed.getTimeOut());
        assertNotNull(closed.getClosedAt());
        assertEquals("Guard001", closed.getClosedBy());

        // Existing manual PICT-PASS checkout workflow still works independently
        VisitorCheckInRequest manualReq = VisitorCheckInRequest.builder()
                .name("Meera Nair")
                .mobile("9823456811")
                .purpose("Interview")
                .hostName("Dr. Kulkarni")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.CE)
                .gateId(gateId)
                .build();
        JsonNode manualCreated = objectMapper.readTree(mockMvc.perform(post("/api/v1/visitors/check-in")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(manualReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("data");
        String manualPassNumber = manualCreated.get("passNumber").asText();

        mockMvc.perform(post("/api/v1/visitors/check-out")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(VisitorCheckOutRequest.builder()
                                .passCode(manualPassNumber).notes("Manual PICT-PASS check").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void securityValidations_rejectInvalidSignatureExpiredUnknownWrongStatusGateAndUnauthorized() throws Exception {
        Long gateId = ensureActiveGateId();
        String guardToken = loginAndGetToken("Guard001", "Guard123!");
        String studentToken = loginAndGetToken("student1", "Student123!");

        String validRandomToken = studentQrTokenService.generateOpaqueToken();
        String expiredPayload = studentQrTokenService.buildSignedPayload(
                StudentQrTokenService.TYPE_STUDENT_GATE_PASS,
                validRandomToken,
                OffsetDateTime.now().minusMinutes(5)
        );
        String invalidSigPayload = "CAQR1.SGP." + validRandomToken + "." + OffsetDateTime.now().plusHours(2).toEpochSecond() + ".TAMPEREDSIG1234";
        String unknownTokenPayload = studentQrTokenService.buildSignedPayload(
                StudentQrTokenService.TYPE_STUDENT_GATE_PASS,
                validRandomToken,
                OffsetDateTime.now().plusHours(2)
        );

        // Unauthenticated rejected
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(unknownTokenPayload))))
                .andExpect(status().isUnauthorized());

        // Student non-guard rejected
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(unknownTokenPayload).gateId(gateId).build())))
                .andExpect(status().isForbidden());

        // Invalid signature rejected
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(invalidSigPayload))))
                .andExpect(status().isBadRequest());

        // Expired QR rejected
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(expiredPayload))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(expiredPayload).gateId(gateId).build())))
                .andExpect(status().isBadRequest());

        // Unknown DB token rejected
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(unknownTokenPayload))))
                .andExpect(status().isNotFound());

        // Wrong / non-existent gate ID & inactive gate rejected
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(unknownTokenPayload).gateId(999999L).build())))
                .andExpect(status().isNotFound());

        Gate inactiveGate = gateRepository.save(Gate.builder().name("Closed Side Gate").active(false).build());
        mockMvc.perform(post("/api/v1/gate/qr/scan")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QrScanRequest.builder()
                                .qrPayload(unknownTokenPayload).gateId(inactiveGate.getId()).build())))
                .andExpect(status().isBadRequest());

        // Wrong status (PENDING pass even if qrToken present) rejected
        String pendingToken = studentQrTokenService.generateOpaqueToken();
        Visitor pendingVisitor = visitorRepository.save(Visitor.builder()
                .name("Pending Check")
                .mobile("9823456819")
                .purpose("Pending Test")
                .hostName("Dr. Kulkarni")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.CE)
                .gate(gateRepository.findById(gateId).orElseThrow())
                .idProofType("Digital Pass")
                .idProofNumber("VT-999111")
                .timeIn(OffsetDateTime.now())
                .status(PassStatus.PENDING)
                .qrToken(pendingToken)
                .createdBy(visitorRepository.findAll().get(0).getCreatedBy())
                .build());
        String pendingPayload = studentQrTokenService.buildSignedPayload(
                StudentQrTokenService.TYPE_VISITOR,
                pendingVisitor.getQrToken(),
                OffsetDateTime.now().plusHours(4)
        );
        mockMvc.perform(post("/api/v1/gate/qr/verify")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QrVerifyRequest(pendingPayload))))
                .andExpect(status().isBadRequest());
    }

    private Long ensureActiveGateId() {
        return gateRepository.findAll().stream()
                .filter(g -> Boolean.TRUE.equals(g.getActive()))
                .findFirst()
                .map(Gate::getId)
                .orElseGet(() -> gateRepository.save(Gate.builder().name("Main Gate").active(true).build()).getId());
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

    private String decodeQrPngDataUrl(String dataUrl) throws Exception {
        String base64 = dataUrl.substring("data:image/png;base64,".length());
        byte[] bytes = Base64.getDecoder().decode(base64);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        Result result = new MultiFormatReader().decode(bitmap);
        return result.getText();
    }
}
