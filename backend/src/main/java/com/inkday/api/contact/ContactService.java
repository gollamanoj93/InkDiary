package com.inkday.api.contact;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.inkday.api.common.BadRequestException;
import com.inkday.api.common.NotFoundException;
import com.inkday.api.common.Text;
import com.inkday.api.contact.ContactDtos.ContactRequest;
import com.inkday.api.contact.ContactDtos.ContactResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ContactService {

	private final ContactRepository contacts;

	ContactService(ContactRepository contacts) {
		this.contacts = contacts;
	}

	@Transactional(readOnly = true)
	public List<ContactResponse> list(UUID owner, LocalDate linkedDate, String query) {
		String q = Text.clean(query);
		List<Contact> found;
		if (linkedDate != null) {
			found = this.contacts.findByOwnerIdAndLinkedDateOrderByNameAsc(owner, linkedDate);
		}
		else if (q != null) {
			found = this.contacts.search(owner, likePattern(q));
		}
		else {
			found = this.contacts.findByOwnerIdOrderByLinkedDateDescNameAsc(owner);
		}
		return found.stream().map(ContactResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public ContactResponse get(UUID owner, UUID id) {
		return ContactResponse.from(contact(owner, id));
	}

	public ContactResponse create(UUID owner, ContactRequest request) {
		Contact contact = new Contact(owner);
		contact.apply(validated(request));
		return ContactResponse.from(this.contacts.save(contact));
	}

	public ContactResponse update(UUID owner, UUID id, ContactRequest request) {
		Contact contact = contact(owner, id);
		contact.apply(validated(request));
		return ContactResponse.from(contact);
	}

	public void delete(UUID owner, UUID id) {
		this.contacts.delete(contact(owner, id));
	}

	public void deleteAll(UUID owner) {
		this.contacts.deleteAllByOwner(owner);
	}

	private Contact contact(UUID owner, UUID id) {
		return this.contacts.findByIdAndOwnerId(id, owner).orElseThrow(() -> new NotFoundException("Contact"));
	}

	private static ContactRequest validated(ContactRequest request) {
		ContactRequest clean = request.normalized();
		if (clean.followUp() != null && clean.followUp().isBefore(clean.linkedDate())) {
			throw new BadRequestException("The follow-up date can't be before the date the contact is linked to.");
		}
		return clean;
	}

	private static String likePattern(String query) {
		String escaped = query.toLowerCase(Locale.ROOT)
			.replace("\\", "\\\\")
			.replace("%", "\\%")
			.replace("_", "\\_");
		return "%" + escaped + "%";
	}

}
