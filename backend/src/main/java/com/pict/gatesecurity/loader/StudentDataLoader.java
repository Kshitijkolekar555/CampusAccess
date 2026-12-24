package com.pict.gatesecurity.loader;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pict.gatesecurity.entity.AuthorizedStudent;
import com.pict.gatesecurity.repository.AuthorizedStudentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.util.*;

@Component
@Order(10)
@RequiredArgsConstructor
@Slf4j
public class StudentDataLoader implements CommandLineRunner {

    private final AuthorizedStudentRepository authorizedStudentRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void run(String... args) {
        try {
            InputStream is = getClass().getClassLoader().getResourceAsStream("data/authorized_students.json");
            if (is == null) {
                log.info("StudentDataLoader: data/authorized_students.json not found on classpath.");
                return;
            }

            List<Map<String, String>> records = objectMapper.readValue(is, new TypeReference<>() {});
            Map<String, AuthorizedStudent> existingById = new HashMap<>();
            for (AuthorizedStudent existing : authorizedStudentRepository.findAll()) {
                if (existing.getStudentId() != null) {
                    existingById.put(existing.getStudentId().trim().toUpperCase(), existing);
                }
            }

            List<AuthorizedStudent> toSave = new ArrayList<>();
            int addedCount = 0;
            int updatedCount = 0;
            int unchangedCount = 0;

            for (Map<String, String> r : records) {
                String cleanStudentId = cleanUpper(r, "studentId");
                if (cleanStudentId == null) {
                    continue;
                }

                String enrollmentNo = Optional.ofNullable(cleanUpper(r, "enrollmentNo")).orElse(cleanStudentId);
                String prn = Optional.ofNullable(cleanUpper(r, "prn")).orElse(cleanStudentId);
                String rollNumber = cleanOrNull(r, "rollNumber");
                String fullName = Optional.ofNullable(cleanOrNull(r, "fullName")).orElse("");
                String gender = cleanOrNull(r, "gender");
                String department = Optional.ofNullable(cleanOrNull(r, "department")).orElse("General");
                String academicYear = Optional.ofNullable(cleanOrNull(r, "academicYear")).orElse("FE");
                String className = cleanOrNull(r, "className");
                String division = cleanOrNull(r, "division");
                String mobile = cleanOrNull(r, "mobile");
                String email = Optional.ofNullable(cleanOrNull(r, "email"))
                        .map(String::toLowerCase)
                        .orElse(cleanStudentId.toLowerCase() + "@pict.edu");

                AuthorizedStudent existing = existingById.get(cleanStudentId);
                if (existing == null) {
                    AuthorizedStudent created = AuthorizedStudent.builder()
                            .studentId(cleanStudentId)
                            .enrollmentNo(enrollmentNo)
                            .prn(prn)
                            .rollNumber(rollNumber)
                            .fullName(fullName)
                            .gender(gender)
                            .department(department)
                            .academicYear(academicYear)
                            .className(className)
                            .division(division)
                            .mobile(mobile)
                            .email(email)
                            .build();
                    existingById.put(cleanStudentId, created);
                    toSave.add(created);
                    addedCount++;
                } else if (applyChangesIfNeeded(existing, enrollmentNo, prn, rollNumber, fullName,
                        gender, department, academicYear, className, division, mobile, email)) {
                    toSave.add(existing);
                    updatedCount++;
                } else {
                    unchangedCount++;
                }
            }

            if (!toSave.isEmpty()) {
                authorizedStudentRepository.saveAll(toSave);
            }

            log.info("StudentDataLoader finished: {} added, {} updated, {} unchanged (total dataset records processed: {}).",
                    addedCount, updatedCount, unchangedCount, records.size());
        } catch (Exception e) {
            log.error("Failed to load authorized student data: {}", e.getMessage(), e);
        }
    }

    private boolean applyChangesIfNeeded(
            AuthorizedStudent target,
            String enrollmentNo,
            String prn,
            String rollNumber,
            String fullName,
            String gender,
            String department,
            String academicYear,
            String className,
            String division,
            String mobile,
            String email
    ) {
        boolean changed = !Objects.equals(target.getEnrollmentNo(), enrollmentNo)
                || !Objects.equals(target.getPrn(), prn)
                || !Objects.equals(target.getRollNumber(), rollNumber)
                || !Objects.equals(target.getFullName(), fullName)
                || !Objects.equals(target.getGender(), gender)
                || !Objects.equals(target.getDepartment(), department)
                || !Objects.equals(target.getAcademicYear(), academicYear)
                || !Objects.equals(target.getClassName(), className)
                || !Objects.equals(target.getDivision(), division)
                || !Objects.equals(target.getMobile(), mobile)
                || !Objects.equals(target.getEmail(), email);

        if (changed) {
            target.setEnrollmentNo(enrollmentNo);
            target.setPrn(prn);
            target.setRollNumber(rollNumber);
            target.setFullName(fullName);
            target.setGender(gender);
            target.setDepartment(department);
            target.setAcademicYear(academicYear);
            target.setClassName(className);
            target.setDivision(division);
            target.setMobile(mobile);
            target.setEmail(email);
        }
        return changed;
    }

    private String cleanOrNull(Map<String, String> record, String key) {
        String raw = record.get(key);
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String cleanUpper(Map<String, String> record, String key) {
        String cleaned = cleanOrNull(record, key);
        return cleaned == null ? null : cleaned.toUpperCase();
    }
}
