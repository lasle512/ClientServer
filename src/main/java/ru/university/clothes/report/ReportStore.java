package ru.university.clothes.report;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.dto.ReportData;
import ru.university.clothes.dto.ReportSummary;
import ru.university.clothes.dto.StockReportRow;
import ru.university.clothes.dto.StockReportRow.StockStatus;
import ru.university.clothes.dto.TopProductRow;
import ru.university.clothes.logging.TransactionLog;
import ru.university.clothes.model.StockReport;
import ru.university.clothes.model.StockReport.Status;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.SaleItemRepository;
import ru.university.clothes.repository.StockLedgerLock;
import ru.university.clothes.repository.StockMovementItemRepository;
import ru.university.clothes.repository.StockMovementItemRepository.Totals;
import ru.university.clothes.repository.StockReportRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class ReportStore {
    private static final Logger logger = LoggerFactory.getLogger(ReportStore.class);
    private static final TypeReference<List<StockReportRow>> ROWS_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<TopProductRow>> TOP_ROWS_TYPE = new TypeReference<>() {};

    private final StockReportRepository reports;
    private final StockMovementItemRepository items;
    private final ProductRepository products;
    private final ObjectMapper json;
    private final Clock clock;
    private final StockLedgerLock ledgerLock;
    private final SaleItemRepository saleItems;

    @Transactional
    public ReportSummary request(StockReportType type, LocalDate from, LocalDate to,
                                 LocalDateTime cutoff, String scheduleKey) {
        ReportSummary requested = summary(reports.saveAndFlush(new StockReport(type, from, to, cutoff, scheduleKey)));
        TransactionLog.afterCommit(() -> logger.info(
                "Stock report requested: reportId={} type={} from={} to={} cutoff={}",
                requested.reportId(), type, from, to, cutoff));
        return requested;
    }

    @Transactional(readOnly = true)
    public boolean isScheduled(String key) {
        return reports.existsByScheduleKey(key);
    }

    @Transactional(readOnly = true)
    public List<String> pendingIds() {
        return reports.pendingIds().stream().map(String::valueOf).toList();
    }

    @Transactional
    public boolean generate(String id) {
        StockReport report = reports.findForUpdate(Long.valueOf(id)).orElseThrow();
        if (report.getStatus() != Status.PENDING) {
            return false;
        }
        if (report.getType() == StockReportType.TOP_PRODUCTS) {
        return generateTopProducts(report);
        }

        ledgerLock.snapshot();
        LocalDateTime until = report.getCutoff();
        var totals = items.totals(report.getPeriodFrom().atStartOfDay(), until).stream()
                .collect(Collectors.toMap(Totals::getProductId, Function.identity()));
        List<StockReportRow> rows = new ArrayList<>();
        for (var product : products.findReportProducts(until)) {
            Totals counts = totals.get(product.getId());
            long opening = counts == null ? 0 : counts.getOpeningStock();
            long received = counts == null ? 0 : counts.getReceived();
            long issued = counts == null ? 0 : counts.getIssued();
            long balance = opening + received - issued;
            if (report.getType() == StockReportType.NO_ISSUES && (balance <= 0 || issued > 0)) {
                continue;
            }
            int minimum = product.getMinStockQuantity();
            StockStatus status = balance == 0 ? StockStatus.OUT_OF_STOCK
                    : balance < minimum ? StockStatus.LOW : StockStatus.IN_STOCK;
            rows.add(new StockReportRow(product.getId(), product.getTitle(), product.getCategory().getName(),
                    opening, received, issued, balance, minimum, status));
        }
        report.complete(LocalDateTime.now(clock), json.writeValueAsString(rows));
        TransactionLog.afterCommit(() -> logger.info(
                "Stock report generated: reportId={} type={} from={} to={} rows={}",
                id, report.getType(), report.getPeriodFrom(), report.getPeriodTo(), rows.size()));
        return true;
    }

    @Transactional
    public boolean fail(String id) {
        return reports.findForUpdate(Long.valueOf(id)).filter(report -> report.getStatus() == Status.PENDING).map(report -> {
            report.fail();
            TransactionLog.afterCommit(() -> logger.warn("Stock report marked failed: reportId={} type={}",
                    id, report.getType()));
            return true;
        }).orElse(false);
    }

    @Transactional(readOnly = true)
    public Optional<ReportData> find(long id) {
        return reports.findById(id).map(report -> {
            boolean top = report.getType() == StockReportType.TOP_PRODUCTS;
            boolean empty = report.getRows() == null;

            List<StockReportRow> stockRows = top ? null
                    : empty ? List.of() : json.readValue(report.getRows(), ROWS_TYPE);
            List<TopProductRow> topRows = !top ? null
                    : empty ? List.of() : json.readValue(report.getRows(), TOP_ROWS_TYPE);

            int total = top ? topRows.size() : stockRows.size();
            return new ReportData(report.getId().toString(), report.getStatus(), report.getType(),
                    report.getPeriodFrom(), report.getPeriodTo(), report.getGeneratedAt(),
                    total, stockRows, topRows);
        });
    }

    @Transactional(readOnly = true)
    public Page<ReportSummary> search(StockReportType type, LocalDate from, LocalDate to, Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must not be after to");
        }
        Specification<StockReport> match = Specification.allOf(
                (root, query, cb) -> type == null ? null : cb.equal(root.get("type"), type),
                (root, query, cb) -> from == null ? null : cb.greaterThanOrEqualTo(root.get("periodTo"), from),
                (root, query, cb) -> to == null ? null : cb.lessThanOrEqualTo(root.get("periodFrom"), to));
        return reports.findAll(match, pageable).map(ReportStore::summary);
    }

    private static ReportSummary summary(StockReport report) {
        return new ReportSummary(report.getId().toString(), report.getStatus(), report.getType(), report.getPeriodFrom(),
                report.getPeriodTo(), report.getGeneratedAt());
    }

    private boolean generateTopProducts(StockReport report) {
    List<TopProductRow> rows = saleItems.topProducts(
                    report.getPeriodFrom().atStartOfDay(), report.getCutoff(), PageRequest.of(0, 10))
            .stream()
            .map(p -> new TopProductRow(p.getProductId(), p.getTitle(), p.getCategory(),
                    p.getUnitsSold(), p.getRevenue()))
            .toList();
    report.complete(LocalDateTime.now(clock), json.writeValueAsString(rows));
    TransactionLog.afterCommit(() -> logger.info(
            "Top products report generated: reportId={} from={} to={} rows={}",
            report.getId(), report.getPeriodFrom(), report.getPeriodTo(), rows.size()));
    return true;
    }
}
