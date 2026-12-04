package ru.university.clothes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.core.Ordered;
import org.springframework.scheduling.annotation.EnableAsync;

// Evaluate cache conditions before the method's own transaction starts.
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
@EnableAsync
@SpringBootApplication
public class ClothesApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClothesApplication.class, args);
    }
}
