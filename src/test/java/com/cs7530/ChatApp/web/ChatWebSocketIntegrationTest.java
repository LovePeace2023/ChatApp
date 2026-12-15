package com.cs7530.ChatApp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.cs7530.ChatApp.model.ChatMessage;
import com.cs7530.ChatApp.service.ChatHistoryService;
import com.cs7530.ChatApp.service.DecryptionService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Starts the real app on a random port and talks to it with real WebSocket clients
 * (Java's built-in java.net.http.WebSocket), like browsers would.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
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
	private JsonMapper jsonMapper;

	@Test
	void messageReachesEveryoneIsStoredEncryptedAndNeverLogged(CapturedOutput output) throws Exception {
		TestClient alice = connect("Alice");
		TestClient bob = connect("Bob");
		alice.next("history");
		bob.next("history");
		alice.waitForSystem("Bob joined the chat");

		String secret = "secret-" + UUID.randomUUID() + " café ✓";
		alice.send(secret);

		// Everyone gets it, right away.
		JsonNode atAlice = alice.next("chat");
		JsonNode atBob = bob.next("chat");
		assertThat(atBob.get("sender").asString()).isEqualTo("Alice");
		assertThat(atBob.get("text").asString()).isEqualTo(secret);
		assertThat(atAlice.get("text").asString()).isEqualTo(secret);

		// The server stores only the encrypted text.
		List<ChatMessage> saved = history.findRecent(1);
		assertThat(saved.get(0).sender()).isEqualTo("Alice");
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
		assertThat(last.get("sender").asString()).isEqualTo("Alice");

		alice.close();
		carol.close();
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
	void connectionWithoutANameIsClosed() throws Exception {
		TestClient nobody = connectTo(baseUri(), null);
		String closed = nobody.closed.get(WAIT.toSeconds(), TimeUnit.SECONDS);
		assertThat(closed).startsWith("1008"); // 1008 = policy violation
	}

	@Test
	void otherWebsitesCannotConnect() {
		assertThatThrownBy(() -> connectTo(URI.create(baseUri() + "?name=Mallory"), "https://evil.example.com"))
				.isInstanceOf(ExecutionException.class)
				.cause().isInstanceOf(WebSocketHandshakeException.class)
				.satisfies(e -> assertThat(((WebSocketHandshakeException) e).getResponse().statusCode()).isEqualTo(403));
	}

	// ---------- helpers ----------

	private URI baseUri() {
		return URI.create("ws://localhost:" + port + "/chat-app/ws/chat");
	}

	private TestClient connect(String name) throws Exception {
		return connectTo(URI.create(baseUri() + "?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8)), null);
	}

	private TestClient connectTo(URI uri, String origin) throws Exception {
		TestClient client = new TestClient();
		WebSocket.Builder builder = HttpClient.newHttpClient().newWebSocketBuilder();
		if (origin != null) {
			builder.header("Origin", origin);
		}
		client.webSocket = builder.buildAsync(uri, client).get(WAIT.toSeconds(), TimeUnit.SECONDS);
		return client;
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
