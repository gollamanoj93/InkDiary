package com.inkday.api.diary;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query is scoped to an owner id. */
interface ActivityRepository extends JpaRepository<Activity, UUID> {

	Optional<Activity> findByIdAndOwnerId(UUID id, UUID ownerId);

	List<Activity> findByOwnerIdAndEntryDateBetweenOrderByActivityTimeAsc(UUID ownerId, LocalDate from, LocalDate to);

	@Modifying
	@Query("delete from Activity a where a.ownerId = :ownerId")
	void deleteAllByOwner(@Param("ownerId") UUID ownerId);

}
