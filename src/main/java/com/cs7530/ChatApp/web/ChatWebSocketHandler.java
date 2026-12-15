package com.cs7530.ChatApp.web;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import com.cs7530.ChatApp.model.ChatMessage;
import com.cs7530.ChatApp.service.ChatHistoryService;
import com.cs7530.ChatApp.service.DecryptionService;
import com.cs7530.ChatApp.service.EncryptionService;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The real-time chat. Each open browser tab has one WebSocket "session" (a live connection).
 *
 * What happens:
 *  1. A user connects to ws://.../chat-app/ws/chat?name=Alice
 *     -> we remember the session, send them the recent history, and tell everyone "Alice joined".
 *  2. A user sends {"text": "Hi"}
 *     -> we ENCRYPT it (AES-GCM), save the encrypted copy in the history,
 *        and push the message to EVERY connected user at once.
 *  3. A user closes the tab -> we forget the session and tell everyone "Alice left".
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

	private static final int MAX_NAME_LENGTH = 30;
	private static final int MAX_MESSAGE_LENGTH = 1000;
	private static final int HISTORY_COUNT = 50;  // how many old messages a new user sees
	private static final String NAME = "name";    // key for the user's name in the session

	// All connected users: session id -> session.
	// ConcurrentHashMap is safe when many users connect and leave at the same time.
	private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

	// Lock so that "save + send to everyone" happens as ONE step.
	// Without it, if Alice and Bob send at the same moment, Alice could see A,B while Bob sees B,A,
	// and a user joining at that moment could get a message twice or miss it.
	// With it, everyone sees the same order, and it matches the saved history.
	private final Object chatLock = new Object();

	private final EncryptionService encryptionService;
	private final DecryptionService decryptionService;
	private final ChatHistoryService chatHistoryService;
	private final ObjectMapper objectMapper;  // turns Java maps into JSON text and back

	public ChatWebSocketHandler(EncryptionService encryptionService, DecryptionService decryptionService,
			ChatHistoryService chatHistoryService, ObjectMapper objectMapper) {
		this.encryptionService = encryptionService;
		this.decryptionService = decryptionService;
		this.chatHistoryService = chatHistoryService;
		this.objectMapper = objectMapper;
	}

	// ---------- 1. Someone connects ----------
	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws Exception {
		String name = readName(session);
		if (name == null) {
			session.close(CloseStatus.POLICY_VIOLATION.withReason("Please enter a name (1-" + MAX_NAME_LENGTH + " characters)."));
			return;
		}
		session.getAttributes().put(NAME, name);

		// A plain WebSocketSession must not be used by two threads at once.
		// The decorator queues messages so several users can send to this person safely.
		WebSocketSession safeSession = new ConcurrentWebSocketSessionDecorator(session, 5_000, 512 * 1024);

		synchronized (chatLock) {
			// Send the new user the recent history (decrypted), start sending them new messages,
			// then tell everyone they joined. Inside the lock, so no message is missed or doubled.
			List<Map<String, Object>> history = new ArrayList<>();
			for (ChatMessage message : chatHistoryService.findRecent(HISTORY_COUNT)) {
				history.add(chatPayload(message, decryptionService.decrypt(message.encryptedText())));
			}
			send(safeSession, Map.of("type", "history", "messages", history));
			sessions.put(session.getId(), safeSession);
			broadcast(systemPayload(name + " joined the chat"));
		}
		logger.info("{} joined ({} online)", name, sessions.size());
	}

	// ---------- 2. Someone sends a message ----------
	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage textMessage) throws Exception {
		WebSocketSession safeSession = sessions.get(session.getId());
		String name = (String) session.getAttributes().get(NAME);
		if (safeSession == null || name == null) {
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
		synchronized (chatLock) {
			ChatMessage saved = chatHistoryService.save(name, encrypted);
			broadcast(chatPayload(saved, text));
		}
	}

	// ---------- 3. Someone leaves ----------
	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
		String name = (String) session.getAttributes().get(NAME);
		synchronized (chatLock) {
			WebSocketSession removed = sessions.remove(session.getId());
			if (removed == null || name == null) {
				return;
			}
			broadcast(systemPayload(name + " left the chat"));
		}
		logger.info("{} left ({} online)", name, sessions.size());
	}

	@Override
	public void handleTransportError(WebSocketSession session, Throwable exception) {
		logger.warn("Connection problem for session {}: {}", session.getId(), exception.getMessage());
	}

	// ---------- Helpers ----------

	/** Read and check ?name=... from the connection address. Returns null if it's not valid. */
	private String readName(WebSocketSession session) {
		if (session.getUri() == null) {
			return null;
		}
		String raw = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams().getFirst(NAME);
		if (raw == null) {
			return null;
		}
		String name = URLDecoder.decode(raw, StandardCharsets.UTF_8).strip();
		boolean hasControlChars = name.chars().anyMatch(Character::isISOControl);
		if (name.isEmpty() || name.length() > MAX_NAME_LENGTH || hasControlChars) {
			return null;
		}
		return name;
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

	private Map<String, Object> systemPayload(String text) {
		List<String> users = sessions.values().stream()
				.map(s -> (String) s.getAttributes().get(NAME))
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

	/** Send one JSON message to every connected user. */
	private void broadcast(Map<String, Object> payload) {
		for (WebSocketSession session : sessions.values()) {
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
