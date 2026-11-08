package com.inkday.api.diary;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "todos")
public class Todo {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID ownerId;

	@Column(nullable = false)
	private LocalDate entryDate;

	@Column(nullable = false)
	private String title;

	@Column(nullable = false)
	private boolean done;

	private LocalTime reminderTime;

	@Convert(converter = RepeatRule.DbConverter.class)
	private RepeatRule reminderRepeat;

	private LocalDate alertDate;

	private LocalTime alertTime;

	@Convert(converter = AlertLead.DbConverter.class)
	private AlertLead alertLead;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected Todo() {
	}

	public Todo(UUID ownerId, LocalDate entryDate, String title) {
		this.ownerId = ownerId;
		this.entryDate = entryDate;
		this.title = title;
		this.createdAt = Instant.now();
	}

	public UUID getId() {
		return this.id;
	}

	public LocalDate getEntryDate() {
		return this.entryDate;
	}

	public String getTitle() {
		return this.title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public boolean isDone() {
		return this.done;
	}

	public void setDone(boolean done) {
		this.done = done;
	}

	public boolean hasReminder() {
		return this.reminderTime != null;
	}

	public LocalTime getReminderTime() {
		return this.reminderTime;
	}

	public RepeatRule getReminderRepeat() {
		return this.reminderRepeat;
	}

	public void setReminder(LocalTime time, RepeatRule repeat) {
		this.reminderTime = time;
		this.reminderRepeat = time == null ? null : repeat;
	}

	public boolean hasAlert() {
		return this.alertDate != null;
	}

	public LocalDate getAlertDate() {
		return this.alertDate;
	}

	public LocalTime getAlertTime() {
		return this.alertTime;
	}

	public AlertLead getAlertLead() {
		return this.alertLead;
	}

	public void setAlert(LocalDate date, LocalTime time, AlertLead lead) {
		this.alertDate = date;
		this.alertTime = date == null ? null : time;
		this.alertLead = date == null ? null : lead;
	}

	/** Whether this to-do's reminder goes off on the given day. */
	boolean remindsOn(LocalDate day) {
		if (!hasReminder() || day.isBefore(this.entryDate)) {
			return false;
		}
		return day.equals(this.entryDate) || this.reminderRepeat.repeatsOn(day);
	}

	/** When the user should be notified about the calendar alert (alert time minus lead time). */
	LocalDateTime alertNotifiesAt() {
		return LocalDateTime.of(this.alertDate, this.alertTime).minus(this.alertLead.duration());
	}

}
