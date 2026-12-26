package com.devanshelectricals.rental.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * One business clock for "today": due dates, overdue checks and reminders all
 * use the shop's calendar day (IST by default), not the server's time zone.
 */
@Configuration
@EnableConfigurationProperties(RentalProperties.class)
public class ClockConfig {

    @Bean
    Clock rentalClock(RentalProperties properties) {
        return Clock.system(ZoneId.of(properties.zone()));
    }
}
