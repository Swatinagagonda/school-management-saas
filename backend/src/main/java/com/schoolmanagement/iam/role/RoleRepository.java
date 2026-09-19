package com.schoolmanagement.iam.role;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    /** System role templates, shared by every school (school_id IS NULL). */
    @Query("SELECT r FROM Role r WHERE r.schoolId IS NULL AND r.code = :code")
    Optional<Role> findSystemRoleByCode(@Param("code") String code);

    @Query("SELECT r FROM Role r WHERE r.schoolId IS NULL")
    List<Role> findAllSystemRoles();

    List<Role> findAllBySchoolId(Long schoolId);
}
