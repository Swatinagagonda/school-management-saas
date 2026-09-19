package com.schoolmanagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Multi-tenant School Management SaaS -- backend API.
 *
 * <p>Package layout is by feature rather than by technical layer, so that a
 * feature is one directory and its boundaries are visible:
 *
 * <pre>
 *   common/    cross-cutting: errors, DTOs, auditing
 *   config/    Spring configuration
 *   system/    service metadata endpoints
 * </pre>
 *
 * <p>Feature packages (iam, academics, people, attendance, fees, ...) are added
 * by the phase that builds them, rather than created empty up front.
 */
@SpringBootApplication
public class SchoolManagementApplication {

    public static void main(String[] args) {
        SpringApplication.run(SchoolManagementApplication.class, args);
    }
}
