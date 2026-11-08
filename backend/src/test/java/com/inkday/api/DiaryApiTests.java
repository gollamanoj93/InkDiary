package com.inkday.api;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpSession;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DiaryApiTests extends ApiTestSupport {

	@Test
	void newAccountsStartWithExampleEntries() throws Exception {
		MockHttpSession session = signUp();
		String today = LocalDate.now().toString();
		this.mvc.perform(get("/api/auth/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sampleData").value(true));
		this.mvc.perform(get("/api/diary/" + today).session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.entries['" + today + "'].todos", hasSize(4)))
			.andExpect(jsonPath("$.entries['" + today + "'].memories", hasSize(2)));
		this.mvc.perform(get("/api/contacts").session(session)).andExpect(jsonPath("$", hasSize(3)));

		this.mvc.perform(delete("/api/account/data").session(session).with(csrf()))
			.andExpect(jsonPath("$.sampleData").value(false));
		this.mvc.perform(get("/api/contacts").session(session)).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void accountsCanStartWithoutExamples() throws Exception {
		MockHttpSession session = (MockHttpSession) this.mvc.perform(json(post("/api/auth/register"), """
				{"email":"blank-%s@example.com","password":"correct horse battery","displayName":"Blank","sampleData":false}"""
				.formatted(java.util.UUID.randomUUID())).with(csrf()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.sampleData").value(false))
			.andReturn().getRequest().getSession(false);
		this.mvc.perform(get("/api/contacts").session(session)).andExpect(jsonPath("$", hasSize(0)));
		this.mvc.perform(get("/api/diary/" + LocalDate.now()).session(session)).andExpect(jsonPath("$.entries").isEmpty());
	}

	@Test
	void todoLifecycleWithReminderAndAlert() throws Exception {
		MockHttpSession session = signUp();
		this.mvc.perform(delete("/api/account/data").session(session).with(csrf()));
		String created = this.mvc.perform(json(post("/api/diary/2030-01-07/todos"), "{\"text\":\"  Water the plants \"}")
				.session(session).with(csrf()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.text").value("Water the plants"))
			.andExpect(jsonPath("$.entryDate").value("2030-01-07"))
			.andReturn().getResponse().getContentAsString();
		String id = created.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

		this.mvc.perform(json(put("/api/todos/" + id + "/reminder"), "{\"time\":\"08:15\",\"repeat\":\"weekdays\"}")
				.session(session).with(csrf()))
			.andExpect(jsonPath("$.reminder.time").value("08:15"))
			.andExpect(jsonPath("$.reminder.repeat").value("weekdays"));
		this.mvc.perform(json(put("/api/todos/" + id + "/alert"), "{\"date\":\"2030-01-09\",\"time\":\"09:00\",\"before\":\"1d\"}")
				.session(session).with(csrf()))
			.andExpect(jsonPath("$.alert.before").value("1d"));

		// 2030-01-08 is a Tuesday: the weekday reminder repeats and the alert (1 day before 9 Jan) notifies.
		this.mvc.perform(get("/api/reminders/due").param("date", "2030-01-08").session(session))
			.andExpect(jsonPath("$.reminders[*].id", hasItem(id)))
			.andExpect(jsonPath("$.alerts[*].id", hasItem(id)));
		// 2030-01-12 is a Saturday: no weekday reminder.
		this.mvc.perform(get("/api/reminders/due").param("date", "2030-01-12").session(session))
			.andExpect(jsonPath("$.reminders", hasSize(0)));

		this.mvc.perform(json(patch("/api/todos/" + id), "{\"done\":true}").session(session).with(csrf()))
			.andExpect(jsonPath("$.done").value(true));
		this.mvc.perform(get("/api/diary").param("from", "2030-01-01").param("to", "2030-01-31").session(session))
			.andExpect(jsonPath("$.alerts", hasSize(1)))
			.andExpect(jsonPath("$.repeatingReminders", hasSize(1)));
		this.mvc.perform(delete("/api/todos/" + id).session(session).with(csrf())).andExpect(status().isNoContent());
		this.mvc.perform(get("/api/todos/" + id).session(session)).andExpect(status().isNotFound());
	}

	@Test
	void invalidInputIsExplainedPerField() throws Exception {
		MockHttpSession session = signUp();
		this.mvc.perform(json(post("/api/diary/2030-01-07/activities"), "{\"time\":\"25:99\",\"text\":\"\",\"category\":\"Work\"}")
				.session(session).with(csrf()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.time").exists())
			.andExpect(jsonPath("$.errors.text").exists());
		this.mvc.perform(json(put("/api/todos/00000000-0000-0000-0000-000000000000/reminder"), "{\"time\":\"08:00\",\"repeat\":\"hourly\"}")
				.session(session).with(csrf()))
			.andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/diary").param("from", "2030-01-01").param("to", "2030-06-01").session(session))
			.andExpect(status().isBadRequest());
	}

	@Test
	void contactsCanBeCreatedUpdatedSearchedAndDeleted() throws Exception {
		MockHttpSession session = signUp();
		this.mvc.perform(delete("/api/account/data").session(session).with(csrf()));
		String created = this.mvc.perform(json(post("/api/contacts"), """
				{"linkedDate":"2030-01-07","name":"Asha Rao","company":"Monsoon_Labs","purpose":"Podcast guest",
				 "phone":"+91 98000 11111","email":"asha@example.com","followUp":"2030-01-14"}""").session(session).with(csrf()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.role").value(""))
			.andReturn().getResponse().getContentAsString();
		String id = created.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

		this.mvc.perform(get("/api/contacts").param("q", "monsoon_").session(session)).andExpect(jsonPath("$", hasSize(1)));
		this.mvc.perform(get("/api/contacts").param("q", "%").session(session)).andExpect(jsonPath("$", hasSize(0)));
		this.mvc.perform(get("/api/contacts").param("linkedDate", "2030-01-07").session(session)).andExpect(jsonPath("$", hasSize(1)));

		this.mvc.perform(json(put("/api/contacts/" + id), """
				{"linkedDate":"2030-01-07","name":"Asha Rao","purpose":"Podcast guest","role":"Host"}""").session(session).with(csrf()))
			.andExpect(jsonPath("$.role").value("Host"))
			.andExpect(jsonPath("$.company").value(""));
		this.mvc.perform(json(put("/api/contacts/" + id), """
				{"linkedDate":"2030-01-07","name":"Asha Rao","purpose":"Podcast guest","followUp":"2029-12-01"}""").session(session).with(csrf()))
			.andExpect(status().isBadRequest());
		this.mvc.perform(json(post("/api/contacts"), """
				{"linkedDate":"2030-01-07","name":"Bad","purpose":"x","email":"not-an-email","phone":"<script>"}""").session(session).with(csrf()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.email").exists())
			.andExpect(jsonPath("$.errors.phone").exists());

		this.mvc.perform(delete("/api/contacts/" + id).session(session).with(csrf())).andExpect(status().isNoContent());
	}

}
