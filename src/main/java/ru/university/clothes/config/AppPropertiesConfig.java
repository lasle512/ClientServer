package ru.university.clothes.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration 
@EnableConfigurationProperties ({StorageProperties.class})
public class AppPropertiesConfig {

    @Bean
    Clock warehouseClock(@Value("${clothes.warehouse.zone:Europe/Moscow}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
