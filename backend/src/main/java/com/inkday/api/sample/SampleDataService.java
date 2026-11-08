package com.inkday.api.sample;

import java.time.LocalDate;
import java.util.UUID;

import com.inkday.api.contact.ContactDtos.ContactRequest;
import com.inkday.api.contact.ContactService;
import com.inkday.api.diary.AlertLead;
import com.inkday.api.diary.DiaryDtos.ActivityRequest;
import com.inkday.api.diary.DiaryDtos.AlertBody;
import com.inkday.api.diary.DiaryDtos.CreateMemoryRequest;
import com.inkday.api.diary.DiaryDtos.ReminderBody;
import com.inkday.api.diary.DiaryDtos.UpdateMemoryRequest;
import com.inkday.api.diary.DiaryDtos.UpdateTodoRequest;
import com.inkday.api.diary.DiaryService;
import com.inkday.api.diary.RepeatRule;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Example entries and contacts placed around today for a new account, so every screen has something to show. */
@Service
@Transactional
public class SampleDataService {

	private final DiaryService diary;

	private final ContactService contacts;

	SampleDataService(DiaryService diary, ContactService contacts) {
		this.diary = diary;
		this.contacts = contacts;
	}

	public void seed(UUID owner, LocalDate today) {
		LocalDate d0 = today;
		todo(owner, d0, "Send revised quote to Lakshmi at Arka Interiors", false, new ReminderBody("11:00", RepeatRule.NONE), null);
		todo(owner, d0, "Book car service for Saturday", false, null, new AlertBody(today.plusDays(3), "09:00", AlertLead.ONE_DAY));
		todo(owner, d0, "Call Amma after dinner", false, new ReminderBody("20:30", RepeatRule.DAILY), null);
		todo(owner, d0, "Pay electricity bill", true, null, null);
		activity(owner, d0, "07:00", "Morning walk around the lake, 5.2 km", "Health");
		activity(owner, d0, "09:30", "Stand-up with the design team", "Work");
		activity(owner, d0, "13:00", "Lunch with Ravi", "Family");
		activity(owner, d0, "18:15", "Guitar practice, worked on the barre chords", "Leisure");
		memory(owner, d0, "First cold morning of the season. Fog sat over the lake until eight.", "Calm", false);
		memory(owner, d0, "Ravi told us his startup got funded. He teared up describing the first pitch, when only two people turned up.", "Grateful", true);

		LocalDate d2ago = today.minusDays(2);
		todo(owner, d2ago, "Return library books", true, null, null);
		todo(owner, d2ago, "Order birthday gift for Anu", true, null, null);
		activity(owner, d2ago, "10:00", "Farmers market with Anu", "Errands");
		activity(owner, d2ago, "16:00", "Started reading a new novel", "Leisure");
		memory(owner, d2ago, "Anu bargained for ten minutes over a pumpkin and then paid full price anyway because she liked the seller.", "Joyful", false);

		LocalDate d4ago = today.minusDays(4);
		todo(owner, d4ago, "Site visit for home office renovation", true, null, null);
		activity(owner, d4ago, "11:30", "Met Lakshmi from Arka Interiors at home", "Errands");

		LocalDate d6ago = today.minusDays(6);
		todo(owner, d6ago, "Dental check-up", true, null, null);
		activity(owner, d6ago, "08:45", "Check-up at Lakeside Dental", "Health");
		memory(owner, d6ago, "No cavities. Dr. Iyer says the night guard is working.", "Proud", false);

		LocalDate in2 = today.plusDays(2);
		todo(owner, in2, "Submit quarterly expense report", false, new ReminderBody("10:00", RepeatRule.NONE),
				new AlertBody(in2, "17:00", AlertLead.ONE_HOUR));
		todo(owner, in2, "Pick up dry cleaning", false, null, null);

		todo(owner, today.plusDays(5), "Anu’s birthday dinner, table booked for 8", false, new ReminderBody("18:00", RepeatRule.NONE), null);

		this.contacts.create(owner, new ContactRequest(today, "Ravi Kumar", "Fernleaf Labs", "Co-founder", "Friend, Work",
				"Catch-up; possible freelance design work", "Lunch", "College friend", today.plusDays(7),
				"+91 98450 21734", "ravi@fernleaf.example", "4th Cross, Indiranagar, Bengaluru",
				"Wants a brand refresh before the next round. Follow up with portfolio link."));
		this.contacts.create(owner, new ContactRequest(d4ago, "Lakshmi Narayan", "Arka Interiors", "Interior designer",
				"Home, Vendor", "Home office renovation quote", "Site visit", "Ravi Kumar", today, "+91 99001 55620",
				"lakshmi@arka.example", "12 MG Road, Bengaluru",
				"Prefers WhatsApp. Quoted 6 weeks for carpentry. Asked for photos of the window wall."));
		this.contacts.create(owner, new ContactRequest(d6ago, "Dr. Meera Iyer", "Lakeside Dental", "Dentist", "Health",
				"Six-month check-up", "Appointment", null, null, "+91 80 4123 9900", null, "Lakeside Clinic, 2nd Floor",
				"Next check-up due in April."));
	}

	public void clear(UUID owner) {
		this.diary.deleteAll(owner);
		this.contacts.deleteAll(owner);
	}

	private void todo(UUID owner, LocalDate date, String text, boolean done, ReminderBody reminder, AlertBody alert) {
		UUID id = this.diary.addTodo(owner, date, text).id();
		if (done) {
			this.diary.updateTodo(owner, id, new UpdateTodoRequest(null, true));
		}
		if (reminder != null) {
			this.diary.setReminder(owner, id, reminder);
		}
		if (alert != null) {
			this.diary.setAlert(owner, id, alert);
		}
	}

	private void activity(UUID owner, LocalDate date, String time, String text, String category) {
		this.diary.addActivity(owner, date, new ActivityRequest(time, text, category));
	}

	private void memory(UUID owner, LocalDate date, String text, String mood, boolean pinned) {
		UUID id = this.diary.addMemory(owner, date, new CreateMemoryRequest(text, mood)).id();
		if (pinned) {
			this.diary.updateMemory(owner, id, new UpdateMemoryRequest(null, null, true));
		}
	}

}
