package com.cs7530.ChatApp.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.cs7530.ChatApp.model.ChatMessage;

class ChatHistoryServiceTest {

	private final ChatHistoryService history = new ChatHistoryService();

	@Test
	void findRecentReturnsTheNewestMessagesOldestFirst() {
		for (int i = 1; i <= 5; i++) {
			history.save("Alice", "encrypted-" + i);
		}

		List<String> recent = history.findRecent(3).stream().map(ChatMessage::encryptedText).toList();

		assertThat(recent).containsExactly("encrypted-3", "encrypted-4", "encrypted-5");
		assertThat(history.findRecent(10)).hasSize(5);
	}

	@Test
	void findBetweenIncludesBothEnds() throws InterruptedException {
		// Small pauses so each message gets a different time.
		ChatMessage first = history.save("Alice", "a");
		Thread.sleep(5);
		ChatMessage second = history.save("Bob", "b");
		Thread.sleep(5);
		ChatMessage third = history.save("Carol", "c");

		assertThat(history.findBetween(first.sentAt(), second.sentAt())).containsExactly(first, second);
		assertThat(history.findBetween(second.sentAt(), null)).containsExactly(second, third);
		assertThat(history.findBetween(null, null)).containsExactly(first, second, third);
	}

	@Test
	void findBetweenWithNoMatchesIsEmpty() {
		history.save("Alice", "a");
		Instant future = Instant.now().plusSeconds(3600);

		assertThat(history.findBetween(future, future.plusSeconds(60))).isEmpty();
	}
}
