package ru.university.clothes.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.dto.AbcAnalysisDTOResponse;
import ru.university.clothes.repository.SaleItemRepository;

@Service 
@RequiredArgsConstructor 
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
        List<Object[]> rows = saleItemRepository.revenueByProduct();
        BigDecimal totalRevenue = rows.stream().map(row -> (BigDecimal) row[2]).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cutoffA = totalRevenue.multiply(CLASS_A_SHARE);
        BigDecimal cutoffB = totalRevenue.multiply(CLASS_B_SHARE);

        List<AbcAnalysisDTOResponse> result = new ArrayList<>();
        BigDecimal cumulative = BigDecimal.ZERO;
        for (Object[] row : rows) {
            BigDecimal revenue = (BigDecimal) row[2];
            String abcClass = cumulative.compareTo(cutoffA) < 0 ? "A" : cumulative.compareTo(cutoffB) < 0 ? "B" : "C";
            result.add(new AbcAnalysisDTOResponse(
                (Long) row[0], (String) row[1], revenue, abcClass));
            cumulative = cumulative.add(revenue);
        }
        return result;
    }

}
