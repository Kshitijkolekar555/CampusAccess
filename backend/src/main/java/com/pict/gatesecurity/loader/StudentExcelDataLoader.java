package com.pict.gatesecurity.loader;

import com.pict.gatesecurity.entity.AuthorizedStudent;
import com.pict.gatesecurity.entity.StudentProfile;
import com.pict.gatesecurity.entity.User;
import com.pict.gatesecurity.entity.enums.UserRole;
import com.pict.gatesecurity.repository.AuthorizedStudentRepository;
import com.pict.gatesecurity.repository.RefreshTokenRepository;
import com.pict.gatesecurity.repository.StudentProfileRepository;
import com.pict.gatesecurity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads the authoritative 2026-27 PICT FE to PhD student roster from
 * "All On-roll  FE to Phd Students list 2026-27.xlsx", syncs authorized_students,
 * and retires any stale/legacy TE E&TCE student logins not in the current roster.
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "app.student-loader.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class StudentExcelDataLoader implements CommandLineRunner {

    private static final String EXCEL_FILENAME = "All On-roll  FE to Phd Students list 2026-27.xlsx";

    private final AuthorizedStudentRepository authorizedStudentRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Override
    @Transactional
    public void run(String... args) {
        try {
            File excelFile = resolveExcelFile();
            if (excelFile == null || !excelFile.exists()) {
                log.warn("Student data loader: '{}' not found, skipping 2026-27 student sync.", EXCEL_FILENAME);
                return;
            }

            log.info("Student data loader: Reading 2026-27 FE-to-PhD student dataset from {}", excelFile.getAbsolutePath());
            List<StudentRow> students = parseExcel(excelFile);
            if (students.isEmpty()) {
                log.warn("Student data loader: No active on-roll student rows found in Excel file.");
                return;
            }

            Map<String, StudentRow> onRollById = new LinkedHashMap<>();
            for (StudentRow row : students) {
                if (row.enrollment == null || row.enrollment.isBlank()) {
                    continue;
                }
                // Exclude admission-cancelled rows from campus portal access
                if (row.className != null && row.className.toLowerCase(Locale.ROOT).contains("cancelled")) {
                    continue;
                }
                String cleanId = row.enrollment.trim().toUpperCase(Locale.ROOT);
                onRollById.put(cleanId, row);
            }

            // 1. Load existing authorized_students and remove stale TE E&TCE / off-roll entries
            List<AuthorizedStudent> existingList = authorizedStudentRepository.findAll();
            Map<String, AuthorizedStudent> existingById = new HashMap<>(existingList.size());
            List<AuthorizedStudent> staleRecords = new ArrayList<>();
            for (AuthorizedStudent existing : existingList) {
                String key = existing.getStudentId() != null ? existing.getStudentId().trim().toUpperCase(Locale.ROOT) : "";
                if (!onRollById.containsKey(key)) {
                    staleRecords.add(existing);
                } else {
                    existingById.put(key, existing);
                }
            }
            if (!staleRecords.isEmpty()) {
                authorizedStudentRepository.deleteAllInBatch(staleRecords);
                authorizedStudentRepository.flush();
                log.info("Student data loader: Removed {} legacy/off-roll entries from authorized_students.", staleRecords.size());
            }

            // 2. Batch upsert all 2026-27 on-roll students
            List<AuthorizedStudent> toSave = new ArrayList<>(onRollById.size());
            int addedCount = 0;
            int updatedCount = 0;
            for (Map.Entry<String, StudentRow> entry : onRollById.entrySet()) {
                String cleanId = entry.getKey();
                StudentRow row = entry.getValue();

                String rollNo = trimToNull(row.rollNo);
                String name = trimToNull(row.name) != null ? row.name.trim() : "Student " + cleanId;
                String branch = trimToNull(row.branch) != null ? row.branch.trim() : "General";
                String className = trimToNull(row.className);
                String academicYear = deriveAcademicYear(className);
                String division = deriveDivisionCode(className, academicYear);
                String mobile = trimToNull(row.mobile);
                String email = trimToNull(row.email) != null
                        ? row.email.trim().toLowerCase(Locale.ROOT)
                        : cleanId.toLowerCase(Locale.ROOT) + "@pict.edu";

                AuthorizedStudent record = existingById.get(cleanId);
                if (record == null) {
                    record = AuthorizedStudent.builder().studentId(cleanId).build();
                    addedCount++;
                } else {
                    updatedCount++;
                }
                record.setEnrollmentNo(cleanId);
                record.setPrn(cleanId);
                record.setRollNumber(rollNo);
                record.setFullName(name);
                record.setDepartment(branch);
                record.setAcademicYear(academicYear);
                record.setClassName(className);
                record.setDivision(division);
                record.setMobile(mobile);
                record.setEmail(email);
                toSave.add(record);
            }

            final int batchSize = 500;
            for (int start = 0; start < toSave.size(); start += batchSize) {
                int end = Math.min(start + batchSize, toSave.size());
                authorizedStudentRepository.saveAll(toSave.subList(start, end));
            }
            authorizedStudentRepository.flush();

            // 3. Synchronize existing active STUDENT users & retire any legacy/non-on-roll logins
            int retiredUsers = 0;
            int syncedProfiles = 0;
            List<User> studentUsers = userRepository.findByRoleIn(List.of(UserRole.STUDENT));
            for (User u : studentUsers) {
                String uname = u.getUsername() != null ? u.getUsername().trim().toUpperCase(Locale.ROOT) : "";
                if (uname.startsWith("LEGACY_STUDENT_")) {
                    continue;
                }
                StudentRow currentRow = onRollById.get(uname);
                if (currentRow == null) {
                    refreshTokenRepository.deleteByUserId(u.getId());
                    u.setActive(false);
                    u.setPasswordHash("$2a$12$DisabledLegacyStudentAccount0000000000000000000000");
                    u.setUsername("legacy_student_" + u.getId() + "_" + uname.substring(0, Math.min(uname.length(), 25)));
                    if (u.getEmail() != null) {
                        u.setEmail("legacy_" + u.getId() + "_" + u.getEmail());
                    }
                    userRepository.save(u);
                    studentProfileRepository.findByUserId(u.getId()).ifPresent(sp -> {
                        sp.setActive(false);
                        sp.setPrn("LEG_" + sp.getId() + "_" + sp.getPrn().substring(0, Math.min(sp.getPrn().length(), 20)));
                        studentProfileRepository.save(sp);
                    });
                    retiredUsers++;
                } else {
                    String className = trimToNull(currentRow.className);
                    String academicYear = deriveAcademicYear(className);
                    String division = deriveDivisionCode(className, academicYear);
                    String branch = trimToNull(currentRow.branch) != null ? currentRow.branch.trim() : "General";
                    studentProfileRepository.findByUserId(u.getId()).ifPresent(sp -> {
                        sp.setPrn(uname);
                        sp.setRollNumber(trimToNull(currentRow.rollNo));
                        sp.setDepartment(branch);
                        sp.setAcademicYear(academicYear);
                        sp.setDivision(division);
                        studentProfileRepository.save(sp);
                    });
                    syncedProfiles++;
                }
            }

            log.info("Student data loader finished (2026-27 FE-PhD): {} added, {} updated, {} retired legacy logins, {} profiles synced.",
                    addedCount, updatedCount, retiredUsers, syncedProfiles);

        } catch (Exception ex) {
            log.error("Failed to load 2026-27 student Excel data: {}", ex.getMessage(), ex);
        }
    }

    private File resolveExcelFile() {
        String[] possiblePaths = {
                EXCEL_FILENAME,
                "../" + EXCEL_FILENAME,
                "../../" + EXCEL_FILENAME,
                "src/main/resources/data/" + EXCEL_FILENAME
        };
        for (String p : possiblePaths) {
            File f = new File(p);
            if (f.exists() && f.isFile()) {
                return f;
            }
        }
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("data/" + EXCEL_FILENAME)) {
            if (is != null) {
                File tmp = File.createTempFile("pict_students_2026_27_", ".xlsx");
                tmp.deleteOnExit();
                Files.copy(is, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                return tmp;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private List<StudentRow> parseExcel(File file) throws Exception {
        List<StudentRow> result = new ArrayList<>();
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        dbf.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");

        try (ZipFile zip = new ZipFile(file)) {
            List<String> sharedStrings = new ArrayList<>();
            ZipEntry sstEntry = zip.getEntry("xl/sharedStrings.xml");
            if (sstEntry != null) {
                try (InputStream is = zip.getInputStream(sstEntry)) {
                    DocumentBuilder db = dbf.newDocumentBuilder();
                    Document doc = db.parse(is);
                    NodeList siList = doc.getElementsByTagName("si");
                    for (int i = 0; i < siList.getLength(); i++) {
                        Element si = (Element) siList.item(i);
                        NodeList tList = si.getElementsByTagName("t");
                        StringBuilder sb = new StringBuilder();
                        for (int t = 0; t < tList.getLength(); t++) {
                            sb.append(tList.item(t).getTextContent());
                        }
                        sharedStrings.add(sb.toString());
                    }
                }
            }

            ZipEntry sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml");
            if (sheetEntry != null) {
                try (InputStream is = zip.getInputStream(sheetEntry)) {
                    DocumentBuilder db = dbf.newDocumentBuilder();
                    Document doc = db.parse(is);
                    NodeList rowList = doc.getElementsByTagName("row");

                    for (int i = 1; i < rowList.getLength(); i++) {
                        Element rowElem = (Element) rowList.item(i);
                        NodeList cList = rowElem.getElementsByTagName("c");
                        Map<String, String> cellMap = new HashMap<>();

                        for (int c = 0; c < cList.getLength(); c++) {
                            Element cElem = (Element) cList.item(c);
                            String cellRef = cElem.getAttribute("r");
                            String colLetter = cellRef.replaceAll("[0-9]", "");
                            String type = cElem.getAttribute("t");

                            String val = null;
                            NodeList vList = cElem.getElementsByTagName("v");
                            if (vList.getLength() > 0) {
                                String raw = vList.item(0).getTextContent();
                                if ("s".equals(type) && !raw.isBlank()) {
                                    int idx = Integer.parseInt(raw);
                                    if (idx >= 0 && idx < sharedStrings.size()) {
                                        val = sharedStrings.get(idx);
                                    }
                                } else {
                                    val = raw;
                                }
                            } else if ("inlineStr".equals(type)) {
                                val = cElem.getTextContent();
                            }
                            cellMap.put(colLetter, val);
                        }

                        // Column mappings from All On-roll  FE to Phd Students list 2026-27.xlsx:
                        // A: Enrollment No.
                        // B: Roll No 2026-27
                        // C: Name
                        // D: Branch
                        // E: CLASS
                        // F: Mobile No
                        // G: Email ID
                        String enrollment = cellMap.get("A");
                        if (enrollment != null && !enrollment.isBlank() && !enrollment.equalsIgnoreCase("Enrollment No.")) {
                            StudentRow student = new StudentRow();
                            student.enrollment = enrollment.trim();
                            student.rollNo = cellMap.get("B");
                            student.name = cellMap.get("C");
                            student.branch = cellMap.get("D");
                            student.className = cellMap.get("E");
                            student.mobile = cellMap.get("F");
                            student.email = cellMap.get("G");
                            result.add(student);
                        }
                    }
                }
            }
        }
        return result;
    }

    private String deriveAcademicYear(String className) {
        if (className == null || className.isBlank()) {
            return "FE";
        }
        String norm = className.trim().toUpperCase(Locale.ROOT);
        if (norm.contains("PHD")) return "PhD";
        if (norm.contains("M.TECH") || norm.contains("M TECH")) {
            return norm.startsWith("S") ? "SY-MTech" : "FY-MTech";
        }
        if (norm.startsWith("F Y.") || norm.startsWith("FY") || norm.startsWith("FE")) return "FE";
        if (norm.startsWith("S.Y.") || norm.startsWith("SY") || norm.startsWith("SE") || norm.equals("DSE")) return "SE";
        if (norm.startsWith("T.Y.") || norm.startsWith("TY") || norm.startsWith("TE")) return "TE";
        if (norm.startsWith("B.E") || norm.equals("BE")) return "BE";
        return className.trim().substring(0, Math.min(className.trim().length(), 10));
    }

    private String deriveDivisionCode(String className, String academicYear) {
        if (className == null || className.isBlank()) {
            return academicYear;
        }
        String norm = className.trim().toUpperCase(Locale.ROOT);
        if (norm.contains("TRANSFER")) return "SE-TR";
        if (norm.contains("DSE") && norm.contains("T.Y")) return "TE-DSE";
        if (norm.equals("DSE")) return "DSE";
        if (norm.contains("M.TECH") || norm.contains("M TECH")) return "MTech";
        return academicYear;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }

    private static class StudentRow {
        String enrollment;
        String rollNo;
        String name;
        String branch;
        String className;
        String mobile;
        String email;
    }
}
