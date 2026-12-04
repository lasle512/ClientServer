package ru.university.clothes.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import ru.university.clothes.model.StockMovementItem;

public interface StockMovementItemRepository extends JpaRepository<StockMovementItem, Long> {
    boolean existsByProductId(Long productId);

    interface Totals {
        Long getProductId();
        long getOpeningStock();
        long getReceived();
        long getIssued();
    }

    @Query("""
            select item.product.id as productId,
                   sum(case when movement.occurredAt >= :from then 0
                            when movement.type = RECEIPT then item.quantity
                            else -item.quantity end) as openingStock,
                   sum(case when movement.occurredAt >= :from and movement.type = RECEIPT
                            then item.quantity else 0 end) as received,
                   sum(case when movement.occurredAt >= :from and movement.type = ISSUE
                            then item.quantity else 0 end) as issued
            from StockMovementItem item join item.movement movement
            where movement.occurredAt < :until
            group by item.product.id
            """)
    List<Totals> totals(LocalDateTime from, LocalDateTime until);

    @Query("""
            select coalesce(sum(item.quantity), 0)
            from StockMovementItem item join item.movement movement
            where item.product.id = :productId and movement.type = ISSUE
              and movement.occurredAt >= :from and movement.occurredAt < :until
            """)
    long issuedBetween(Long productId, LocalDateTime from, LocalDateTime until);
}
