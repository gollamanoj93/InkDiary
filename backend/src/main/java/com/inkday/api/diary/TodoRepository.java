package com.inkday.api.diary;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query is scoped to an owner id, so one user can never read or change another user's to-dos. */
interface TodoRepository extends JpaRepository<Todo, UUID> {

	Optional<Todo> findByIdAndOwnerId(UUID id, UUID ownerId);

	List<Todo> findByOwnerIdAndEntryDateBetweenOrderByCreatedAtAsc(UUID ownerId, LocalDate from, LocalDate to);

	List<Todo> findByOwnerIdAndAlertDateBetweenOrderByAlertDateAscAlertTimeAsc(UUID ownerId, LocalDate from, LocalDate to);

	List<Todo> findByOwnerIdAndReminderRepeatInAndEntryDateLessThanEqual(UUID ownerId, Collection<RepeatRule> repeats,
			LocalDate onOrBefore);

	@Modifying
	@Query("delete from Todo t where t.ownerId = :ownerId")
	void deleteAllByOwner(@Param("ownerId") UUID ownerId);

}
