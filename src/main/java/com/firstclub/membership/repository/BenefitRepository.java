package com.firstclub.membership.repository;

import com.firstclub.membership.model.Benefit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BenefitRepository extends JpaRepository<Benefit, Long> {

    List<Benefit> findByIdIn(List<Long> ids);
}
