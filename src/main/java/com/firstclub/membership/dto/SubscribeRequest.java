package com.firstclub.membership.dto;

import jakarta.validation.constraints.NotNull;

public record SubscribeRequest(
        @NotNull Long userId,
        @NotNull Long planId
) {
}
