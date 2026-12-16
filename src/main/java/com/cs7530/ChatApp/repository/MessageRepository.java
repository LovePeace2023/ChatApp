package com.cs7530.ChatApp.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.cs7530.ChatApp.model.ChatMessage;
import com.cs7530.ChatApp.model.SavedMessage;

/**
 * Reads and writes the "messages" table.
 *
 * These queries are JPQL: like SQL, but with class and field names instead of table and column names.
 * "JOIN m.sender u" joins the users table, so one query gets the messages AND the sender names.
 */
public interface MessageRepository extends JpaRepository<SavedMessage, Long> {

	/** The newest messages in a room, newest first. "limit" is how many we want. */
	@Query("""
			SELECT new com.cs7530.ChatApp.model.ChatMessage(u.username, m.encryptedText, m.sentAt)
			FROM SavedMessage m JOIN m.sender u
			WHERE m.room.id = :roomId
			ORDER BY m.sentAt DESC, m.id DESC
			""")
	List<ChatMessage> findNewest(Long roomId, Limit limit);

	/** Messages in a room between two moments (both included), oldest first. */
	@Query("""
			SELECT new com.cs7530.ChatApp.model.ChatMessage(u.username, m.encryptedText, m.sentAt)
			FROM SavedMessage m JOIN m.sender u
			WHERE m.room.id = :roomId AND m.sentAt BETWEEN :from AND :to
			ORDER BY m.sentAt, m.id
			""")
	List<ChatMessage> findBetween(Long roomId, Instant from, Instant to);
}
