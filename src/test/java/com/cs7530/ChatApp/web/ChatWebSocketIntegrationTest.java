package com.cs7530.ChatApp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.cs7530.ChatApp.model.ChatMessage;
import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.repository.RoomRepository;
import com.cs7530.ChatApp.service.ChatHistoryService;
import com.cs7530.ChatApp.service.DecryptionService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Starts the real app on a random port and talks to it with real WebSocket clients
 * (Java's built-in java.net.http.WebSocket), like browsers would.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "chat.limits.messages-per-user=10")
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class ChatWebSocketIntegrationTest {

	private static final Duration WAIT = Duration.ofSeconds(5);

	@LocalServerPort
	private int port;

	@Autowired
	private ChatHistoryService history;

	@Autowired
	private DecryptionService decryption;

	@Autowired
	private RoomRepository rooms;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void messageReachesEveryoneIsStoredEncryptedAndNeverLogged(CapturedOutput output) throws Exception {
		TestClient alice = connect("Alice");
		TestClient bob = connect("Bob");
		alice.next("history");
		bob.next("history");
		alice.waitForSystem("bob joined the chat");

		String secret = "secret-" + UUID.randomUUID() + " café ✓";
		alice.send(secret);

		// Everyone gets it, right away.
		JsonNode atAlice = alice.next("chat");
		JsonNode atBob = bob.next("chat");
		assertThat(atBob.get("sender").asString()).isEqualTo("alice");
		assertThat(atBob.get("text").asString()).isEqualTo(secret);
		assertThat(atAlice.get("text").asString()).isEqualTo(secret);

		// The server stores only the encrypted text.
		List<ChatMessage> saved = history.findRecent(generalRoomId(), 1);
		assertThat(saved.get(0).sender()).isEqualTo("alice");
		assertThat(saved.get(0).encryptedText()).doesNotContain(secret.substring(0, 20));
		assertThat(decryption.decrypt(saved.get(0).encryptedText())).isEqualTo(secret);

		// The message text never appears in the logs.
		assertThat(output.getAll()).doesNotContain(secret.substring(0, 20));

		alice.close();
		bob.close();
	}

	@Test
	void personWhoJoinsLaterSeesEarlierMessages() throws Exception {
		TestClient alice = connect("Alice");
		alice.next("history");
		String text = "before-you-came-" + UUID.randomUUID();
		alice.send(text);
		alice.next("chat");

		TestClient carol = connect("Carol");
		JsonNode history = carol.next("history");
		JsonNode last = history.get("messages").get(history.get("messages").size() - 1);
		assertThat(last.get("text").asString()).isEqualTo(text);
		assertThat(last.get("sender").asString()).isEqualTo("alice");

		alice.close();
		carol.close();
	}

	@Test
	void messagesStayInTheirRoom() throws Exception {
		Room javaRoom = rooms.save(new Room("java-" + UUID.randomUUID().toString().substring(0, 8)));
		TestClient alice = connectTo(logIn("Alice"), roomUri(javaRoom.getId()), null);
		TestClient bob = connect("Bob"); // in the general room
		alice.next("history");
		bob.next("history");

		alice.send("only for the java room");
		assertThat(alice.next("chat").get("text").asString()).isEqualTo("only for the java room");
		bob.send("only for general");

		// The FIRST chat message that Bob gets is his own, so he never got Alice's.
		assertThat(bob.next("chat").get("text").asString()).isEqualTo("only for general");
		assertThat(history.findRecent(javaRoom.getId(), 10)).extracting(ChatMessage::sender).containsExactly("alice");

		alice.close();
		bob.close();
	}

	@Test
	void unknownRoomIsClosed() throws Exception {
		Browser alice = logIn("Alice");
		for (String badRoom : List.of("999999", "abc", "")) {
			TestClient client = connectTo(alice, roomUri(badRoom), null);
			assertThat(client.closed.get(WAIT.toSeconds(), TimeUnit.SECONDS)).isEqualTo("1008 Room not found.");
		}
	}

	@Test
	void longestMessageFitsInTheDatabase() throws Exception {
		TestClient alice = connect("Alice");
		alice.next("history");
		alice.send("\u4f60".repeat(1000)); // a Chinese character: 3 bytes each, the most per character
		assertThat(alice.next("chat").get("text").asString()).hasSize(1000);
		alice.close();
	}

	@Test
	void sendingTooFastIsRefused() throws Exception {
		TestClient frank = connect("Frank");
		frank.next("history");
		for (int i = 1; i <= 11; i++) {
			frank.send("fast-" + i);
		}

		assertThat(frank.next("error").get("text").asString()).contains("too fast");
		// Number 11 was not saved.
		assertThat(history.findRecent(generalRoomId(), 50)).filteredOn(m -> m.sender().equals("frank")).hasSize(10);
		frank.close();
	}

	@Test
	void tooLongMessageGetsAnErrorAndIsNotSent() throws Exception {
		TestClient alice = connect("Alice");
		alice.next("history");
		alice.send("x".repeat(1001));

		JsonNode error = alice.next("error");
		assertThat(error.get("text").asString()).contains("too long");
		alice.close();
	}

	@Test
	void connectionWithoutALoginIsRefused() {
		assertRefused(() -> connectTo(new Browser(), URI.create(baseUri() + "&name=alice"), null), 401);
	}

	@Test
	void otherWebsitesCannotConnectEvenWithALogin() throws Exception {
		Browser alice = logIn("Alice");
		assertRefused(() -> connectTo(alice, baseUri(), "https://evil.example.com"), 403);
	}

	@Test
	void nameInTheAddressIsIgnored() throws Exception {
		TestClient mallory = connectTo(logIn("Mallory"), URI.create(baseUri() + "&name=alice"), null);
		mallory.next("history");
		mallory.send("who am I?");
		assertThat(mallory.next("chat").get("sender").asString()).isEqualTo("mallory");
		mallory.close();
	}

	@Test
	void logoutClosesTheOpenChat() throws Exception {
		Browser dave = logIn("Dave");
		TestClient chat = connectTo(dave, baseUri(), null);
		chat.next("history");

		assertThat(dave.post("/logout", "")).isEqualTo(204);

		assertThat(chat.closed.get(WAIT.toSeconds(), TimeUnit.SECONDS)).startsWith("1008"); // 1008 = policy violation
		assertRefused(() -> connectTo(dave, baseUri(), null), 401);
	}

	// ---------- helpers ----------

	private URI baseUri() {
		return roomUri(generalRoomId());
	}

	private URI roomUri(Object roomId) {
		return URI.create("ws://localhost:" + port + "/chat-app/ws/chat?room=" + roomId);
	}

	private Long generalRoomId() {
		return rooms.findByName("general").orElseThrow().getId();
	}

	private static void assertRefused(ThrowingCallable call, int status) {
		assertThatThrownBy(call)
				.isInstanceOf(ExecutionException.class)
				.cause().isInstanceOf(WebSocketHandshakeException.class)
				.satisfies(e -> assertThat(((WebSocketHandshakeException) e).getResponse().statusCode()).isEqualTo(status));
	}

	private TestClient connect(String name) throws Exception {
		return connectTo(logIn(name), baseUri(), null);
	}

	/** Create the account (if it's new) and log in, with the same requests a browser sends. */
	private Browser logIn(String name) throws Exception {
		Browser browser = new Browser();
		browser.get("/login.html"); // gives us the CSRF cookie
		String form = "username=" + name + "&password=correct-horse";
		assertThat(browser.post("/register", form)).isIn(201, 409); // 409 = made by an earlier test
		assertThat(browser.post("/login", form)).isEqualTo(204);
		browser.get("/me"); // gives us a new CSRF cookie after login
		return browser;
	}

	private TestClient connectTo(Browser browser, URI uri, String origin) throws Exception {
		TestClient client = new TestClient();
		WebSocket.Builder builder = browser.http.newWebSocketBuilder();
		if (!browser.cookieHeader().isEmpty()) {
			builder.header("Cookie", browser.cookieHeader());
		}
		if (origin != null) {
			builder.header("Origin", origin);
		}
		client.webSocket = builder.buildAsync(uri, client).get(WAIT.toSeconds(), TimeUnit.SECONDS);
		return client;
	}

	/** A tiny browser: keeps cookies and sends the CSRF token. */
	private class Browser {
		private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
		private final HttpClient http = HttpClient.newHttpClient();

		int get(String path) throws Exception {
			return send(HttpRequest.newBuilder().GET(), path);
		}

		int post(String path, String form) throws Exception {
			return send(HttpRequest.newBuilder().POST(HttpRequest.BodyPublishers.ofString(form))
					.header("Content-Type", "application/x-www-form-urlencoded")
					.header("X-XSRF-TOKEN", cookie("XSRF-TOKEN")), path);
		}

		private int send(HttpRequest.Builder request, String path) throws Exception {
			URI uri = URI.create("http://localhost:" + port + "/chat-app" + path);
			if (!cookieHeader().isEmpty()) {
				request.header("Cookie", cookieHeader());
			}
			HttpResponse<String> response = http.send(request.uri(uri).build(), HttpResponse.BodyHandlers.ofString());
			cookies.put(uri, response.headers().map());
			return response.statusCode();
		}

		private String cookie(String name) {
			return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals(name))
					.map(HttpCookie::getValue).findFirst().orElse("");
		}

		private String cookieHeader() {
			return cookies.getCookieStore().getCookies().stream().map(c -> c.getName() + "=" + c.getValue())
					.collect(Collectors.joining("; "));
		}
	}

	/** A test chat user: collects every JSON message the server pushes. */
	private class TestClient implements WebSocket.Listener {
		private final BlockingQueue<JsonNode> received = new LinkedBlockingQueue<>();
		private final StringBuilder partial = new StringBuilder();
		private final CompletableFuture<String> closed = new CompletableFuture<>();
		private WebSocket webSocket;

		@Override
		public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
			partial.append(data);
			if (last) {
				received.add(jsonMapper.readTree(partial.toString()));
				partial.setLength(0);
			}
			ws.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
			closed.complete(statusCode + " " + reason);
			return null;
		}

		void send(String text) {
			webSocket.sendText(jsonMapper.writeValueAsString(java.util.Map.of("text", text)), true).join();
		}

		/** Wait for the next message of this type, skipping others. */
		JsonNode next(String type) throws InterruptedException {
			long end = System.nanoTime() + WAIT.toNanos();
			while (System.nanoTime() < end) {
				JsonNode message = received.poll(100, TimeUnit.MILLISECONDS);
				if (message != null && type.equals(message.get("type").asString())) {
					return message;
				}
			}
			throw new AssertionError("No '" + type + "' message arrived within " + WAIT);
		}

		void waitForSystem(String text) throws InterruptedException {
			while (!text.equals(next("system").get("text").asString())) {
				// keep waiting
			}
		}

		void close() {
			webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "bye").join();
		}
	}
}
