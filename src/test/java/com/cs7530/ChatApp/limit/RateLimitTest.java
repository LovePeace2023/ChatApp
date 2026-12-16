package com.cs7530.ChatApp.limit;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Tests the limits on the real addresses, with low numbers. Each test uses its own internet address. */
@SpringBootTest(properties = { "chat.limits.login-per-user=3", "chat.limits.login-per-address=6",
		"chat.limits.register-per-address=2", "chat.limits.rooms-per-user=2" })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RateLimitTest {

	private static final String PASSWORD = "correct-horse";

	@Autowired
	private MockMvc mockMvc;

	@Test
	void tooManyWrongPasswordsBlockEvenTheRightOne() throws Exception {
		register("limit_alice", "10.0.0.1").andExpect(status().isCreated());
		logIn("limit_alice", "wrong-password", "10.0.0.1").andExpect(status().isUnauthorized());
		logIn("LIMIT_ALICE", "wrong-password", "10.0.0.1").andExpect(status().isUnauthorized());
		logIn(" limit_alice ", "wrong-password", "10.0.0.1").andExpect(status().isUnauthorized());

		logIn("limit_alice", PASSWORD, "10.0.0.1").andExpect(status().isTooManyRequests())
				.andExpect(content().string("Too many login attempts. Please wait 15 minutes and try again."));

		// The real Alice, at another address, is not locked out.
		logIn("limit_alice", PASSWORD, "10.0.0.2").andExpect(status().isNoContent());
	}

	@Test
	void correctLoginForgetsEarlierMistakes() throws Exception {
		register("limit_bob", "10.0.0.3").andExpect(status().isCreated());
		logIn("limit_bob", "wrong-password", "10.0.0.3").andExpect(status().isUnauthorized());
		logIn("limit_bob", "wrong-password", "10.0.0.3").andExpect(status().isUnauthorized());
		logIn("limit_bob", PASSWORD, "10.0.0.3").andExpect(status().isNoContent());
		logIn("limit_bob", "wrong-password", "10.0.0.3").andExpect(status().isUnauthorized());
		logIn("limit_bob", PASSWORD, "10.0.0.3").andExpect(status().isNoContent());
	}

	@Test
	void tryingManyUsernamesFromOneAddressIsBlocked() throws Exception {
		for (int i = 1; i <= 6; i++) {
			logIn("person" + i, PASSWORD, "10.0.0.4").andExpect(status().isUnauthorized());
		}
		logIn("person7", PASSWORD, "10.0.0.4").andExpect(status().isTooManyRequests());
	}

	@Test
	void tooManyNewAccountsAreBlocked() throws Exception {
		register("limit_c1", "10.0.0.5").andExpect(status().isCreated());
		register("limit_c2", "10.0.0.5").andExpect(status().isCreated());
		register("limit_c3", "10.0.0.5").andExpect(status().isTooManyRequests());
	}

	@Test
	void tooManyNewRoomsAreBlocked() throws Exception {
		createRoom("limit-room-1", "dave").andExpect(status().isCreated());
		createRoom("limit-room-2", "dave").andExpect(status().isCreated());
		createRoom("limit-room-3", "dave").andExpect(status().isTooManyRequests());
		createRoom("limit-room-3", "erin").andExpect(status().isCreated()); // other people are not affected
	}

	private ResultActions register(String username, String address) throws Exception {
		return mockMvc.perform(post("/register").param("username", username).param("password", PASSWORD)
				.remoteAddress(address).with(csrf()));
	}

	private ResultActions logIn(String username, String password, String address) throws Exception {
		return mockMvc.perform(post("/login").param("username", username).param("password", password)
				.remoteAddress(address).with(csrf()));
	}

	private ResultActions createRoom(String name, String username) throws Exception {
		return mockMvc.perform(post("/rooms").param("name", name).with(user(username)).with(csrf()));
	}
}
