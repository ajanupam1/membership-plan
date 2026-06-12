package com.firstclub.membership.repository;

import com.firstclub.membership.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Pessimistically locks the user row for the duration of the transaction. Used by the
     * subscribe path to serialize concurrent subscribes for the SAME user, which keeps the
     * application-level "already has an active subscription?" check race-free on any
     * database (including H2, which cannot express the partial unique index).
     *
     * <p>On Postgres the partial unique index {@code ux_active_sub} remains the ultimate
     * hard guarantee; this lock is the portable application-layer complement.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
