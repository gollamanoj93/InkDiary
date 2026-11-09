package com.inkday.api.document;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every owner-facing query is scoped to an owner id. */
interface DocumentRepository extends JpaRepository<ScannedDocument, UUID> {

	Optional<ScannedDocument> findByIdAndOwnerId(UUID id, UUID ownerId);

	@Query("""
			select d from ScannedDocument d where d.ownerId = :ownerId
			order by case when d.linkedDate is null then 1 else 0 end, d.linkedDate desc, d.createdAt desc""")
	List<ScannedDocument> findAllForOwner(@Param("ownerId") UUID ownerId);

	List<ScannedDocument> findByOwnerIdAndLinkedDateOrderByCreatedAtDesc(UUID ownerId, LocalDate linkedDate);

	List<ScannedDocument> findByOwnerIdOrderByCreatedAtAsc(UUID ownerId);

	/** {@code pattern} is a lower-case LIKE pattern with %, _ and \ already escaped. */
	@Query("""
			select d from ScannedDocument d where d.ownerId = :ownerId
			  and (lower(d.title) like :pattern escape '\\' or lower(coalesce(d.notes, '')) like :pattern escape '\\')
			order by d.createdAt desc""")
	List<ScannedDocument> search(@Param("ownerId") UUID ownerId, @Param("pattern") String pattern);

}

interface DocumentShareRepository extends JpaRepository<DocumentShare, UUID> {

	Optional<DocumentShare> findByTokenHashAndExpiresAtAfter(String tokenHash, Instant now);

	List<DocumentShare> findByDocumentIdAndOwnerIdAndExpiresAtAfterOrderByCreatedAtDesc(UUID documentId, UUID ownerId,
			Instant now);

	long countByDocumentIdAndExpiresAtAfter(UUID documentId, Instant now);

	Optional<DocumentShare> findByIdAndDocumentIdAndOwnerId(UUID id, UUID documentId, UUID ownerId);

	@Modifying
	@Query("delete from DocumentShare s where s.expiresAt <= :now")
	int deleteExpired(@Param("now") Instant now);

}
