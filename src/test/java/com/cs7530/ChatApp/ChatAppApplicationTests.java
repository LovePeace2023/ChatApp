package com.cs7530.ChatApp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Checks that the whole Spring application can start (all beans can be created). */
@SpringBootTest
@ActiveProfiles("test")
class ChatAppApplicationTests {

	@Test
	void contextLoads() {
	}

}
