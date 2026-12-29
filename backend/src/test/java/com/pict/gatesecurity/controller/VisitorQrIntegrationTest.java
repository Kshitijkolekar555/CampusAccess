package com.pict.gatesecurity.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.pict.gatesecurity.dto.auth.LoginRequest;
import com.pict.gatesecurity.dto.visitor.VisitorCheckInRequest;
import com.pict.gatesecurity.dto.visitor.VisitorCheckOutRequest;
import com.pict.gatesecurity.entity.Gate;
import com.pict.gatesecurity.entity.Visitor;
import com.pict.gatesecurity.entity.enums.HostDepartment;
import com.pict.gatesecurity.entity.enums.HostType;
import com.pict.gatesecurity.entity.enums.PassStatus;
import com.pict.gatesecurity.repository.GateRepository;
import com.pict.gatesecurity.repository.VisitorRepository;
import com.pict.gatesecurity.util.StudentQrTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import jakarta.servlet.http.Cookie;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class VisitorQrIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private GateRepository gateRepository;
    @Autowired private VisitorRepository visitorRepository;
    @Autowired private StudentQrTokenService studentQrTokenService;

    @Test
    void visitorTokenApprovalStableQrNoPiiAndPictPassCheckoutWorkflow() throws Exception {
        Long gateId = ensureGateId();
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        String mobile = "9823456789";
        VisitorCheckInRequest req = VisitorCheckInRequest.builder()
                .name("Suresh Deshmukh")
                .mobile(mobile)
                .purpose("Parent Meeting")
                .hostName("Dr. Kulkarni")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.CE)
                .gateId(gateId)
                .build();

        // 1. Unauthenticated visitor token request -> PENDING, no QR yet, passNumber preserved
        MvcResult requestRes = mockMvc.perform(post("/api/v1/visitors/request-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();

        JsonNode pendingData = objectMapper.readTree(requestRes.getResponse().getContentAsString()).get("data");
        long visitorId = pendingData.get("id").asLong();
        String passNumber = pendingData.get("passNumber").asText();
        assertTrue(passNumber.startsWith("PICT-PASS-"));
        assertTrue(pendingData.path("qrCodeDataUrl").isNull());
        assertFalse(pendingData.has("qrToken"));
        String portalAccessToken = pendingData.get("portalAccessToken").asText();
        assertNotNull(portalAccessToken);
        assertTrue(portalAccessToken.length() >= 32);
        Cookie visitorCookie = requestRes.getResponse().getCookie("ca_visitor_pass");
        assertNotNull(visitorCookie);
        assertTrue(visitorCookie.isHttpOnly());
        assertEquals(portalAccessToken, visitorCookie.getValue());

        Visitor dbPending = visitorRepository.findById(visitorId).orElseThrow();
        assertEquals(PassStatus.PENDING, dbPending.getStatus());
        assertNull(dbPending.getQrToken());
        assertNotNull(dbPending.getPortalTokenHash());
        assertNotEquals(portalAccessToken, dbPending.getPortalTokenHash(), "Only SHA-256 hash should be persisted");

        // 2. Unauthorized user must NOT be able to fetch /visitors/{id} or /visitors/my-pass without valid token
        mockMvc.perform(get("/api/v1/visitors/" + visitorId))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/v1/visitors/my-pass"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/visitors/my-pass")
                        .header("X-Visitor-Token", "invalid-forged-token"))
                .andExpect(status().isUnauthorized());

        // 2b. Visitor holding valid cookie/token can retrieve PENDING status without QR
        mockMvc.perform(get("/api/v1/visitors/my-pass")
                        .cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(visitorId))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andExpect(jsonPath("$.data.qrCodeDataUrl").isEmpty())
                .andExpect(jsonPath("$.data.portalAccessToken").isEmpty());

        // 3. Guard approves token -> APPROVED, persists unique qrToken & qrIssuedAt, emits CAQR1.VIS PNG
        MvcResult approveRes = mockMvc.perform(put("/api/v1/visitors/" + visitorId + "/approve")
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();

        JsonNode approvedData = objectMapper.readTree(approveRes.getResponse().getContentAsString()).get("data");
        String approvedQr = approvedData.get("qrCodeDataUrl").asText();
        assertTrue(approvedQr.startsWith("data:image/png;base64,"));
        assertFalse(approvedData.path("qrIssuedAt").isNull());
        assertFalse(approvedData.has("qrToken"), "API response must not expose internal qrToken");

        Visitor dbApproved = visitorRepository.findById(visitorId).orElseThrow();
        assertEquals(PassStatus.APPROVED, dbApproved.getStatus());
        assertNotNull(dbApproved.getQrToken());
        assertNotNull(dbApproved.getQrIssuedAt());

        // 4. Decode PNG and confirm CAQR1.VIS signed payload with ZERO PII or DB ID
        String decoded = decodeQrPngDataUrl(approvedQr);
        assertFalse(decoded.startsWith("PICT-VISITOR:"), "Legacy insecure payload must never be emitted");
        assertFalse(decoded.contains("Suresh"));
        assertFalse(decoded.contains("Deshmukh"));
        assertFalse(decoded.contains(mobile));
        assertFalse(decoded.contains(passNumber));
        String[] parts = decoded.split("\\.");
        assertEquals(5, parts.length);
        assertEquals(StudentQrTokenService.PAYLOAD_VERSION, parts[0]);
        assertEquals(StudentQrTokenService.TYPE_VISITOR, parts[1]);
        assertEquals(dbApproved.getQrToken(), parts[2]);
        assertNotEquals(String.valueOf(visitorId), parts[2]);

        Optional<StudentQrTokenService.ParsedQrPayload> parsed = studentQrTokenService.parseAndVerify(decoded);
        assertTrue(parsed.isPresent());
        assertEquals(StudentQrTokenService.TYPE_VISITOR, parsed.get().passType());
        assertEquals(dbApproved.getQrToken(), parsed.get().qrToken());

        // 5. Repeated GET reads return the exact same QR
        MvcResult get1 = mockMvc.perform(get("/api/v1/visitors/" + visitorId)
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();
        String get1Qr = objectMapper.readTree(get1.getResponse().getContentAsString()).get("data").get("qrCodeDataUrl").asText();
        assertEquals(approvedQr, get1Qr);

        // 5b. Same visitor retrieves their APPROVED pass & signed QR via HttpOnly cookie and X-Visitor-Token
        MvcResult myPassCookieRes = mockMvc.perform(get("/api/v1/visitors/my-pass")
                        .cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(visitorId))
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();
        String myPassQr = objectMapper.readTree(myPassCookieRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText();
        assertEquals(approvedQr, myPassQr);

        mockMvc.perform(get("/api/v1/visitors/my-pass")
                        .header("X-Visitor-Token", portalAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qrCodeDataUrl").value(approvedQr));

        // 5c. Register another visitor (register-with-photo) -> cross-visitor isolation holds
        VisitorCheckInRequest otherReq = VisitorCheckInRequest.builder()
                .name("Second Visitor")
                .mobile("9823456788")
                .purpose("Admission Inquiry")
                .hostName("Dr. Rao")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.IT)
                .gateId(gateId)
                .build();
        MockMultipartFile dataPart = new MockMultipartFile(
                "data",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                objectMapper.writeValueAsBytes(otherReq)
        );
        MvcResult otherRes = mockMvc.perform(multipart("/api/v1/visitors/register-with-photo")
                        .file(dataPart))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();
        JsonNode otherData = objectMapper.readTree(otherRes.getResponse().getContentAsString()).get("data");
        long otherVisitorId = otherData.get("id").asLong();
        String otherPortalToken = otherData.get("portalAccessToken").asText();
        assertNotEquals(portalAccessToken, otherPortalToken);

        // Second visitor's token retrieves only Second Visitor (pending, no QR), never Suresh's approved QR
        mockMvc.perform(get("/api/v1/visitors/my-pass")
                        .header("X-Visitor-Token", otherPortalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(otherVisitorId))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.qrEligible").value(false));

        // 6. Manual checkout using PICT-PASS-<code> still works & disables QR everywhere
        VisitorCheckOutRequest checkoutReq = VisitorCheckOutRequest.builder()
                .passCode(passNumber)
                .notes("Manual PICT-PASS checkout test")
                .build();
        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/visitors/check-out")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkoutReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();

        JsonNode completedData = objectMapper.readTree(checkoutRes.getResponse().getContentAsString()).get("data");
        assertTrue(completedData.path("qrCodeDataUrl").isNull());
        assertTrue(completedData.path("qrIssuedAt").isNull());
        assertFalse(completedData.path("timeOut").isNull());

        MvcResult getAfterCheckout = mockMvc.perform(get("/api/v1/visitors/" + visitorId)
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();
        assertTrue(objectMapper.readTree(getAfterCheckout.getResponse().getContentAsString())
                .get("data").path("qrCodeDataUrl").isNull());

        // Visitor portal reflects checkout status & disabled QR
        mockMvc.perform(get("/api/v1/visitors/my-pass")
                        .cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andExpect(jsonPath("$.data.qrCodeDataUrl").isEmpty());

        // Clear session endpoint expires the HttpOnly cookie
        MvcResult clearRes = mockMvc.perform(post("/api/v1/visitors/my-pass/clear"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cleared = clearRes.getResponse().getCookie("ca_visitor_pass");
        assertNotNull(cleared);
        assertEquals(0, cleared.getMaxAge());
    }

    @Test
    void directCheckInShouldIssueQrAndRejectShouldClearQr() throws Exception {
        Long gateId = ensureGateId();
        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        // Direct guard check-in
        VisitorCheckInRequest checkInReq = VisitorCheckInRequest.builder()
                .name("Anita Verma")
                .mobile("9823456790")
                .purpose("Vendor Delivery")
                .hostName("Mr. Patil")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.IT)
                .gateId(gateId)
                .build();

        MvcResult checkInRes = mockMvc.perform(post("/api/v1/visitors/check-in")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkInReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();

        JsonNode checkInData = objectMapper.readTree(checkInRes.getResponse().getContentAsString()).get("data");
        long directVisitorId = checkInData.get("id").asLong();
        String directQr = checkInData.get("qrCodeDataUrl").asText();
        assertTrue(directQr.startsWith("data:image/png;base64,"));

        Visitor dbDirect = visitorRepository.findById(directVisitorId).orElseThrow();
        assertNotNull(dbDirect.getQrToken());
        assertNotNull(dbDirect.getQrIssuedAt());

        String directPayload = decodeQrPngDataUrl(directQr);
        assertFalse(directPayload.contains("Anita"));
        assertFalse(directPayload.contains("9823456790"));
        assertTrue(studentQrTokenService.parseAndVerify(directPayload).isPresent());

        // Check out Anita cleanly so no leftover state affects other tests
        mockMvc.perform(post("/api/v1/visitors/check-out")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visitorId\":" + directVisitorId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qrEligible").value(false));

        // Reject token flow -> must not issue QR
        VisitorCheckInRequest rejectReq = VisitorCheckInRequest.builder()
                .name("Rejected Guest")
                .mobile("9823456791")
                .purpose("Unscheduled Visit")
                .hostName("Dr. Kulkarni")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.IT)
                .gateId(gateId)
                .build();

        MvcResult pendingRes = mockMvc.perform(post("/api/v1/visitors/request-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long rejectedId = objectMapper.readTree(pendingRes.getResponse().getContentAsString())
                .get("data").get("id").asLong();

        MvcResult rejectRes = mockMvc.perform(put("/api/v1/visitors/" + rejectedId + "/reject")
                        .header("Authorization", "Bearer " + guardToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();

        assertTrue(objectMapper.readTree(rejectRes.getResponse().getContentAsString())
                .get("data").path("qrCodeDataUrl").isNull());
        Visitor dbRejected = visitorRepository.findById(rejectedId).orElseThrow();
        assertNull(dbRejected.getQrToken());
        assertNull(dbRejected.getQrIssuedAt());
    }

    private Long ensureGateId() {
        return gateRepository.findAll().stream()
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
