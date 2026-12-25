package com.goodspace.api.user;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    long countByRoleAndAccountStatus(UserRole role, AccountStatus status);
    List<User> findByRoleOrderByNameAsc(UserRole role);
    List<User> findByRoleInOrderByNameAsc(List<UserRole> roles);
    List<User> findByRoleInAndAccountStatus(List<UserRole> roles, AccountStatus status);
    List<User> findByRoleAndAccountStatusOrderByCreatedAtDesc(UserRole role, AccountStatus status);
}
