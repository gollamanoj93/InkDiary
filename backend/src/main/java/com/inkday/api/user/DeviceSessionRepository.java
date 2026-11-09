package com.inkday.api.user;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface DeviceSessionRepository extends JpaRepository<DeviceSession, UUID> {

	Optional<DeviceSession> findByAccessHash(String accessHash);

	Optional<DeviceSession> findByRefreshHash(String refreshHash);

	Optional<DeviceSession> findByPreviousRefreshHash(String previousRefreshHash);

	/** Signs every phone out (password reset). */
	@Modifying
	@Query("delete from DeviceSession s where s.userId = :userId")
	int deleteByUser(@Param("userId") UUID userId);

	@Modifying
	@Query("delete from DeviceSession s where s.refreshExpiresAt <= :now")
	int deleteExpired(@Param("now") Instant now);

}
