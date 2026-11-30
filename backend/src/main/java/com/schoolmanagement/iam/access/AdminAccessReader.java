package com.schoolmanagement.iam.access;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Reads an admin's switches in a transaction of its own, for sign-in, where the caller's transaction began with
 * no school in view and row-level security would show nothing. The caller sets the school first
 * ({@code TenantContext.runAs}); this transaction begins with it.
 */
@Component
public class AdminAccessReader {

    private final AdminAccessRepository repository;

    public AdminAccessReader(AdminAccessRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<AdminAccess> read(Long userId) {
        return repository.findByUserId(userId);
    }
}
