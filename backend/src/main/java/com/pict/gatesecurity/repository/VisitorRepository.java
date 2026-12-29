package com.pict.gatesecurity.repository;

import com.pict.gatesecurity.entity.Visitor;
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
public interface VisitorRepository extends JpaRepository<Visitor, Long>, JpaSpecificationExecutor<Visitor> {

    @Query("SELECT v FROM Visitor v WHERE v.timeOut IS NULL AND v.timeIn < :cutoff")
    List<Visitor> findOverstaying(@Param("cutoff") OffsetDateTime cutoff);

    long countByTimeOutIsNull();

    long countByTimeInBetween(OffsetDateTime start, OffsetDateTime end);

    List<Visitor> findByTimeOutIsNull();

    Optional<Visitor> findFirstByMobileAndTimeOutIsNullOrderByTimeInDesc(String mobile);

    Optional<Visitor> findFirstByMobileOrderByTimeInDesc(String mobile);

    Optional<Visitor> findFirstByMobileOrderByIdDesc(String mobile);

    Optional<Visitor> findByFaceId(String faceId);

    Optional<Visitor> findFirstByFaceIdOrderByTimeInDesc(String faceId);

    Optional<Visitor> findByQrToken(String qrToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Visitor v WHERE v.qrToken = :qrToken")
    Optional<Visitor> findByQrTokenForUpdate(@Param("qrToken") String qrToken);

    boolean existsByQrToken(String qrToken);

    Optional<Visitor> findByPortalTokenHash(String portalTokenHash);

    boolean existsByPortalTokenHash(String portalTokenHash);

    long countByTimeInBetweenAndGateId(OffsetDateTime start, OffsetDateTime end, Long gateId);

    long countByTimeOutBetween(OffsetDateTime start, OffsetDateTime end);

    long countByTimeOutBetweenAndGateId(OffsetDateTime start, OffsetDateTime end, Long gateId);

    long countByTimeInBetweenAndHostDepartment(OffsetDateTime start, OffsetDateTime end, String department);

    long countByIsBlacklistedMatchTrueAndTimeInBetween(OffsetDateTime start, OffsetDateTime end);

    @Query("SELECT FUNCTION('DATE', v.timeIn) as d, COUNT(v) FROM Visitor v WHERE v.timeIn BETWEEN :start AND :end GROUP BY d ORDER BY d")
    List<Object[]> countByDateRange(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);

    @Query("SELECT HOUR(v.timeIn) as h, COUNT(v) FROM Visitor v WHERE v.timeIn BETWEEN :start AND :end GROUP BY HOUR(v.timeIn) ORDER BY HOUR(v.timeIn)")
    List<Object[]> countCheckInsByHour(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);

    @Query("SELECT HOUR(v.timeOut) as h, COUNT(v) FROM Visitor v WHERE v.timeOut BETWEEN :start AND :end AND v.timeOut IS NOT NULL GROUP BY HOUR(v.timeOut) ORDER BY HOUR(v.timeOut)")
    List<Object[]> countCheckOutsByHour(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);

    long countByGateIdAndTimeInBetween(Long gateId, OffsetDateTime start, OffsetDateTime end);

    long countByGateIdAndTimeOutIsNull(Long gateId);

    List<Visitor> findByStatusOrderByCreatedAtDesc(com.pict.gatesecurity.entity.enums.PassStatus status);

    Optional<Visitor> findFirstByCreatedByIdOrderByCreatedAtDesc(Long userId);

    Optional<Visitor> findFirstByMobileOrderByCreatedAtDesc(String mobile);

    // EOD Closure Queries
    @Query("SELECT v FROM Visitor v WHERE v.timeOut IS NULL AND v.status != 'AUTO_CLOSED_EOD' AND v.timeIn < :cutoff")
    List<Visitor> findEligibleForEodClosure(@Param("cutoff") OffsetDateTime cutoff);

    @Query("SELECT v FROM Visitor v WHERE v.timeOut IS NULL AND v.status != 'AUTO_CLOSED_EOD' AND v.status != 'PENDING' AND v.status != 'REJECTED'")
    List<Visitor> findAllActiveInsideCampus();

    @Query("SELECT COUNT(v) FROM Visitor v WHERE v.timeOut IS NULL AND v.status != 'AUTO_CLOSED_EOD' AND v.status != 'PENDING' AND v.status != 'REJECTED'")
    long countActiveInsideCampus();

    long countByStatus(com.pict.gatesecurity.entity.enums.PassStatus status);

    long countByStatusIn(java.util.Collection<com.pict.gatesecurity.entity.enums.PassStatus> statuses);

    long countByStatusAndClosedAtBetween(com.pict.gatesecurity.entity.enums.PassStatus status, OffsetDateTime start, OffsetDateTime end);

    @Query("SELECT COUNT(v) FROM Visitor v WHERE (v.timeIn BETWEEN :start AND :end) OR (v.createdAt BETWEEN :start AND :end)")
    long countTotalVisitorsBetween(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);

    @Query("SELECT COUNT(v) FROM Visitor v WHERE v.status IN :statuses AND ((v.timeIn BETWEEN :start AND :end) OR (v.createdAt BETWEEN :start AND :end))")
    long countApprovedBetween(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end, @Param("statuses") java.util.Collection<com.pict.gatesecurity.entity.enums.PassStatus> statuses);

    @Query("SELECT COUNT(v) FROM Visitor v WHERE v.status = com.pict.gatesecurity.entity.enums.PassStatus.REJECTED AND ((v.timeOut BETWEEN :start AND :end) OR (v.createdAt BETWEEN :start AND :end))")
    long countRejectedBetween(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);

    @Query("SELECT COUNT(v) FROM Visitor v WHERE v.timeOut BETWEEN :start AND :end AND v.timeOut IS NOT NULL")
    long countCompletedBetween(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);

    @Query("SELECT COUNT(DISTINCT v.mobile) FROM Visitor v WHERE v.timeOut IS NULL AND v.status NOT IN (com.pict.gatesecurity.entity.enums.PassStatus.AUTO_CLOSED_EOD, com.pict.gatesecurity.entity.enums.PassStatus.PENDING, com.pict.gatesecurity.entity.enums.PassStatus.REJECTED)")
    long countUniqueActiveInsideCampus();
}
