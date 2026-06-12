package com.firstclub.membership.controller;

import com.firstclub.membership.repository.MembershipPlanRepository;
import com.firstclub.membership.dto.PlanResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
@Tag(name = "Plans", description = "Billing plans")
public class PlanController {

    private final MembershipPlanRepository planRepo;

    @GetMapping
    @Operation(summary = "List active plans")
    public List<PlanResponse> listActive() {
        return planRepo.findByActiveTrue().stream().map(PlanResponse::from).toList();
    }
}
