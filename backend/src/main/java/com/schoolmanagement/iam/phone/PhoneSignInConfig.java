package com.schoolmanagement.iam.phone;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PhoneSignInProperties.class)
class PhoneSignInConfig {
}
