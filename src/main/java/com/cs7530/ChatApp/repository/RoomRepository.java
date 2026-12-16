package com.cs7530.ChatApp.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cs7530.ChatApp.model.Room;

/** Reads and writes the "rooms" table. */
public interface RoomRepository extends JpaRepository<Room, Long> {

	// SELECT * FROM rooms ORDER BY name
	List<Room> findAllByOrderByName();

	Optional<Room> findByName(String name);

	boolean existsByName(String name);
}
