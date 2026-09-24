package com.schoolmanagement.portal.dto;

import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.StudentStatus;

import java.util.UUID;

/**
 * One child in a parent's list.
 *
 * @param className   this session's class, or null if not enrolled
 * @param sectionName this session's section, or null if not enrolled
 */
public record PortalChild(
        UUID id,
        String fullName,
        String className,
        String sectionName,
        StudentStatus status,
        Relationship relationship
) {
}
