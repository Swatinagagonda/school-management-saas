package com.schoolmanagement.people.staff.dto;

/** A role a school admin may give a staff member's sign-in, as the database describes it. */
public record GrantableRoleResponse(String code, String name, String description) {
}
