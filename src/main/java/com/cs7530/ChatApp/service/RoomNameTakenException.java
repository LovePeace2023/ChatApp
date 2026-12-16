package com.cs7530.ChatApp.service;

/** Thrown when someone creates a room with a name that already exists. */
public class RoomNameTakenException extends RuntimeException {

	public RoomNameTakenException() {
		super("A room with that name already exists.");
	}
}
