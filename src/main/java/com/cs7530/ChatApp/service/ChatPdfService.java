package com.cs7530.ChatApp.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;

import com.cs7530.ChatApp.model.ChatMessage;

/**
 * Turns the chat history into a PDF file, using the Apache PDFBox library.
 *
 * Steps:
 *  1. Get the saved (encrypted) messages in the chosen time range.
 *  2. Decrypt each one.
 *  3. Write "time - message" lines onto PDF pages, starting a new page when one is full.
 *     Times are shown in the user's local time zone.
 */
@Service
public class ChatPdfService {

	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	// Page layout (PDF units are "points": 72 points = 1 inch)
	private static final float MARGIN = 50;
	private static final float TITLE_SIZE = 18;
	private static final float TEXT_SIZE = 11;
	private static final float LINE_HEIGHT = 15;

	private final ChatHistoryService chatHistoryService;
	private final DecryptionService decryptionService;

	// Spring passes these in for us (constructor dependency injection).
	public ChatPdfService(ChatHistoryService chatHistoryService, DecryptionService decryptionService) {
		this.chatHistoryService = chatHistoryService;
		this.decryptionService = decryptionService;
	}

	/** Build a PDF of ALL messages, with times in the server's time zone. */
	public byte[] createChatHistoryPdf() throws IOException {
		return createChatHistoryPdf(null, null, ZoneId.systemDefault());
	}

	/**
	 * Build a PDF of the messages sent between "from" and "to" (both included),
	 * and return it as bytes, ready to send to the browser.
	 *
	 * @param from start, in the user's local time (null = from the first message)
	 * @param to   end, in the user's local time (null = up to now)
	 * @param zone the user's time zone, e.g. "America/New_York"
	 */
	public byte[] createChatHistoryPdf(LocalDateTime from, LocalDateTime to, ZoneId zone) throws IOException {
		// Local time + time zone = one exact moment (Instant), which we can compare with sentAt.
		Instant fromInstant = (from == null) ? null : from.atZone(zone).toInstant();
		Instant toInstant = (to == null) ? null : to.atZone(zone).toInstant();
		List<ChatMessage> messages = chatHistoryService.findBetween(fromInstant, toInstant);

		// try-with-resources: the document is closed automatically at the end.
		try (PDDocument document = new PDDocument()) {
			PdfWriter writer = new PdfWriter(document);

			writer.writeLine("CS7530 Chat History", writer.boldFont, TITLE_SIZE);
			writer.writeLine("Exported: " + LocalDateTime.now(zone).format(TIME_FORMAT), writer.font, TEXT_SIZE);
			writer.writeLine("Time range: " + describe(from, "first message") + "  to  " + describe(to, "now"),
					writer.font, TEXT_SIZE);
			writer.writeLine("Time zone: " + zone.getId(), writer.font, TEXT_SIZE);
			writer.writeLine("Messages: " + messages.size(), writer.font, TEXT_SIZE);
			writer.blankLine();

			if (messages.isEmpty()) {
				writer.writeLine("No messages in this time range.", writer.font, TEXT_SIZE);
			}

			for (ChatMessage message : messages) {
				String plainText = decryptionService.decrypt(message.encryptedText());
				if (plainText == null) {
					plainText = "[could not decrypt this message]";
				}

				// Show "time  sender", with the time in the user's local time zone.
				writer.writeLine(message.sentAt().atZone(zone).format(TIME_FORMAT) + "   " + message.sender(),
						writer.boldFont, TEXT_SIZE);
				writer.writeWrapped(plainText, writer.font, TEXT_SIZE);
				writer.blankLine();
			}

			writer.close();

			ByteArrayOutputStream out = new ByteArrayOutputStream();
			document.save(out);
			return out.toByteArray();
		}
	}

	private static String describe(LocalDateTime time, String ifEmpty) {
		return (time == null) ? "(" + ifEmpty + ")" : time.format(TIME_FORMAT);
	}

	/**
	 * Small helper that remembers where we are on the page, so the main method stays simple.
	 * It moves down one line at a time and adds a new page when the current one is full.
	 */
	private static class PdfWriter {
		final PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
		final PDType1Font boldFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

		private final PDDocument document;
		private PDPageContentStream stream;
		private float y; // current height on the page (PDF counts from the bottom)

		PdfWriter(PDDocument document) throws IOException {
			this.document = document;
			newPage();
		}

		private void newPage() throws IOException {
			if (stream != null) {
				stream.close();
			}
			PDPage page = new PDPage(PDRectangle.LETTER);
			document.addPage(page);
			stream = new PDPageContentStream(document, page);
			y = page.getMediaBox().getHeight() - MARGIN;
		}

		void writeLine(String text, PDType1Font f, float size) throws IOException {
			if (y < MARGIN) {
				newPage();
			}
			stream.beginText();
			stream.setFont(f, size);
			stream.newLineAtOffset(MARGIN, y);
			stream.showText(safeText(text, f));
			stream.endText();
			y -= (size > TEXT_SIZE ? size + 8 : LINE_HEIGHT);
		}

		void blankLine() {
			y -= LINE_HEIGHT / 2;
		}

		/** Write a long message over several lines so it fits the page width. */
		void writeWrapped(String text, PDType1Font f, float size) throws IOException {
			float maxWidth = PDRectangle.LETTER.getWidth() - 2 * MARGIN;
			// Respect line breaks the user typed.
			for (String paragraph : text.split("\\R")) {
				for (String line : wrap(safeText(paragraph, f), f, size, maxWidth)) {
					writeLine(line, f, size);
				}
			}
		}

		/** Split text into lines no wider than maxWidth, breaking between words. */
		private List<String> wrap(String text, PDType1Font f, float size, float maxWidth) throws IOException {
			List<String> lines = new ArrayList<>();
			StringBuilder line = new StringBuilder();
			for (String word : text.split(" ")) {
				String candidate = line.isEmpty() ? word : line + " " + word;
				if (width(candidate, f, size) <= maxWidth) {
					line = new StringBuilder(candidate);
				} else {
					if (!line.isEmpty()) {
						lines.add(line.toString());
					}
					// A single very long word: cut it into pieces that fit.
					while (width(word, f, size) > maxWidth) {
						int cut = word.length() - 1;
						while (cut > 1 && width(word.substring(0, cut), f, size) > maxWidth) {
							cut--;
						}
						lines.add(word.substring(0, cut));
						word = word.substring(cut);
					}
					line = new StringBuilder(word);
				}
			}
			lines.add(line.toString());
			return lines;
		}

		private static float width(String text, PDType1Font f, float size) throws IOException {
			return f.getStringWidth(text) / 1000 * size;
		}

		/**
		 * The built-in PDF fonts only know basic Western characters (like é, ñ, ü).
		 * Characters they can't draw (emoji, Chinese, symbols) are replaced with "?"
		 * so the PDF is still created instead of failing.
		 */
		private static String safeText(String text, PDType1Font f) {
			StringBuilder sb = new StringBuilder();
			text.codePoints().forEach(cp -> {
				String ch = new String(Character.toChars(cp));
				if (cp == '\t') {
					sb.append("    ");
					return;
				}
				try {
					f.encode(ch);
					sb.append(ch);
				} catch (IOException | IllegalArgumentException e) {
					sb.append('?');
				}
			});
			return sb.toString();
		}

		void close() throws IOException {
			stream.close();
		}
	}
}
