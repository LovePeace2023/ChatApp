package com.cs7530.ChatApp.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
public class AppConfig implements WebMvcConfigurer {

	private static final String[] CLASSPATH_RESOURCE_LOCATIONS = { "classpath:/META-INF/resources/",
			"classpath:/resources/", "classpath:/static/", "classpath:/public/" };

	
	@Bean
	public ObjectMapper objectMapper() {
		return new ObjectMapper();
	} // the ObjectMapper is a powerful tool for serializing Java objects to JSON and deserializing JSON to Java objects

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		registry.addResourceHandler("/**").addResourceLocations(CLASSPATH_RESOURCE_LOCATIONS);
	} // configure how static resources (like CSS, JavaScript, images, etc.) are served by the application. 
	//This method is part of the WebMvcConfigurer interface and allows you to map specific URL patterns to resource locations.

}
