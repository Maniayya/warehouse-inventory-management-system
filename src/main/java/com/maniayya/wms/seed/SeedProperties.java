package com.maniayya.wms.seed;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under "wms.seed".
 *
 * @param enabled      load demo data at startup (off unless asked for)
 * @param userPassword password of the demo manager and operator; if empty they are not created
 */
@ConfigurationProperties("wms.seed")
public record SeedProperties(@DefaultValue("false") boolean enabled, String userPassword) {
}
