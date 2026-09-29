package com.schoolmanagement.people.staff;

import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffSummary;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Entity to DTO mapping, generated at compile time.
 *
 * <p>{@code unmappedTargetPolicy=ERROR} is set in the POM, so a target field
 * nobody accounted for is a build error rather than a null discovered later.
 */
@Mapper(componentModel = "spring")
public interface StaffMapper {

    @Mapping(target = "id", source = "uuid")
    @Mapping(target = "fullName", expression = "java(staff.fullName())")
    @Mapping(target = "campusName", source = "campus.name")
    @Mapping(target = "hasLogin", expression = "java(staff.hasLogin())")
    @Mapping(target = "photoUrl", expression = "java(photoPath(staff))")
    StaffSummary toSummary(Staff staff);

    @Mapping(target = "id", source = "staff.uuid")
    @Mapping(target = "fullName", expression = "java(staff.fullName())")
    @Mapping(target = "age", expression = "java(staff.age())")
    @Mapping(target = "yearsOfService", expression = "java(staff.yearsOfService())")
    @Mapping(target = "campusId", source = "staff.campus.uuid")
    @Mapping(target = "campusName", source = "staff.campus.name")
    @Mapping(target = "hasLogin", expression = "java(staff.hasLogin())")
    @Mapping(target = "loginEmail", source = "loginEmail")
    @Mapping(target = "roles", source = "roles")
    @Mapping(target = "createdAt", source = "staff.createdAt")
    @Mapping(target = "updatedAt", source = "staff.updatedAt")
    @Mapping(target = "photoUrl", expression = "java(photoPath(staff))")
    StaffDetail toDetail(Staff staff, String loginEmail, java.util.List<String> roles);

    /** Where a client fetches the photo: the API path, never the storage key. */
    default String photoPath(Staff staff) {
        return com.schoolmanagement.common.storage.ImageUpload.apiPath(
                "/staff/" + staff.getUuid() + "/photo", staff.getPhotoUrl());
    }
}
