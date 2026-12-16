package com.cs7530.ChatApp.service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.cs7530.ChatApp.model.Room;
import com.cs7530.ChatApp.repository.RoomRepository;

/** Creates and finds chat rooms. */
@Service
public class RoomService {

	private final RoomRepository roomRepository;

	public RoomService(RoomRepository roomRepository) {
		this.roomRepository = roomRepository;
	}

	public List<Room> findAll() {
		return roomRepository.findAllByOrderByName();
	}

	public Optional<Room> findById(Long id) {
		return roomRepository.findById(id);
	}

	/**
	 * Create a new room. Names are saved in lower case, like usernames.
	 *
	 * @throws IllegalArgumentException if the name breaks the rules
	 * @throws RoomNameTakenException   if the room already exists
	 */
	public Room create(String rawName) {
		String name = rawName.strip().toLowerCase(Locale.ROOT);
		if (!name.matches("[a-z0-9_-]{3,30}")) {
			throw new IllegalArgumentException("Room name must be 3-30 characters: letters, numbers, - or _ only.");
		}
		if (roomRepository.existsByName(name)) {
			throw new RoomNameTakenException();
		}
		try {
			return roomRepository.save(new Room(name));
		} catch (DataIntegrityViolationException e) {
			// Two people created the same room at the same moment. The database let only one in.
			throw new RoomNameTakenException();
		}
	}
}
