package ru.university.clothes.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

import ru.university.clothes.model.SaleItem;

public interface SaleItemRepository extends JpaRepository<SaleItem, Long> {

    // выручка по каждому товару: [id товара, название, сумма quantity * priceAtSaleTime], по убыванию
    @Query("""
            select si.product.id, si.product.title, sum(si.quantity * si.priceAtSaleTime)
            from SaleItem si
            group by si.product.id, si.product.title
            order by sum(si.quantity * si.priceAtSaleTime) desc
            """)
    List<Object[]> revenueByProduct();


    @Query("""
            select i.product.id as productId,
                   i.product.title as title,
                   i.product.category.name as category,
                   sum(i.quantity) as unitsSold,
                   sum(i.quantity * i.priceAtSaleTime) as revenue
            from SaleItem i
            where i.sale.soldAt >= :from and i.sale.soldAt < :to
            group by i.product.id, i.product.title, i.product.category.name
            order by sum(i.quantity * i.priceAtSaleTime) desc, i.product.id
            """)
    List<TopProduct> topProducts(@Param("from") LocalDateTime from,
                                 @Param("to") LocalDateTime to,
                                 Pageable pageable);


}