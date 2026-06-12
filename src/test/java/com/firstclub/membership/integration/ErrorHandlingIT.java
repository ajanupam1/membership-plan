package com.firstclub.membership.integration;

import com.firstclub.membership.model.Subscription;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CohortType;
import com.firstclub.membership.repository.MembershipPlanRepository;
import com.firstclub.membership.repository.UserRepository;
import com.firstclub.membership.service.subscription.SubscriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Verifies RFC 7807 ProblemDetail responses — no bare 500s, no stack traces.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ErrorHandlingIT {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepo;
    @Autowired MembershipPlanRepository planRepo;
    @Autowired SubscriptionService subscriptionService;

    @Test
    void illegalTransitionReturnsStructured409() throws Exception {
        Long userId = userRepo.save(User.builder().phone("1110000000").cohort(CohortType.MEDIUM).build()).getId();
        Long planId = planRepo.findByActiveTrue().get(0).getId();
        Subscription sub = subscriptionService.subscribe(userId, planId, null);
        subscriptionService.cancel(sub.getId()); // now CANCELLED

        // Cancelling an already-CANCELLED subscription is an illegal transition.
        mockMvc.perform(post("/api/subscriptions/{id}/cancel", sub.getId()))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void unknownUserMembershipReturns404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/users/{id}/membership", 99999999L))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void invalidCreateUserReturns400ProblemDetail() throws Exception {
        // Missing phone + cohort.
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
