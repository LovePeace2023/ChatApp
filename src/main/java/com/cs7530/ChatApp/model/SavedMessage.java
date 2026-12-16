package com.cs7530.ChatApp.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One row in the "messages" table.
 *
 * @ManyToOne means: many messages belong to one room, and many messages belong to one sender.
 * In the table, each one is a foreign key column (room_id, sender_id).
 *
 * We use this class to SAVE messages. To READ them we use the small ChatMessage record,
 * which has only what the page and the PDF need.
 */
@Entity
@Table(name = "messages")
public class SavedMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false) // LAZY: don't load the room unless we ask for it
	@JoinColumn(name = "room_id")
	private Room room;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "sender_id")
	private AppUser sender;

	@Column(nullable = false, length = 4100)
	private String encryptedText;

	@Column(nullable = false)
	private Instant sentAt;

	protected SavedMessage() {
	}

	public SavedMessage(Room room, AppUser sender, String encryptedText, Instant sentAt) {
		this.room = room;
		this.sender = sender;
		this.encryptedText = encryptedText;
		this.sentAt = sentAt;
	}
}
