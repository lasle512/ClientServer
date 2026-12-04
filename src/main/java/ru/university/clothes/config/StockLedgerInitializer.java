package ru.university.clothes.config;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.model.StockMovement;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.StockLedgerLock;
import ru.university.clothes.repository.StockMovementRepository;

@Component
@Profile("!test")
@RequiredArgsConstructor
public class StockLedgerInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final ProductRepository products;
    private final StockMovementRepository movements;
    private final Clock clock;
    private final StockLedgerLock ledgerLock;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ledgerLock.snapshot();
        jdbc.execute("""
                DO $$
                BEGIN
                    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema()
                               AND table_name = 'products' AND column_name = 'last_restocked_at' AND is_nullable = 'NO') THEN
                        ALTER TABLE products ALTER COLUMN last_restocked_at DROP NOT NULL;
                    END IF;
                    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema()
                               AND table_name = 'products' AND column_name = 'price' AND data_type = 'integer') THEN
                        ALTER TABLE products ALTER COLUMN price TYPE numeric(19,2);
                    END IF;
                    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema()
                               AND table_name = 'sale_items' AND column_name = 'price_at_sale_time' AND data_type = 'integer') THEN
                        ALTER TABLE sale_items ALTER COLUMN price_at_sale_time TYPE numeric(19,2);
                    END IF;
                END $$;
                """);

        LocalDateTime cutover = LocalDateTime.now(clock);
        // A null creation time identifies rows from before the ledger. The locks and the
        // same transaction for the marker and opening balance make the cutover repeatable.
        StockMovement openingBalance = new StockMovement(StockMovementType.RECEIPT, cutover, null);
        for (var product : products.findAllByCreatedAtIsNullOrderById()) {
            product.setCreatedAt(cutover);
            if (product.getStockQuantity() > 0) {
                openingBalance.addItem(product, product.getStockQuantity());
            }
        }
        if (!openingBalance.getItems().isEmpty()) {
            movements.save(openingBalance);
        }
    }
}
