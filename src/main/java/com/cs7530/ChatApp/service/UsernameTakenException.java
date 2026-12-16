package com.cs7530.ChatApp.service;

/** Thrown when someone registers a username that already exists. */
public class UsernameTakenException extends RuntimeException {

	public UsernameTakenException() {
		super("That username is already taken.");
	}
}
