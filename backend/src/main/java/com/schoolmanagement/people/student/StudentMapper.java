package com.schoolmanagement.people.student;

import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.dto.GuardianResponse;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentSummary;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;

/**
 * Entity to DTO mapping, generated at compile time by MapStruct.
 *
 * <p>Compile-time generation is the point: a mismatched or forgotten field is
 * a build error rather than a null discovered in production. The
 * {@code unmappedTargetPolicy=ERROR} compiler argument set in the POM means
 * every target field must be accounted for explicitly.
 *
 * <p>Mapping by hand would work too, but on a record with twenty fields it is
 * exactly the sort of code where a copy-paste slip silently sends the wrong
 * value -- and on a student record that could mean showing one child's
 * guardian to another family.
 */
@Mapper(componentModel = "spring")
public interface StudentMapper {

    @Mapping(target = "id", source = "student.uuid")
    @Mapping(target = "fullName", expression = "java(student.fullName())")
    @Mapping(target = "age", expression = "java(student.age())")
    @Mapping(target = "campusName", source = "student.campus.name")
    @Mapping(target = "primaryGuardianName", source = "primaryGuardianName")
    @Mapping(target = "primaryGuardianPhone", source = "primaryGuardianPhone")
    @Mapping(target = "primaryGuardianRelationship", source = "primaryGuardianRelationship")
    @Mapping(target = "className", source = "className")
    @Mapping(target = "sectionName", source = "sectionName")
    @Mapping(target = "photoUrl", expression = "java(photoPath(student))")
    StudentSummary toSummary(Student student, String primaryGuardianName, String primaryGuardianPhone,
                             String primaryGuardianRelationship, String className, String sectionName);

    @Mapping(target = "id", source = "student.uuid")
    @Mapping(target = "fullName", expression = "java(student.fullName())")
    @Mapping(target = "age", expression = "java(student.age())")
    @Mapping(target = "campusId", source = "student.campus.uuid")
    @Mapping(target = "campusName", source = "student.campus.name")
    @Mapping(target = "guardians", source = "guardians")
    @Mapping(target = "photoUrl", expression = "java(photoPath(student))")
    @Mapping(target = "createdAt", source = "student.createdAt")
    @Mapping(target = "updatedAt", source = "student.updatedAt")
    StudentDetail toDetail(Student student, List<GuardianResponse> guardians);

    @Mapping(target = "id", source = "guardian.uuid")
    @Mapping(target = "firstName", source = "guardian.firstName")
    @Mapping(target = "lastName", source = "guardian.lastName")
    @Mapping(target = "fullName", expression = "java(link.getGuardian().fullName())")
    @Mapping(target = "phone", source = "guardian.phone")
    @Mapping(target = "alternatePhone", source = "guardian.alternatePhone")
    @Mapping(target = "email", source = "guardian.email")
    @Mapping(target = "occupation", source = "guardian.occupation")
    @Mapping(target = "address", source = "guardian.address")
    @Mapping(target = "relationship", source = "relationship")
    @Mapping(target = "primary", source = "primary")
    @Mapping(target = "emergencyContact", source = "emergencyContact")
    @Mapping(target = "canPickup", source = "canPickup")
    @Mapping(target = "alertsOptOut", source = "guardian.alertsOptOut")
    @Mapping(target = "whatsappAgreedOn", source = "guardian.whatsappAgreedOn")
    GuardianResponse toGuardianResponse(StudentGuardian link);

    List<GuardianResponse> toGuardianResponses(List<StudentGuardian> links);

    /**
     * Full name of the primary guardian, or null.
     *
     * <p>Used by the list, which shows one contact per row rather than all of
     * them.
     */
    /** Where the client fetches this student's photo; see ImageUpload#apiPath. */
    default String photoPath(Student student) {
        return com.schoolmanagement.common.storage.ImageUpload.apiPath(
                "/students/" + student.getUuid() + "/photo", student.getPhotoUrl());
    }

    @Named("primaryGuardianName")
    default String primaryGuardianName(List<StudentGuardian> links) {
        return links.stream()
                .filter(StudentGuardian::isPrimary)
                .findFirst()
                .map(link -> link.getGuardian().fullName())
                .orElse(null);
    }

    /** How the main guardian is related (FATHER, MOTHER, ...), or null. */
    @Named("primaryGuardianRelationship")
    default String primaryGuardianRelationship(List<StudentGuardian> links) {
        return links.stream()
                .filter(StudentGuardian::isPrimary)
                .findFirst()
                .map(link -> link.getRelationship() == null ? null : link.getRelationship().name())
                .orElse(null);
    }

    @Named("primaryGuardianPhone")
    default String primaryGuardianPhone(List<StudentGuardian> links) {
        return links.stream()
                .filter(StudentGuardian::isPrimary)
                .findFirst()
                .map(link -> link.getGuardian().getPhone())
                .orElse(null);
    }
}
