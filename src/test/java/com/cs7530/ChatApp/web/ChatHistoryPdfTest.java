package com.cs7530.ChatApp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.cs7530.ChatApp.model.AppUser;
import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.repository.RoomRepository;
import com.cs7530.ChatApp.repository.UserRepository;
import com.cs7530.ChatApp.service.ChatHistoryService;
import com.cs7530.ChatApp.service.EncryptionService;

/**
 * Tests GET /rooms/{roomId}/history/pdf. MockMvc sends fake HTTP requests to the controller
 * without starting a real server. (No "/chat-app" prefix is needed here.)
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional // undo all database changes after each test
@WithMockUser("alice") // pretend that alice is logged in
class ChatHistoryPdfTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ChatHistoryService history;

	@Autowired
	private EncryptionService encryption;

	@Autowired
	private UserRepository users;

	@Autowired
	private RoomRepository rooms;

	private Room room;
	private String pdfAddress;

	@BeforeEach
	void createRoomAndUser() {
		users.save(new AppUser("pdf_alice", "not-a-real-hash"));
		room = rooms.save(new Room("pdf-test"));
		pdfAddress = "/rooms/" + room.getId() + "/history/pdf";
	}

	@Test
	void pdfContainsSenderAndDecryptedMessage() throws Exception {
		history.save(room.getId(), "pdf_alice", encryption.encrypt("Hello from the PDF test"));
		Room other = rooms.save(new Room("other-room"));
		history.save(other.getId(), "pdf_alice", encryption.encrypt("Message in another room"));

		byte[] pdf = mockMvc.perform(get(pdfAddress).param("zone", "America/New_York"))
				.andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.APPLICATION_PDF))
				.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=\"chat-history-pdf-test-")))
				.andReturn().getResponse().getContentAsByteArray();

		try (PDDocument document = Loader.loadPDF(pdf)) {
			String text = new PDFTextStripper().getText(document);
			assertThat(text).contains("CS7530 Chat History", "Room: pdf-test", "Time zone: America/New_York",
					"pdf_alice", "Hello from the PDF test");
			assertThat(text).doesNotContain("Message in another room");
		}
	}

	@Test
	void fromAfterToIsRejected() throws Exception {
		mockMvc.perform(get(pdfAddress).param("from", "2026-12-14T12:00").param("to", "2026-12-14T11:00").param("zone", "UTC"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string("The 'from' time must be before the 'to' time."));
	}

	@Test
	void unknownRoomIsNotFound() throws Exception {
		mockMvc.perform(get("/rooms/999999/history/pdf")).andExpect(status().isNotFound());
	}

	@Test
	void veryEarlyAndLateTimesStillWork() throws Exception {
		mockMvc.perform(get(pdfAddress).param("from", "0001-01-01T00:00").param("to", "+999999-01-01T00:00").param("zone", "UTC"))
				.andExpect(status().isOk());
	}

	@Test
	void unknownTimeZoneIsRejected() throws Exception {
		mockMvc.perform(get(pdfAddress).param("zone", "Mars/Olympus"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void badDateIsRejected() throws Exception {
		mockMvc.perform(get(pdfAddress).param("from", "yesterday").param("zone", "UTC"))
				.andExpect(status().isBadRequest());
	}
}
