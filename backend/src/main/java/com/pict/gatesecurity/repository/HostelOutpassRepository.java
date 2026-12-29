package com.pict.gatesecurity.repository;

import com.pict.gatesecurity.entity.HostelOutpass;
import com.pict.gatesecurity.entity.enums.OutpassStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface HostelOutpassRepository extends JpaRepository<HostelOutpass, Long>, JpaSpecificationExecutor<HostelOutpass> {

    List<HostelOutpass> findByStudentPrnAndStatusIn(String studentPrn, List<OutpassStatus> statuses);

    java.util.Optional<HostelOutpass> findByQrToken(String qrToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM HostelOutpass h WHERE h.qrToken = :qrToken")
    Optional<HostelOutpass> findByQrTokenForUpdate(@Param("qrToken") String qrToken);

    boolean existsByQrToken(String qrToken);

    java.util.Optional<HostelOutpass> findFirstByStudentPrnOrderByIdDesc(String studentPrn);

    @Query("SELECT ho FROM HostelOutpass ho WHERE ho.status = 'APPROVED' AND ho.expectedReturnTime < :now")
    List<HostelOutpass> findOverdueApprovedOutpasses(@Param("now") OffsetDateTime now);

    @Query("SELECT ho FROM HostelOutpass ho WHERE ho.status = 'EXITED' AND ho.expectedReturnTime < :now")
    List<HostelOutpass> findOverdueExitedOutpasses(@Param("now") OffsetDateTime now);

    long countByCreatedAtBetween(OffsetDateTime start, OffsetDateTime end);

    long countByStatusAndCreatedAtBetween(OutpassStatus status, OffsetDateTime start, OffsetDateTime end);

    long countByStudentHostelAndCreatedAtBetween(String hostel, OffsetDateTime start, OffsetDateTime end);

    long countByGateIdAndCreatedAtBetween(Long gateId, OffsetDateTime start, OffsetDateTime end);

    long countByStatus(OutpassStatus status);

    long countByGateIdAndStatusAndCreatedAtBetween(Long gateId, OutpassStatus status, OffsetDateTime start, OffsetDateTime end);
}
