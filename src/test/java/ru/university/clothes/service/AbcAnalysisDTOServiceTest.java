package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ru.university.clothes.dto.AbcAnalysisDTOResponse;
import ru.university.clothes.repository.SaleItemRepository;

@ExtendWith(MockitoExtension.class)
class AbcAnalysisDTOServiceTest {
    @Mock
    private SaleItemRepository saleItemRepository;

    @InjectMocks
    private AbcAnalysisDTOService service;

    private static Object[] row(long productId, String title, String revenue) {
        return new Object[] {productId, title, new BigDecimal(revenue)};
    }

    private static List<String> classes(List<AbcAnalysisDTOResponse> result) {
        return result.stream().map(AbcAnalysisDTOResponse::abcClass).toList();
    }

    @Test
    void returnsEmptyListWhenThereAreNoSales() {
        when(saleItemRepository.revenueByProduct()).thenReturn(List.of());

        assertThat(service.analyze()).isEmpty();
    }

    @Test
    void mapsProductFieldsAndAssignsClassesByCumulativeShare() {
        // всего 1000: порог A = 800, порог B = 950
        when(saleItemRepository.revenueByProduct()).thenReturn(List.of(
                row(1L, "Coat", "800.00"), row(2L, "Boots", "150.00"), row(3L, "Scarf", "50.00")));

        List<AbcAnalysisDTOResponse> result = service.analyze();

        assertThat(result).containsExactly(
                new AbcAnalysisDTOResponse(1L, "Coat", new BigDecimal("800.00"), "A"),
                new AbcAnalysisDTOResponse(2L, "Boots", new BigDecimal("150.00"), "B"),
                new AbcAnalysisDTOResponse(3L, "Scarf", new BigDecimal("50.00"), "C"));
    }

    @Test
    void singleProductIsClassA() {
        when(saleItemRepository.revenueByProduct())
                .thenReturn(List.<Object[]>of(row(1L, "Coat", "100.00")));

        assertThat(classes(service.analyze())).containsExactly("A");
    }

    @Test
    void dominantProductIsAButDoesNotPullOthersIntoA() {
        when(saleItemRepository.revenueByProduct()).thenReturn(List.of(
                row(1L, "Coat", "900"), row(2L, "Boots", "50"), row(3L, "Scarf", "50")));

        assertThat(classes(service.analyze())).containsExactly("A", "B", "C");
    }

    @Test
    void classBoundariesAreExclusiveOnCumulativeShare() {
        // 20 товаров по 50: доля выше по списку 0, 50, ..., 950 из 1000
        List<Object[]> rows = IntStream.rangeClosed(1, 20).mapToObj(i -> row(i, "P" + i, "50")).toList();
        when(saleItemRepository.revenueByProduct()).thenReturn(rows);

        List<String> expected = new ArrayList<>();
        expected.addAll(Collections.nCopies(16, "A")); // доля выше < 800 (0..750)
        expected.addAll(Collections.nCopies(3, "B"));  // 800 <= доля < 950 (800, 850, 900)
        expected.add("C");                             // доля 950 уже не меньше порога B

        assertThat(classes(service.analyze())).isEqualTo(expected);
    }

    @Test
    void ordinaryTenEqualProductsSplitIntoEightAAndTwoB() {
        List<Object[]> rows = IntStream.rangeClosed(1, 10).mapToObj(i -> row(i, "P" + i, "100")).toList();
        when(saleItemRepository.revenueByProduct()).thenReturn(rows);

        assertThat(classes(service.analyze())).containsExactly("A", "A", "A", "A", "A", "A", "A", "A", "B", "B");
    }

    @Test
    void productsWithoutRevenueFallIntoClassC() {
        when(saleItemRepository.revenueByProduct()).thenReturn(List.of(row(1L, "Coat", "0"), row(2L, "Boots", "0")));

        assertThat(classes(service.analyze())).containsExactly("C", "C");
    }

    @Test
    void classifiesInTheOrderReturnedByRepository() {
        // Сервис сам не сортирует: если репозиторий вернёт возрастающий порядок, классы будут неверными.
        when(saleItemRepository.revenueByProduct()).thenReturn(List.of(
                row(3L, "Scarf", "50"), row(2L, "Boots", "150"), row(1L, "Coat", "800")));

        assertThat(service.analyze()).extracting(AbcAnalysisDTOResponse::productId).containsExactly(3L, 2L, 1L);
        assertThat(classes(service.analyze())).containsExactly("A", "A", "A");
    }
}
