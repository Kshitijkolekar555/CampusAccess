package com.pict.gatesecurity.repository;

import com.pict.gatesecurity.entity.StudentGatePass;
import com.pict.gatesecurity.entity.enums.PassStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface StudentGatePassRepository extends JpaRepository<StudentGatePass, Long>, JpaSpecificationExecutor<StudentGatePass> {

    List<StudentGatePass> findByStudentPrnAndStatus(String studentPrn, PassStatus status);

    java.util.Optional<StudentGatePass> findByQrToken(String qrToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StudentGatePass s WHERE s.qrToken = :qrToken")
    Optional<StudentGatePass> findByQrTokenForUpdate(@Param("qrToken") String qrToken);

    boolean existsByQrToken(String qrToken);

    java.util.Optional<StudentGatePass> findFirstByStudentPrnOrderByIdDesc(String studentPrn);

    @Query("SELECT sgp FROM StudentGatePass sgp WHERE sgp.status = 'APPROVED' AND sgp.expectedReturnTime < :now")
    List<StudentGatePass> findOverdueApprovedPasses(@Param("now") OffsetDateTime now);

    long countByCreatedAtBetween(OffsetDateTime start, OffsetDateTime end);

    long countByStatusAndCreatedAtBetween(PassStatus status, OffsetDateTime start, OffsetDateTime end);

    long countByStudentDepartmentAndCreatedAtBetween(String department, OffsetDateTime start, OffsetDateTime end);

    long countByStatus(PassStatus status);

    long countByGateIdAndCreatedAtBetween(Long gateId, OffsetDateTime start, OffsetDateTime end);

    long countByGateIdAndStatusAndCreatedAtBetween(Long gateId, PassStatus status, OffsetDateTime start, OffsetDateTime end);
}
