package ru.university.clothes.repository.spec;

import org.springframework.data.jpa.domain.Specification;

import ru.university.clothes.model.Product;

public class ClothesSpecifications {
    public static Specification<Product> inStock() {
        return (root, query, cb) -> cb.gt(root.get("stockQuantity"), 0);
    }

    public static Specification<Product> withFilter(
            Long categoryId,
            Long supplierId,
            boolean lowStock,
            Integer maxStock,
            String title,
            String photoUrl) {
        return Specification.allOf(
                categoryIdEquals(categoryId),
                supplierIdEquals(supplierId),
                (root, query, cb) -> lowStock ? cb.lt(root.get("stockQuantity"), root.get("minStockQuantity")) : null,
                stockAtMost(maxStock),
                titleContains(title),
                photoUrlEquals(photoUrl));

    }

    private static Specification<Product> categoryIdEquals(Long categoryId) {

        return (root, query, cb) -> {
            if (categoryId == null)
                return null;
            return cb.equal(root.get("category").get("id"), categoryId);
        };
    }

    private static Specification<Product> supplierIdEquals(Long supplierId) {

        return (root, query, cb) -> {
            if (supplierId == null)
                return null;
            return cb.equal(root.get("supplier").get("id"), supplierId);
        };
    }

    private static Specification<Product> stockAtMost(Integer maxStock) {

        return (root, query, cb) -> {
            if (maxStock == null)
                return null;
            return cb.le(root.get("stockQuantity"), maxStock);
        };
    }

    private static Specification<Product> titleContains(String title) {

        return (root, query, cb) -> {
            if (title == null || title.isBlank())
                return null;
            return cb.like(cb.lower(root.get("title")), "%" + title.toLowerCase() + "%");
        };

    }

    private static Specification<Product> photoUrlEquals(String photoUrl) {
        return (root, query, cb) -> photoUrl == null || photoUrl.isBlank()
                ? null
                : cb.equal(root.get("photoUrl"), photoUrl);
    }
}
