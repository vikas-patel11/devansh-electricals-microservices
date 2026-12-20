package com.devanshelectricals.user.repository;

import com.devanshelectricals.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByMobile(String mobile);

    Optional<User> findByEmailVerificationToken(String token);

    Optional<User> findByMobile(String mobile);

    /**
     * Single-query replacement for the old "does the identifier contain @" guess.
     * The login identifier is passed as both arguments; exactly one column can match.
     */
    Optional<User> findByEmailOrMobile(String email, String mobile);
}
