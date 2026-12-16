package com.cs7530.ChatApp.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AppConfig implements WebMvcConfigurer {

	private static final String[] CLASSPATH_RESOURCE_LOCATIONS = { "classpath:/META-INF/resources/",
			"classpath:/resources/", "classpath:/static/", "classpath:/public/" };

	// Note: there used to be an ObjectMapper @Bean here. Spring Boot 4 creates a JSON mapper
	// (Jackson 3 "JsonMapper") automatically, so we use that one instead of making our own.
	// The ObjectMapper is a tool for turning Java objects into JSON and JSON back into Java objects.

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		registry.addResourceHandler("/**").addResourceLocations(CLASSPATH_RESOURCE_LOCATIONS);
	} // configure how static resources (like CSS, JavaScript, images, etc.) are served by the application. 
	//This method is part of the WebMvcConfigurer interface and allows you to map specific URL patterns to resource locations.

}
