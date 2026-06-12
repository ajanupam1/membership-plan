package com.firstclub.membership.repository;

import com.firstclub.membership.model.MembershipTier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MembershipTierRepository extends JpaRepository<MembershipTier, Long> {

    /** Active tiers ordered by rank ascending — the order the evaluation algorithm walks. */
    List<MembershipTier> findByActiveTrueOrderByRankAsc();

    Optional<MembershipTier> findByName(String name);
}
