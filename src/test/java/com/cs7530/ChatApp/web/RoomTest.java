package com.cs7530.ChatApp.web;

import static org.hamcrest.Matchers.hasItems;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Tests listing and creating chat rooms. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional // undo all database changes after each test
@WithMockUser("alice")
class RoomTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void newRoomAppearsInTheListNextToGeneral() throws Exception {
		create("Java-Help").andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("java-help"));

		mockMvc.perform(get("/rooms"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].name", hasItems("general", "java-help")));
	}

	@Test
	void roomNameCanOnlyBeUsedOnce() throws Exception {
		create("GENERAL").andExpect(status().isConflict());
	}

	@Test
	void badNamesAreRejected() throws Exception {
		create("ab").andExpect(status().isBadRequest());
		create("two words").andExpect(status().isBadRequest());
		create("x".repeat(31)).andExpect(status().isBadRequest());
	}

	private ResultActions create(String name) throws Exception {
		return mockMvc.perform(post("/rooms").param("name", name).with(csrf()));
	}
}
