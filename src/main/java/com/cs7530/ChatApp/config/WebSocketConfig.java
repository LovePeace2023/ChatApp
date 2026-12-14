package com.cs7530.ChatApp.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import com.cs7530.ChatApp.web.ChatWebSocketHandler;

/**
 * Turns on WebSocket support and connects the address /ws/chat to our chat handler.
 *
 * Full address (with the app's context path): ws://localhost:8080/chat-app/ws/chat
 *
 * By default only pages from this same server may connect (same-origin rule),
 * so other websites can't open a chat connection in your name.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

	private final ChatWebSocketHandler chatWebSocketHandler;

	public WebSocketConfig(ChatWebSocketHandler chatWebSocketHandler) {
		this.chatWebSocketHandler = chatWebSocketHandler;
	}

	@Override
	public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
		registry.addHandler(chatWebSocketHandler, "/ws/chat");
	}
}
