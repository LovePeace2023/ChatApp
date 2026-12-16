package com.cs7530.ChatApp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.cs7530.ChatApp.service.ChatHistoryService;
import com.cs7530.ChatApp.service.EncryptionService;

/**
 * Tests GET /history/pdf. MockMvc sends fake HTTP requests to the controller
 * without starting a real server. (No "/chat-app" prefix is needed here.)
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser("alice") // pretend that alice is logged in
class ChatHistoryPdfTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ChatHistoryService history;

	@Autowired
	private EncryptionService encryption;

	@Test
	void pdfContainsSenderAndDecryptedMessage() throws Exception {
		history.save("Alice", encryption.encrypt("Hello from the PDF test"));

		byte[] pdf = mockMvc.perform(get("/history/pdf").param("zone", "America/New_York"))
				.andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.APPLICATION_PDF))
				.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=\"chat-history-")))
				.andReturn().getResponse().getContentAsByteArray();

		try (PDDocument document = Loader.loadPDF(pdf)) {
			String text = new PDFTextStripper().getText(document);
			assertThat(text).contains("CS7530 Chat History", "Time zone: America/New_York", "Alice", "Hello from the PDF test");
		}
	}

	@Test
	void fromAfterToIsRejected() throws Exception {
		mockMvc.perform(get("/history/pdf").param("from", "2026-12-14T12:00").param("to", "2026-12-14T11:00").param("zone", "UTC"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string("The 'from' time must be before the 'to' time."));
	}

	@Test
	void unknownTimeZoneIsRejected() throws Exception {
		mockMvc.perform(get("/history/pdf").param("zone", "Mars/Olympus"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void badDateIsRejected() throws Exception {
		mockMvc.perform(get("/history/pdf").param("from", "yesterday").param("zone", "UTC"))
				.andExpect(status().isBadRequest());
	}
}
