package com.firstclub.membership.controller;

import com.firstclub.membership.service.benefit.BenefitResolver;
import com.firstclub.membership.model.MembershipPlan;
import com.firstclub.membership.model.Subscription;
import com.firstclub.membership.model.User;
import com.firstclub.membership.exception.UserNotFoundException;
import com.firstclub.membership.repository.MembershipPlanRepository;
import com.firstclub.membership.repository.MembershipTierRepository;
import com.firstclub.membership.repository.UserRepository;
import com.firstclub.membership.service.subscription.SubscriptionService;
import com.firstclub.membership.dto.BenefitView;
import com.firstclub.membership.dto.MembershipView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "Membership", description = "A user's current plan, tier, and effective benefits")
public class
MembershipController {

    private final UserRepository userRepo;
    private final MembershipTierRepository tierRepo;
    private final MembershipPlanRepository planRepo;
    private final SubscriptionService subscriptionService;
    private final BenefitResolver benefitResolver;

    @GetMapping("/{id}/membership")
    @Operation(summary = "Current plan + dates + tier + effective benefits for a user")
    public MembershipView membership(@PathVariable Long id) {
        User user = userRepo.findById(id).orElseThrow(() -> new UserNotFoundException(id));

        String tierName = user.getCurrentTierId() == null
                ? null
                : tierRepo.findById(user.getCurrentTierId())
                .map(t -> t.getName()).orElse(null);

        Subscription active = subscriptionService.findActive(id);

        List<BenefitView> benefits = benefitResolver.resolveForUser(id).stream()
                .map(BenefitView::from)
                .toList();

        if (active == null) {
            return new MembershipView(id, tierName, false, null, null, null, null, benefits);
        }

        MembershipPlan plan = planRepo.findById(active.getPlanId()).orElse(null);
        return new MembershipView(
                id,
                tierName,
                true,
                plan == null ? null : plan.getName(),
                active.getStartDate(),
                active.getExpiryDate(),
                active.getStatus().name(),
                benefits);
    }
}
