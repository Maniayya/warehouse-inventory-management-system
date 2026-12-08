package com.maniayya.wms.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/** Switches on @Retryable. */
@Configuration
@EnableResilientMethods
public class RetryConfig {
}
