package com.firstclub.membership;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Smoke test: the Spring context starts cleanly on the H2 test profile (no broker needed). */
@SpringBootTest
@ActiveProfiles("test")
class MembershipApplicationTests {

    @Test
    void contextLoads() {
    }
}
