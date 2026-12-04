package ru.university.clothes.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import ru.university.clothes.model.StockReport;

public interface StockReportRepository extends JpaRepository<StockReport, Long>,
        JpaSpecificationExecutor<StockReport> {
    boolean existsByScheduleKey(String scheduleKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from StockReport r where r.id = :id")
    Optional<StockReport> findForUpdate(Long id);

    @Query("select r.id from StockReport r where r.status = PENDING")
    List<Long> pendingIds();
}
