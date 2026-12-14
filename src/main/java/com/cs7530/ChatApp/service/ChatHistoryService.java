package com.cs7530.ChatApp.service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Service;

import com.cs7530.ChatApp.model.ChatMessage;

/**
 * Keeps the chat history in memory (a simple list).
 *
 * Note: memory is cleared when the app restarts. To keep history for good,
 * this list could be replaced by a database table (for example H2 or MySQL).
 */
@Service
public class ChatHistoryService {

	// CopyOnWriteArrayList is a list that is safe when several users
	// (several threads) use it at the same time.
	private final List<ChatMessage> messages = new CopyOnWriteArrayList<>();

	/** Save one encrypted message with the sender's name and the current time. */
	public ChatMessage save(String sender, String encryptedText) {
		ChatMessage message = new ChatMessage(sender, encryptedText, Instant.now());
		messages.add(message);
		return message;
	}

	/** Return a read-only copy of all messages, oldest first. */
	public List<ChatMessage> findAll() {
		return List.copyOf(messages);
	}

	/** Return the newest "count" messages, oldest first (shown to people who just joined). */
	public List<ChatMessage> findRecent(int count) {
		List<ChatMessage> all = findAll();
		return all.subList(Math.max(0, all.size() - count), all.size());
	}

	/**
	 * Return the messages sent between two moments, oldest first.
	 * Both ends are INCLUDED. A null end means "no limit on that side".
	 *
	 * (In SQL this would be: WHERE sent_at >= :from AND sent_at <= :to)
	 */
	public List<ChatMessage> findBetween(Instant from, Instant to) {
		return messages.stream()
				.filter(m -> from == null || !m.sentAt().isBefore(from))
				.filter(m -> to == null || !m.sentAt().isAfter(to))
				.toList();
	}
}
