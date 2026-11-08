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

	@Modifying
	@Query("delete from DeviceSession s where s.refreshExpiresAt <= :now")
	int deleteExpired(@Param("now") Instant now);

}
