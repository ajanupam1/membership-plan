package com.firstclub.membership.dto;

import com.firstclub.membership.enums.CohortType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateUserRequest(
        @NotBlank String phone,
        @NotNull CohortType cohort
) {
}
