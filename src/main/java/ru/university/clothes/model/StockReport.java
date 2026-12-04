package ru.university.clothes.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "stock_reports", indexes = @Index(columnList = "period_from,period_to"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StockReportType type;

    @Column(name = "period_from", nullable = false)
    private LocalDate periodFrom;

    @Column(name = "period_to", nullable = false)
    private LocalDate periodTo;

    @Column(nullable = false)
    private LocalDateTime cutoff;

    @Column(unique = true)
    private String scheduleKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private LocalDateTime generatedAt;

    @Column(columnDefinition = "text")
    private String rows;

    public StockReport(StockReportType type, LocalDate from, LocalDate to, LocalDateTime cutoff, String scheduleKey) {
        this.type = type;
        this.periodFrom = from;
        this.periodTo = to;
        this.cutoff = cutoff;
        this.scheduleKey = scheduleKey;
        this.status = Status.PENDING;
    }

    public void complete(LocalDateTime generatedAt, String rows) {
        this.status = Status.COMPLETED;
        this.generatedAt = generatedAt;
        this.rows = rows;
    }

    public void fail() {
        this.status = Status.FAILED;
    }

    public enum Status {
        PENDING, COMPLETED, FAILED
    }
}
