package com.goodspace.api.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PasswordResetCodeRepository extends JpaRepository<PasswordResetCode, Long> {
    /** Locks the row, so that parallel guesses are counted one by one. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select code from PasswordResetCode code where code.userId = :userId")
    Optional<PasswordResetCode> lockByUserId(Long userId);
}
