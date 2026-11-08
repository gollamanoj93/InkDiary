package com.inkday.api.contact;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.inkday.api.contact.ContactDtos.ContactRequest;
import com.inkday.api.contact.ContactDtos.ContactResponse;
import com.inkday.api.user.AppUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/contacts")
class ContactController {

	private final ContactService contacts;

	ContactController(ContactService contacts) {
		this.contacts = contacts;
	}

	/** All contacts, newest linked date first; filter by {@code linkedDate} or search with {@code q}. */
	@GetMapping
	List<ContactResponse> list(@AuthenticationPrincipal AppUserPrincipal me,
			@RequestParam(required = false) LocalDate linkedDate,
			@RequestParam(required = false) @Size(max = 100) String q) {
		return this.contacts.list(me.id(), linkedDate, q);
	}

	@GetMapping("/{id}")
	ContactResponse get(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		return this.contacts.get(me.id(), id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ContactResponse create(@AuthenticationPrincipal AppUserPrincipal me, @Valid @RequestBody ContactRequest body) {
		return this.contacts.create(me.id(), body);
	}

	@PutMapping("/{id}")
	ContactResponse update(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody ContactRequest body) {
		return this.contacts.update(me.id(), id, body);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		this.contacts.delete(me.id(), id);
	}

}
