package com.cs7530.ChatApp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.cs7530.ChatApp.config.RequiredSettingsCheck;

@SpringBootApplication
public class ChatAppApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(ChatAppApplication.class);
		app.addListeners(new RequiredSettingsCheck()); // stop with a clear message if settings are missing
		app.run(args);
	}

}
