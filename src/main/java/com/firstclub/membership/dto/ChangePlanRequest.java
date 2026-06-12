package com.firstclub.membership.dto;

import jakarta.validation.constraints.NotNull;

public record ChangePlanRequest(@NotNull Long newPlanId) {
}
