package com.cs7530.ChatApp.web;

import java.security.Principal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cs7530.ChatApp.limit.RateLimits;
import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.service.RoomNameTakenException;
import com.cs7530.ChatApp.service.RoomService;

/** List the chat rooms and create new ones. */
@RestController
public class RoomController {

	private final RoomService roomService;
	private final RateLimits limits;

	public RoomController(RoomService roomService, RateLimits limits) {
		this.roomService = roomService;
		this.limits = limits;
	}

	/** Returns JSON like [{"id":1,"name":"general"}, {"id":2,"name":"java-help"}] */
	@GetMapping("/rooms")
	public List<Room> list() {
		return roomService.findAll();
	}

	/** 201 = created (returns the new room), 400 = breaks a rule, 409 = the name is taken, 429 = too many tries. */
	@PostMapping("/rooms")
	public ResponseEntity<?> create(@RequestParam String name, Principal user) {
		if (!limits.roomsPerUser.tryUse(user.getName())) {
			return textError(HttpStatus.TOO_MANY_REQUESTS, "Too many new rooms. Please try again in an hour.");
		}
		try {
			return ResponseEntity.status(HttpStatus.CREATED).body(roomService.create(name));
		} catch (RoomNameTakenException e) {
			return textError(HttpStatus.CONFLICT, e.getMessage());
		} catch (IllegalArgumentException e) {
			return textError(HttpStatus.BAD_REQUEST, e.getMessage());
		}
	}

	private static ResponseEntity<String> textError(HttpStatus status, String message) {
		return ResponseEntity.status(status).contentType(MediaType.TEXT_PLAIN).body(message);
	}
}
