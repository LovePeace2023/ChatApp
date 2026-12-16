package com.cs7530.ChatApp.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One account. Each AppUser object is one row in the "users" table.
 *
 * We never store the password itself, only a BCrypt HASH of it.
 * A hash is one-way: you can check a password against it, but you can't turn it back into the password.
 * (Chat messages are different: they are ENCRYPTED, because we need to read them again.)
 */
@Entity
@Table(name = "users") // "user" is a reserved word in many databases, so the table is "users"
public class AppUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY) // the database picks the next id
	private Long id;

	// unique = true: the database itself refuses two accounts with the same name.
	@Column(nullable = false, unique = true, length = 30)
	private String username;

	@Column(nullable = false, length = 60) // a BCrypt hash is always 60 characters
	private String passwordHash;

	/** JPA needs an empty constructor to build objects from table rows. */
	protected AppUser() {
	}

	public AppUser(String username, String passwordHash) {
		this.username = username;
		this.passwordHash = passwordHash;
	}

	public Long getId() {
		return id;
	}

	public String getUsername() {
		return username;
	}

	public String getPasswordHash() {
		return passwordHash;
	}
}
