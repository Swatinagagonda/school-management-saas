package com.schoolmanagement.iam.auth.dto;

import com.schoolmanagement.iam.auth.DemoSignInService.DemoRole;
import jakarta.validation.constraints.NotNull;

/** Which demo account to open: PRINCIPAL, TEACHER or PARENT. */
public record DemoSignInRequest(@NotNull DemoRole role) {
}
