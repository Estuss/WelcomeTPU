package ru.tpu.welcomtpu.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables @Scheduled jobs (nightly maintenance cleanup). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
