package com.maniayya.wms.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/** Switches on @CreatedDate and @LastModifiedDate. */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
