package com.cs7530.ChatApp.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cs7530.ChatApp.model.AppUser;
import com.cs7530.ChatApp.model.ChatMessage;
import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.model.SavedMessage;
import com.cs7530.ChatApp.repository.MessageRepository;
import com.cs7530.ChatApp.repository.RoomRepository;
import com.cs7530.ChatApp.repository.UserRepository;

/** Saves and finds chat messages in the database, so the history survives a restart. */
@Service
public class ChatHistoryService {

	// The earliest and latest times we search for. Used when the user leaves a time box empty.
	private static final Instant EARLIEST = Instant.parse("1970-01-02T00:00:00Z");
	private static final Instant LATEST = Instant.parse("9999-12-30T00:00:00Z");

	private final MessageRepository messageRepository;
	private final RoomRepository roomRepository;
	private final UserRepository userRepository;

	public ChatHistoryService(MessageRepository messageRepository, RoomRepository roomRepository,
			UserRepository userRepository) {
		this.messageRepository = messageRepository;
		this.roomRepository = roomRepository;
		this.userRepository = userRepository;
	}

	/**
	 * Save one encrypted message with the current time.
	 *
	 * @Transactional: the database steps in this method all work, or none of them do.
	 */
	@Transactional
	public ChatMessage save(Long roomId, String username, String encryptedText) {
		Room room = roomRepository.findById(roomId).orElseThrow();
		AppUser sender = userRepository.findByUsername(username).orElseThrow();
		// The database keeps 6 digits after the second, so we cut the time to the same size.
		Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

		messageRepository.save(new SavedMessage(room, sender, encryptedText, now));
		return new ChatMessage(sender.getUsername(), encryptedText, now);
	}

	/** Return the newest "count" messages in a room, oldest first (shown to people who just joined). */
	public List<ChatMessage> findRecent(Long roomId, int count) {
		return messageRepository.findNewest(roomId, Limit.of(count)).reversed();
	}

	/**
	 * Return a room's messages sent between two moments, oldest first.
	 * Both ends are INCLUDED. A null end means "no limit on that side".
	 */
	public List<ChatMessage> findBetween(Long roomId, Instant from, Instant to) {
		return messageRepository.findBetween(roomId, keepInRange(from, EARLIEST), keepInRange(to, LATEST));
	}

	/** Databases can't store times like the year 999999, so very early or late times are moved into range. */
	private static Instant keepInRange(Instant time, Instant ifNull) {
		if (time == null) {
			return ifNull;
		}
		if (time.isBefore(EARLIEST)) {
			return EARLIEST;
		}
		return time.isAfter(LATEST) ? LATEST : time;
	}
}
