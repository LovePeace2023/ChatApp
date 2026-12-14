package com.cs7530.ChatApp.model;

import java.time.Instant;

/**
 * One chat message in the history.
 *
 * A "record" is a short way to write a class that only holds data.
 * Java creates the constructor, getters (sender(), encryptedText(), sentAt()),
 * equals(), hashCode() and toString() for us.
 *
 * We keep the message ENCRYPTED, so the plain text is never stored.
 * It is only decrypted when it is shown (chat history, PDF).
 *
 * sentAt is an Instant: one exact moment in time, the same everywhere in the world.
 * It is turned into the user's LOCAL time only when we show it
 * (for example 15:00 UTC = 10:00 in New York).
 */
public record ChatMessage(String sender, String encryptedText, Instant sentAt) {
}
