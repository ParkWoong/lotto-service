package com.lotto.common.config;

import com.lotto.common.properties.GameProperties;

import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConfigurationPropertiesScan(basePackageClasses = GameProperties.class)
public class PropertiesConfig {
}
