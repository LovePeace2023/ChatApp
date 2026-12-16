package com.cs7530.ChatApp.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cs7530.ChatApp.model.AppUser;

/**
 * Reads and writes the "users" table. We only write the interface;
 * Spring Data creates the code, using the method names to build the SQL.
 */
public interface UserRepository extends JpaRepository<AppUser, Long> {

	// SELECT * FROM users WHERE username = ?
	Optional<AppUser> findByUsername(String username);

	boolean existsByUsername(String username);
}
