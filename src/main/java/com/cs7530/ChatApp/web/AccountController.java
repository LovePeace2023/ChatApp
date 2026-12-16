package com.cs7530.ChatApp.web;

import java.security.Principal;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cs7530.ChatApp.service.UserService;
import com.cs7530.ChatApp.service.UsernameTakenException;

/** Creating an account, and "who am I?". Login and logout are handled by Spring Security (see SecurityConfig). */
@RestController
public class AccountController {

	private final UserService userService;

	public AccountController(UserService userService) {
		this.userService = userService;
	}

	/** 201 = created, 400 = breaks a rule, 409 = the username is taken. */
	@PostMapping("/register")
	public ResponseEntity<String> register(@RequestParam String username, @RequestParam String password) {
		try {
			userService.register(username, password);
			return ResponseEntity.status(HttpStatus.CREATED).build();
		} catch (UsernameTakenException e) {
			return textError(HttpStatus.CONFLICT, e.getMessage());
		} catch (IllegalArgumentException e) {
			return textError(HttpStatus.BAD_REQUEST, e.getMessage());
		}
	}

	/** The logged-in user's name. Spring fills in the Principal from the session. */
	@GetMapping("/me")
	public Map<String, String> me(Principal principal) {
		return Map.of("username", principal.getName());
	}

	private static ResponseEntity<String> textError(HttpStatus status, String message) {
		return ResponseEntity.status(status).contentType(MediaType.TEXT_PLAIN).body(message);
	}
}
