package com.cs7530.ChatApp.web;

import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import com.cs7530.ChatApp.limit.RateLimits;
import com.cs7530.ChatApp.model.ChatMessage;
import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.service.ChatHistoryService;
import com.cs7530.ChatApp.service.DecryptionService;
import com.cs7530.ChatApp.service.EncryptionService;
import com.cs7530.ChatApp.service.RoomService;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The real-time chat. Each open browser tab has one WebSocket "session" (a live connection).
 *
 * What happens:
 *  1. A logged-in user connects to ws://.../chat-app/ws/chat?room=1 (no login -> Spring Security refuses)
 *     -> we remember the session, send them the recent history, and tell everyone in that room "Alice joined".
 *  2. A user sends {"text": "Hi"}
 *     -> we ENCRYPT it (AES-GCM), save the encrypted copy in the database,
 *        and push the message to everyone in the SAME ROOM at once.
 *  3. A user closes the tab -> we forget the session and tell the room "Alice left".
 *
 * Messages between server and browser are small JSON objects with a "type":
 *   chat    : {"type":"chat", "sender":"Alice", "text":"Hi", "sentAt":"2026-12-14T16:30:00Z", "encrypted":"..."}
 *   history : {"type":"history", "messages":[ chat, chat, ... ]}
 *   system  : {"type":"system", "text":"Alice joined the chat", "online":2, "users":["Alice","Bob"]}
 *   error   : {"type":"error", "text":"Message is too long ..."}
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

	private static final Logger logger = LoggerFactory.getLogger(ChatWebSocketHandler.class);

	private static final int MAX_MESSAGE_LENGTH = 1000;
	private static final int HISTORY_COUNT = 50;  // how many old messages a new user sees
	private static final String NAME = "name";    // key for the user's name in the session

	private static final String ROOM_ID = "roomId"; // key for the room's id in the session

	// All connected users: session id -> session.
	// ConcurrentHashMap is safe when many users connect and leave at the same time.
	private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

	// One lock per room (room id -> lock), so busy rooms don't slow down other rooms.
	// The lock makes sure that "save + send to everyone" happens as ONE step.
	// Without it, if Alice and Bob send at the same moment, Alice could see A,B while Bob sees B,A,
	// and a user joining at that moment could get a message twice or miss it.
	// With it, everyone sees the same order, and it matches the saved history.
	private final Map<Long, Object> roomLocks = new ConcurrentHashMap<>();

	private final EncryptionService encryptionService;
	private final DecryptionService decryptionService;
	private final ChatHistoryService chatHistoryService;
	private final RoomService roomService;
	private final RateLimits limits;
	private final ObjectMapper objectMapper;  // turns Java maps into JSON text and back

	public ChatWebSocketHandler(EncryptionService encryptionService, DecryptionService decryptionService,
			ChatHistoryService chatHistoryService, RoomService roomService, RateLimits limits,
			ObjectMapper objectMapper) {
		this.encryptionService = encryptionService;
		this.decryptionService = decryptionService;
		this.chatHistoryService = chatHistoryService;
		this.roomService = roomService;
		this.limits = limits;
		this.objectMapper = objectMapper;
	}

	// ---------- 1. Someone connects ----------
	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws Exception {
		// The name comes from the LOGIN, never from the browser, so nobody can pretend to be someone else.
		Principal user = session.getPrincipal();
		if (user == null) {
			session.close(CloseStatus.POLICY_VIOLATION.withReason("Please log in."));
			return;
		}
		String name = user.getName();
		Room room = findRoom(session);
		if (room == null) {
			session.close(CloseStatus.POLICY_VIOLATION.withReason("Room not found."));
			return;
		}
		Long roomId = room.getId();
		session.getAttributes().put(NAME, name);
		session.getAttributes().put(ROOM_ID, roomId);

		// A plain WebSocketSession must not be used by two threads at once.
		// The decorator queues messages so several users can send to this person safely.
		WebSocketSession safeSession = new ConcurrentWebSocketSessionDecorator(session, 5_000, 512 * 1024);

		synchronized (lockFor(roomId)) {
			// Send the new user the recent history (decrypted), start sending them new messages,
			// then tell everyone they joined. Inside the lock, so no message is missed or doubled.
			List<Map<String, Object>> history = new ArrayList<>();
			for (ChatMessage message : chatHistoryService.findRecent(roomId, HISTORY_COUNT)) {
				history.add(chatPayload(message, decryptionService.decrypt(message.encryptedText())));
			}
			send(safeSession, Map.of("type", "history", "messages", history));
			sessions.put(session.getId(), safeSession);
			broadcast(roomId, systemPayload(roomId, name + " joined the chat"));
		}
		logger.info("{} joined room {} ({} connections in total)", name, room.getName(), sessions.size());
	}

	// ---------- 2. Someone sends a message ----------
	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage textMessage) throws Exception {
		WebSocketSession safeSession = sessions.get(session.getId());
		String name = (String) session.getAttributes().get(NAME);
		Long roomId = (Long) session.getAttributes().get(ROOM_ID);
		if (safeSession == null || name == null || roomId == null) {
			return;
		}

		// Counted per person, so opening more tabs doesn't give anyone more messages.
		if (!limits.messagesPerUser.tryUse(name)) {
			sendError(safeSession, "You are sending messages too fast. Please wait a few seconds.");
			return;
		}

		// Read {"text": "..."} from the browser.
		String text;
		try {
			JsonNode json = objectMapper.readTree(textMessage.getPayload());
			text = json.path("text").asString("").strip();  // Jackson 3 name (Jackson 2 called it asText)
		} catch (JacksonException e) {
			sendError(safeSession, "Could not read the message.");
			return;
		}
		if (text.isEmpty()) {
			return;  // nothing to send
		}
		if (text.length() > MAX_MESSAGE_LENGTH) {
			sendError(safeSession, "Message is too long (max " + MAX_MESSAGE_LENGTH + " characters).");
			return;
		}

		// Encrypt (slow part, done outside the lock so users don't wait for each other).
		String encrypted = encryptionService.encrypt(text);
		if (encrypted == null) {
			sendError(safeSession, "Could not encrypt the message.");
			return;
		}
		// Save only the encrypted copy, then send to everyone, as one step.
		synchronized (lockFor(roomId)) {
			ChatMessage saved;
			try {
				saved = chatHistoryService.save(roomId, name, encrypted);
			} catch (DataAccessException e) {
				logger.error("Could not save a message in room {}", roomId, e);
				sendError(safeSession, "Could not save the message. Please try again.");
				return;
			}
			broadcast(roomId, chatPayload(saved, text));
		}
	}

	// ---------- 3. Someone leaves ----------
	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
		String name = (String) session.getAttributes().get(NAME);
		Long roomId = (Long) session.getAttributes().get(ROOM_ID);
		if (name == null || roomId == null) {
			return;  // they never got into a room
		}
		synchronized (lockFor(roomId)) {
			WebSocketSession removed = sessions.remove(session.getId());
			if (removed == null) {
				return;
			}
			broadcast(roomId, systemPayload(roomId, name + " left the chat"));
		}
		logger.info("{} left room {} ({} connections in total)", name, roomId, sessions.size());
	}

	@Override
	public void handleTransportError(WebSocketSession session, Throwable exception) {
		logger.warn("Connection problem for session {}: {}", session.getId(), exception.getMessage());
	}

	// ---------- Helpers ----------

	/** Find the room from ?room=1 in the connection address. Returns null if there is no such room. */
	private Room findRoom(WebSocketSession session) {
		if (session.getUri() == null) {
			return null;
		}
		String id = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams().getFirst("room");
		try {
			return id == null ? null : roomService.findById(Long.valueOf(id)).orElse(null);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private Object lockFor(Long roomId) {
		return roomLocks.computeIfAbsent(roomId, id -> new Object());
	}

	/** Everyone who is connected to this room. */
	private List<WebSocketSession> sessionsIn(Long roomId) {
		return sessions.values().stream().filter(s -> roomId.equals(s.getAttributes().get(ROOM_ID))).toList();
	}

	private Map<String, Object> chatPayload(ChatMessage message, String plainText) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("type", "chat");
		payload.put("sender", message.sender());
		payload.put("text", plainText == null ? "[could not decrypt this message]" : plainText);
		payload.put("sentAt", message.sentAt().toString());  // ISO format in UTC, e.g. 2026-12-14T16:30:00Z
		payload.put("encrypted", message.encryptedText());   // what is actually stored (shown on hover)
		return payload;
	}

	private Map<String, Object> systemPayload(Long roomId, String text) {
		List<String> users = sessionsIn(roomId).stream()
				.map(s -> (String) s.getAttributes().get(NAME))
				.distinct()  // one person with two open tabs is listed once
				.sorted(String.CASE_INSENSITIVE_ORDER)
				.toList();
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("type", "system");
		payload.put("text", text);
		payload.put("online", users.size());
		payload.put("users", users);
		return payload;
	}

	private void sendError(WebSocketSession session, String text) {
		send(session, Map.of("type", "error", "text", text));
	}

	/** Send one JSON message to everyone in a room. */
	private void broadcast(Long roomId, Map<String, Object> payload) {
		for (WebSocketSession session : sessionsIn(roomId)) {
			send(session, payload);
		}
	}

	/** Send one JSON message to one user. A failure for one user must not stop the others. */
	private void send(WebSocketSession session, Map<String, Object> payload) {
		if (!session.isOpen()) {
			return;
		}
		try {
			session.sendMessage(new TextMessage(objectMapper.writeValueAsString(payload)));
		} catch (Exception e) {
			if (session.isOpen()) {
				logger.warn("Could not send to session {}: {}", session.getId(), e.getMessage());
			} else {
				// The user just disconnected while we were sending: normal, not a problem.
				logger.debug("Session {} closed while sending", session.getId());
			}
		}
	}
}
