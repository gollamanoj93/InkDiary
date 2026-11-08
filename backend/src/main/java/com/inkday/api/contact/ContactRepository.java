package com.inkday.api.contact;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query is scoped to an owner id, so one user can never read or change another user's contacts. */
interface ContactRepository extends JpaRepository<Contact, UUID> {

	Optional<Contact> findByIdAndOwnerId(UUID id, UUID ownerId);

	List<Contact> findByOwnerIdOrderByLinkedDateDescNameAsc(UUID ownerId);

	List<Contact> findByOwnerIdAndLinkedDateOrderByNameAsc(UUID ownerId, LocalDate linkedDate);

	/** {@code pattern} is a lower-case LIKE pattern with %, _ and \ already escaped. */
	@Query("""
			select c from Contact c
			where c.ownerId = :ownerId
			  and (lower(c.name) like :pattern escape '\\'
			    or lower(coalesce(c.company, '')) like :pattern escape '\\'
			    or lower(c.purpose) like :pattern escape '\\'
			    or lower(coalesce(c.tags, '')) like :pattern escape '\\')
			order by c.linkedDate desc, c.name asc""")
	List<Contact> search(@Param("ownerId") UUID ownerId, @Param("pattern") String pattern);

	@Modifying
	@Query("delete from Contact c where c.ownerId = :ownerId")
	void deleteAllByOwner(@Param("ownerId") UUID ownerId);

}
