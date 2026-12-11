package ru.university.clothes.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.AbcAnalysisDTOResponse;
import ru.university.clothes.repository.SaleItemRepository;

@Service 
@RequiredArgsConstructor 
@Slf4j
public class AbcAnalysisDTOService {

    // доля накопленной выручки, до которой товар попадает в класс A и B
    private static final BigDecimal CLASS_A_SHARE = new BigDecimal("0.80");
    private static final BigDecimal CLASS_B_SHARE = new BigDecimal("0.95");

    private final SaleItemRepository saleItemRepository;

    /**
     * Товары по убыванию выручки. Класс определяется долей выручки всех товаров выше по списку:
     * пока она меньше 80% — A, меньше 95% — B, остальное — C.
     */
    @Transactional (readOnly = true)
    public List<AbcAnalysisDTOResponse> analyze() {
        log.debug("Starting ABC analysis");
        List<Object[]> rows = saleItemRepository.revenueByProduct();
        if (rows.isEmpty()) {
            log.warn("ABC analysis: no sales data, result is empty");
        }
        BigDecimal totalRevenue = rows.stream().map(row -> (BigDecimal) row[2]).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cutoffA = totalRevenue.multiply(CLASS_A_SHARE);
        BigDecimal cutoffB = totalRevenue.multiply(CLASS_B_SHARE);

        List<AbcAnalysisDTOResponse> result = new ArrayList<>();
        BigDecimal cumulative = BigDecimal.ZERO;
        int classA = 0;
        int classB = 0;
        int classC = 0;
        for (Object[] row : rows) {
            BigDecimal revenue = (BigDecimal) row[2];
            String abcClass = cumulative.compareTo(cutoffA) < 0 ? "A" : cumulative.compareTo(cutoffB) < 0 ? "B" : "C";
            switch (abcClass) {
                case "A" -> classA++;
                case "B" -> classB++;
                default -> classC++;
            }
            result.add(new AbcAnalysisDTOResponse(
                (Long) row[0], (String) row[1], revenue, abcClass));
            cumulative = cumulative.add(revenue);
        }
        log.info("ABC analysis finished: products={}, totalRevenue={}, A={}, B={}, C={}",
                rows.size(), totalRevenue, classA, classB, classC);
        return result;
    }

}
