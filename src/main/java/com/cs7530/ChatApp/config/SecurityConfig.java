package com.cs7530.ChatApp.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

import com.cs7530.ChatApp.limit.LoginLimitFilter;
import com.cs7530.ChatApp.limit.RateLimits;

/**
 * The security rules: who may open what, and how people log in and out.
 *
 * Every request passes through these rules BEFORE it reaches a controller.
 * After login, the server remembers the user in a session, and the browser
 * sends the session cookie (JSESSIONID) with every request.
 */
@Configuration
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, RateLimits limits) throws Exception {
		LoginLimitFilter loginLimit = new LoginLimitFilter(limits);
		http
			// 1. Who may open what. Only login and register are public; everything else needs a login.
			//    This includes the WebSocket, the PDF download and any endpoint we add later.
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/login.html", "/register.html", "/auth.js", "/auth.css", "/error").permitAll()
				.requestMatchers(HttpMethod.POST, "/register").permitAll()
				.anyRequest().authenticated())

			// 2. Login: POST /login with "username" and "password".
			//    The page sends it with JavaScript, so we answer with a status code, not a redirect.
			.formLogin(form -> form
				.loginPage("/login.html")
				.loginProcessingUrl("/login")
				.successHandler((request, response, user) -> {
					loginLimit.loginWorked(request);
					response.setStatus(HttpStatus.NO_CONTENT.value());
				})
				.failureHandler((request, response, error) -> response.setStatus(HttpStatus.UNAUTHORIZED.value())))
			//    Too many attempts are stopped before the password check.
			.addFilterBefore(loginLimit, UsernamePasswordAuthenticationFilter.class)

			// 3. Logout: POST /logout ends the session.
			.logout(logout -> logout
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))

			// 4. CSRF protection: stops other websites from sending requests in your name.
			//    The server puts a token in the XSRF-TOKEN cookie. Our JavaScript copies it into the
			//    X-XSRF-TOKEN header. Other websites can't read our cookie, so they can't do that.
			.csrf(CsrfConfigurer::spa)

			// 5. What happens when someone is not logged in.
			.exceptionHandling(errors -> errors.authenticationEntryPoint(loginPageOr401()))
			.requestCache(cache -> cache.disable());
		return http.build();
	}

	/** Opening a page in the browser goes to the login page. JavaScript calls get a 401 status. */
	private static AuthenticationEntryPoint loginPageOr401() {
		return (request, response, error) -> {
			String accept = request.getHeader("Accept");
			if (accept != null && accept.contains("text/html")) {
				response.sendRedirect(request.getContextPath() + "/login.html");
			} else {
				response.setStatus(HttpStatus.UNAUTHORIZED.value());
			}
		};
	}

	/**
	 * BCrypt turns passwords into hashes. It is slow on purpose (guessing is expensive)
	 * and adds a random salt, so two people with the same password get different hashes.
	 */
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
