package com.cs7530.ChatApp.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.cs7530.ChatApp.model.AppUser;
import com.cs7530.ChatApp.model.ChatMessage;
import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.repository.RoomRepository;
import com.cs7530.ChatApp.repository.UserRepository;

/** Saves messages in a real (in-memory) database and reads them back. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional // undo all database changes after each test
class ChatHistoryServiceTest {

	@Autowired
	private ChatHistoryService history;

	@Autowired
	private RoomRepository rooms;

	@Autowired
	private UserRepository users;

	private Long roomId;

	@BeforeEach
	void createRoomAndUser() {
		users.save(new AppUser("history_alice", "not-a-real-hash"));
		roomId = rooms.save(new Room("history-test")).getId();
	}

	private ChatMessage save(String encryptedText) {
		return history.save(roomId, "history_alice", encryptedText);
	}

	@Test
	void findRecentReturnsTheNewestMessagesOldestFirst() {
		for (int i = 1; i <= 5; i++) {
			save("encrypted-" + i);
		}

		List<String> recent = history.findRecent(roomId, 3).stream().map(ChatMessage::encryptedText).toList();

		assertThat(recent).containsExactly("encrypted-3", "encrypted-4", "encrypted-5");
		assertThat(history.findRecent(roomId, 10)).hasSize(5);
	}

	@Test
	void findBetweenIncludesBothEnds() throws InterruptedException {
		// Small pauses so each message gets a different time.
		ChatMessage first = save("a");
		Thread.sleep(5);
		ChatMessage second = save("b");
		Thread.sleep(5);
		ChatMessage third = save("c");

		assertThat(history.findBetween(roomId, first.sentAt(), second.sentAt())).containsExactly(first, second);
		assertThat(history.findBetween(roomId, second.sentAt(), null)).containsExactly(second, third);
		assertThat(history.findBetween(roomId, null, null)).containsExactly(first, second, third);
	}

	@Test
	void findBetweenWithNoMatchesIsEmpty() {
		save("a");
		Instant future = Instant.now().plusSeconds(3600);

		assertThat(history.findBetween(roomId, future, future.plusSeconds(60))).isEmpty();
	}

	@Test
	void eachRoomHasItsOwnHistory() {
		save("a");
		Long otherRoomId = rooms.save(new Room("history-test-2")).getId();

		assertThat(history.findRecent(otherRoomId, 10)).isEmpty();
	}
}
