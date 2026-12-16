package com.cs7530.ChatApp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.cs7530.ChatApp.repository.MessageRepository;
import com.cs7530.ChatApp.repository.UserRepository;

/** Tests creating an account, logging in, and that private pages need a login. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountTest {

	private static final String PASSWORD = "correct-horse";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private MessageRepository messages;

	@BeforeEach
	void startWithNoAccounts() {
		messages.deleteAll(); // messages point to users (foreign key), so they must go first
		users.deleteAll();
	}

	@Test
	void registerThenLogIn() throws Exception {
		register("Alice", PASSWORD).andExpect(status().isCreated());
		logIn("alice", PASSWORD).andExpect(status().isNoContent());
		logIn("ALICE", PASSWORD).andExpect(status().isNoContent()); // upper/lower case doesn't matter
	}

	@Test
	void passwordIsSavedOnlyAsABcryptHash() throws Exception {
		register("alice", PASSWORD).andExpect(status().isCreated());
		String saved = users.findByUsername("alice").orElseThrow().getPasswordHash();
		assertThat(saved).startsWith("$2").hasSize(60).doesNotContain(PASSWORD);
	}

	@Test
	void wrongPasswordAndUnknownUserGetTheSameAnswer() throws Exception {
		register("alice", PASSWORD).andExpect(status().isCreated());
		logIn("alice", "wrong-password").andExpect(status().isUnauthorized());
		logIn("nobody", PASSWORD).andExpect(status().isUnauthorized());
	}

	@Test
	void usernameCanOnlyBeUsedOnce() throws Exception {
		register("alice", PASSWORD).andExpect(status().isCreated());
		register("ALICE", "another-password").andExpect(status().isConflict());
		logIn("alice", PASSWORD).andExpect(status().isNoContent()); // the first account is unchanged
	}

	@Test
	void badUsernamesAndPasswordsAreRejected() throws Exception {
		register("al", PASSWORD).andExpect(status().isBadRequest());
		register("alice smith", PASSWORD).andExpect(status().isBadRequest());
		register("<script>", PASSWORD).andExpect(status().isBadRequest());
		register("alice", "short").andExpect(status().isBadRequest());
		register("alice", "x".repeat(73)).andExpect(status().isBadRequest());
		assertThat(users.count()).isZero();
	}

	@Test
	void privateAddressesNeedALogin() throws Exception {
		mockMvc.perform(get("/rooms/1/history/pdf")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/me")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/rooms")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/rooms").param("name", "my-room").with(csrf())).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/index.html").header("Accept", "text/html")).andExpect(redirectedUrl("/login.html"));
	}

	@Test
	void oldDecryptAddressIsGone() throws Exception {
		mockMvc.perform(post("/receive-message").param("message", "x").with(csrf()).with(user("alice")))
				.andExpect(status().is4xxClientError());
	}

	@Test
	void loginPagesArePublic() throws Exception {
		for (String page : new String[] { "/login.html", "/register.html", "/auth.js", "/auth.css" }) {
			mockMvc.perform(get(page)).andExpect(status().isOk());
		}
	}

	@Test
	void postWithoutACsrfTokenIsRefused() throws Exception {
		mockMvc.perform(post("/register").param("username", "alice").param("password", PASSWORD))
				.andExpect(status().isForbidden());
	}

	@Test
	void meReturnsTheLoggedInUser() throws Exception {
		mockMvc.perform(get("/me").with(user("alice"))).andExpect(jsonPath("$.username").value("alice"));
	}

	private ResultActions register(String username, String password) throws Exception {
		return mockMvc.perform(post("/register").param("username", username).param("password", password).with(csrf()));
	}

	private ResultActions logIn(String username, String password) throws Exception {
		return mockMvc.perform(post("/login").param("username", username).param("password", password).with(csrf()));
	}
}
