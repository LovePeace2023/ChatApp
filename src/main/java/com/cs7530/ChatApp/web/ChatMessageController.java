package com.cs7530.ChatApp.web;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.service.ChatPdfService;
import com.cs7530.ChatApp.service.DecryptionService;
import com.cs7530.ChatApp.service.EncryptionService;
import com.cs7530.ChatApp.service.RoomService;

@RestController
public class ChatMessageController {
	private static final Logger logger = LoggerFactory.getLogger(ChatMessageController.class);

	private final EncryptionService encryptionService;
	private final DecryptionService decryptionService;
	private final ChatPdfService chatPdfService;
	private final RoomService roomService;

	public ChatMessageController(EncryptionService encryptionService, DecryptionService decryptionService,
			ChatPdfService chatPdfService, RoomService roomService) {
		this.encryptionService = encryptionService;
		this.decryptionService = decryptionService;
		this.chatPdfService = chatPdfService;
		this.roomService = roomService;
	}

	// Note: chat messages arrive over the WebSocket (ChatWebSocketHandler), which saves them to the history.
	// These two REST endpoints are kept as a simple "encrypt / decrypt this text" API.
	// Message text is never logged: logs are not encrypted.

	@PostMapping(value = "/send-message")
	public String sendAndEncrptMessage(@RequestParam String message) {
		String ciperText = encryptionService.encrypt(message);
		return URLEncoder.encode(ciperText, StandardCharsets.UTF_8);
	}

	@PostMapping(value = "/receive-message")
	public String receivedAndDecrptMessage(@RequestParam String message) {
		return decryptionService.decrypt(message);
	}

	/**
	 * Download one room's chat history as a PDF file, optionally only for a time range.
	 *
	 * All messages:   GET /chat-app/rooms/1/history/pdf
	 * A time range:   GET /chat-app/rooms/1/history/pdf?from=2026-12-14T10:00&to=2026-12-14T11:30&zone=America/New_York
	 *
	 * from / to : LOCAL date and time (the format an HTML "datetime-local" box sends). Both are optional.
	 * zone      : the user's time zone. Optional; the server's zone is used if it is missing.
	 */
	@GetMapping(value = "/rooms/{roomId}/history/pdf")
	public ResponseEntity<?> downloadHistoryPdf(
			@PathVariable Long roomId,
			@RequestParam(required = false) String from,
			@RequestParam(required = false) String to,
			@RequestParam(required = false) String zone) throws IOException {

		Room room = roomService.findById(roomId).orElse(null);
		if (room == null) {
			return ResponseEntity.status(404).contentType(MediaType.TEXT_PLAIN).body("Room not found.");
		}

		// 1. Read and check the inputs. Bad input -> 400 Bad Request with a clear message.
		ZoneId zoneId;
		LocalDateTime fromTime;
		LocalDateTime toTime;
		try {
			zoneId = isBlank(zone) ? ZoneId.systemDefault() : ZoneId.of(zone);
			fromTime = isBlank(from) ? null : LocalDateTime.parse(from);
			toTime = isBlank(to) ? null : LocalDateTime.parse(to);
		} catch (DateTimeException e) {
			return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN)
					.body("Invalid date/time or time zone. Use a format like 2026-12-14T10:30 and a zone like America/New_York.");
		}

		// The page only lets you pick hours and minutes, so "to 11:30" should
		// include messages sent at 11:30:45 too: include the whole last minute.
		if (toTime != null && toTime.getSecond() == 0 && toTime.getNano() == 0) {
			toTime = toTime.plusMinutes(1).minusNanos(1); // 11:30:59.999999999
		}

		if (fromTime != null && toTime != null && fromTime.isAfter(toTime)) {
			return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN)
					.body("The 'from' time must be before the 'to' time.");
		}

		// 2. Build the PDF.
		byte[] pdf = chatPdfService.createChatHistoryPdf(room, fromTime, toTime, zoneId);

		// File name like: chat-history-general-20261214-153000.pdf (in the user's local time)
		String fileName = "chat-history-" + room.getName() + "-" + LocalDateTime.now(zoneId).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".pdf";

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_PDF);
		// "attachment" tells the browser to download the file instead of just showing it.
		headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());

		logger.info("Exported chat history PDF: {} ({} bytes), range {} to {} {}", fileName, pdf.length, fromTime, toTime, zoneId);
		return ResponseEntity.ok().headers(headers).body(pdf);
	}

	private static boolean isBlank(String s) {
		return s == null || s.isBlank();
	}

}
