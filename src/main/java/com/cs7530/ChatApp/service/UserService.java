package com.cs7530.ChatApp.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.cs7530.ChatApp.model.AppUser;
import com.cs7530.ChatApp.repository.UserRepository;

/**
 * Creates accounts, and finds them for Spring Security when someone logs in.
 *
 * UserDetailsService is Spring Security's way of asking "do you know this user?".
 * We return the saved hash, and Spring Security compares it with the typed password.
 */
@Service
public class UserService implements UserDetailsService {

	private static final int MIN_PASSWORD_LENGTH = 8;
	private static final int MAX_PASSWORD_BYTES = 72; // BCrypt can't use more than 72 bytes

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Create a new account.
	 *
	 * @throws IllegalArgumentException if the username or password breaks the rules
	 * @throws UsernameTakenException   if the username already exists
	 */
	public AppUser register(String rawUsername, String password) {
		String username = normalize(rawUsername);
		if (!username.matches("[a-z0-9_]{3,30}")) {
			throw new IllegalArgumentException("Username must be 3-30 characters: letters, numbers or _ only.");
		}
		if (password.length() < MIN_PASSWORD_LENGTH) {
			throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
		}
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new IllegalArgumentException("Password is too long (max " + MAX_PASSWORD_BYTES + " characters).");
		}
		if (userRepository.existsByUsername(username)) {
			throw new UsernameTakenException();
		}
		try {
			return userRepository.save(new AppUser(username, passwordEncoder.encode(password)));
		} catch (DataIntegrityViolationException e) {
			// Two people registered the same name at the same moment.
			// The database's unique rule let only one in.
			throw new UsernameTakenException();
		}
	}

	@Override
	public UserDetails loadUserByUsername(String rawUsername) {
		AppUser user = userRepository.findByUsername(normalize(rawUsername))
				.orElseThrow(() -> new UsernameNotFoundException("User not found"));
		return User.withUsername(user.getUsername()).password(user.getPasswordHash()).roles("USER").build();
	}

	/** "Alice" and "alice" are the same person, so names are always saved in lower case. */
	private static String normalize(String username) {
		return username.strip().toLowerCase(Locale.ROOT);
	}
}
