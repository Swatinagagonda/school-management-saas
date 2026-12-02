package com.schoolmanagement.platform.admin;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.access.AdminAccessController;
import com.schoolmanagement.iam.access.AdminAccessController.AdminAccessPage;
import com.schoolmanagement.iam.access.AdminAccessService;
import com.schoolmanagement.iam.access.AdminAccessService.AdminView;
import com.schoolmanagement.iam.access.AdminAccounts;
import com.schoolmanagement.iam.access.AdminAccounts.NewAdmin;
import com.schoolmanagement.iam.access.AdminFeature;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

/**
 * Admin access from the Super Admin's side (owner, 2026-11-30): the fallback for a school with no principal yet, or
 * one that cannot reach it. The same choices as the principal's page, for one school: its admins are read and
 * changed with that school in view, so the school's own rules (row-level security, the audit log) apply as usual,
 * and the change is recorded with the Super Admin as who made it.
 */
@Service
public class PlatformAdminAccessService {

    private final SchoolRepository schools;
    private final AdminAccessService access;
    private final AdminAccounts accounts;

    public PlatformAdminAccessService(SchoolRepository schools, AdminAccessService access, AdminAccounts accounts) {
        this.schools = schools;
        this.access = access;
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public Long schoolId(UUID schoolId) {
        return schools.findByUuid(schoolId).map(School::getId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
    }

    public AdminAccessPage page(UUID school) {
        return TenantContext.runAs(schoolId(school), access::page);
    }

    public AdminView change(UUID school, UUID adminId, Set<AdminFeature> on, UUID campusId) {
        return TenantContext.runAs(schoolId(school), () -> access.change(adminId, on, campusId));
    }

    public AdminView add(UUID school, NewAdmin admin) {
        return TenantContext.runAs(schoolId(school), () -> accounts.add(admin));
    }

    public AdminView uploadPhoto(UUID school, UUID adminId, byte[] content) {
        return TenantContext.runAs(schoolId(school), () -> accounts.uploadPhoto(adminId, content));
    }

    public java.util.Optional<AdminAccounts.Photo> photo(UUID school, UUID adminId) {
        return TenantContext.runAs(schoolId(school), () -> accounts.photo(adminId));
    }

    public AdminView resetPassword(UUID school, UUID adminId, String password) {
        return TenantContext.runAs(schoolId(school), () -> accounts.resetPassword(adminId, password));
    }

    public AdminView signIn(UUID school, UUID adminId, boolean on) {
        return TenantContext.runAs(schoolId(school), () -> accounts.signIn(adminId, on));
    }
}
