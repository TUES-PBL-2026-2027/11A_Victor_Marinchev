package com.latemeter.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on what the whole application uses: the timers of the import and the collection, and
 * the settings under latemeter.* in application.yml.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(LateMeterProperties.class)
public class ApplicationConfig {
}
