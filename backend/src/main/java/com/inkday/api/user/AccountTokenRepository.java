package com.inkday.api.user;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface AccountTokenRepository extends JpaRepository<AccountToken, UUID> {

	Optional<AccountToken> findByTokenHashAndPurposeAndExpiresAtAfter(String tokenHash, AccountToken.Purpose purpose,
			Instant now);

	Optional<AccountToken> findFirstByUserIdAndPurposeOrderByCreatedAtDesc(UUID userId, AccountToken.Purpose purpose);

	@Modifying
	@Query("delete from AccountToken t where t.userId = :userId and t.purpose = :purpose")
	int deleteByUserAndPurpose(@Param("userId") UUID userId, @Param("purpose") AccountToken.Purpose purpose);

	@Modifying
	@Query("delete from AccountToken t where t.expiresAt <= :now")
	int deleteExpired(@Param("now") Instant now);

}
