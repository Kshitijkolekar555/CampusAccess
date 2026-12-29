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
import com.pict.gatesecurity.entity.AuthorizedFaculty;
import com.pict.gatesecurity.entity.FacultyOutpass;
import com.pict.gatesecurity.entity.enums.FacultyOutpassStatus;
import com.pict.gatesecurity.repository.AuthorizedFacultyRepository;
import com.pict.gatesecurity.repository.FacultyOutpassRepository;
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
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class FacultyOutpassQrIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AuthorizedFacultyRepository authorizedFacultyRepository;
    @Autowired private FacultyOutpassRepository facultyOutpassRepository;
    @Autowired private StudentQrTokenService studentQrTokenService;

    @Test
    void facultyOutpassQrLifecycle_shouldPersistVerifyNoPiiAndDisableOnReturn() throws Exception {
        String empNo = "FACQR901";
        if (!authorizedFacultyRepository.existsByEmpNo(empNo)) {
            authorizedFacultyRepository.save(AuthorizedFaculty.builder()
                    .empNo(empNo)
                    .fullName("Prof. Faculty QR Test")
                    .staffType("Teaching")
                    .department("CE")
                    .email("facqr901@pict.edu")
                    .build());
        }

        FacultyRegisterRequest regReq = FacultyRegisterRequest.builder()
                .empNo(empNo)
                .fullName("Prof. Faculty QR Test")
                .email("facqr901@pict.edu")
                .password("FacultyQr123!")
                .phone("9876543211")
                .build();

        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/faculty/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String facultyToken = objectMapper.readTree(regRes.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        String guardToken = loginAndGetToken("Guard001", "Guard123!");

        // 1. Generate Faculty Outpass -> immediately OUTPASS_GENERATED & QR eligible
        FacultyOutpassRequest outpassReq = FacultyOutpassRequest.builder()
                .reason("Official College Duty")
                .explanation("Bank visit")
                .build();

        MvcResult createRes = mockMvc.perform(post("/api/v1/faculty-outpasses")
                        .header("Authorization", "Bearer " + facultyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(outpassReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("OUTPASS_GENERATED"))
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();

        JsonNode createdData = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("data");
        long outpassId = createdData.get("id").asLong();
        String createdQr = createdData.get("qrCodeDataUrl").asText();
        assertTrue(createdQr.startsWith("data:image/png;base64,"));
        assertNotNull(createdData.get("qrIssuedAt").asText());
        assertFalse(createdData.has("qrToken"), "API response must not expose internal qrToken");

        // 2. Verify qrToken & qrIssuedAt persisted in database
        FacultyOutpass persisted = facultyOutpassRepository.findById(outpassId).orElseThrow();
        assertNotNull(persisted.getQrToken());
        assertNotNull(persisted.getQrIssuedAt());
        assertEquals(FacultyOutpassStatus.OUTPASS_GENERATED, persisted.getStatus());

        // 3. Decode actual PNG QR image and verify CAQR1.FAC payload has zero PII / DB IDs
        String decodedPayload = decodeQrPngDataUrl(createdQr);
        assertFalse(decodedPayload.contains(empNo));
        assertFalse(decodedPayload.contains("Faculty QR Test"));
        assertFalse(decodedPayload.contains("9876543211"));
        assertFalse(decodedPayload.contains(persisted.getPassNumber()));

        Optional<StudentQrTokenService.ParsedQrPayload> parsed = studentQrTokenService.parseAndVerify(decodedPayload);
        assertTrue(parsed.isPresent());
        assertEquals(StudentQrTokenService.TYPE_FACULTY_OUTPASS, parsed.get().passType());
        assertEquals(persisted.getQrToken(), parsed.get().qrToken());

        // 4. Stability across repeated API reads (/my-active and /my-history)
        MvcResult activeRes = mockMvc.perform(get("/api/v1/faculty-outpasses/my-active")
                        .header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qrEligible").value(true))
                .andReturn();
        String activeQr = objectMapper.readTree(activeRes.getResponse().getContentAsString())
                .get("data").get("qrCodeDataUrl").asText();
        assertEquals(createdQr, activeQr);

        MvcResult historyRes = mockMvc.perform(get("/api/v1/faculty-outpasses/my-history")
                        .header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isOk())
                .andReturn();
        String historyQr = objectMapper.readTree(historyRes.getResponse().getContentAsString())
                .get("data").get(0).get("qrCodeDataUrl").asText();
        assertEquals(createdQr, historyQr);

        // 5. Confirm faculty return -> RETURNED_TO_CAMPUS disables QR
        MvcResult returnRes = mockMvc.perform(put("/api/v1/faculty-outpasses/" + outpassId + "/confirm-return")
                        .header("Authorization", "Bearer " + guardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guardNotes\":\"Returned\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED_TO_CAMPUS"))
                .andExpect(jsonPath("$.data.qrEligible").value(false))
                .andReturn();

        JsonNode returnedData = objectMapper.readTree(returnRes.getResponse().getContentAsString()).get("data");
        assertTrue(returnedData.path("qrCodeDataUrl").isNull());
        assertTrue(returnedData.path("qrIssuedAt").isNull());

        // History read after return also has qrEligible=false and qrCodeDataUrl=null
        MvcResult historyAfterRes = mockMvc.perform(get("/api/v1/faculty-outpasses/my-history")
                        .header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode historyAfterItem = objectMapper.readTree(historyAfterRes.getResponse().getContentAsString())
                .get("data").get(0);
        assertFalse(historyAfterItem.get("qrEligible").asBoolean());
        assertTrue(historyAfterItem.path("qrCodeDataUrl").isNull());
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
