package com.cs7530.ChatApp.limit;

import java.io.IOException;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import com.cs7530.ChatApp.service.UserService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Runs BEFORE Spring Security checks the password (see SecurityConfig).
 * After too many attempts it answers 429 (Too Many Requests), and the password isn't checked at all.
 *
 * We count by username AND address together. If we counted by username only,
 * anyone could lock Alice out of her own account by typing wrong passwords for her.
 */
public class LoginLimitFilter extends OncePerRequestFilter {

	private static final RequestMatcher LOGIN = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/login");
	private static final int MAX_USERNAME_LENGTH = 30;

	private final RateLimits limits;

	public LoginLimitFilter(RateLimits limits) {
		this.limits = limits;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain next)
			throws ServletException, IOException {
		if (LOGIN.matches(request)) {
			boolean addressOk = limits.loginPerAddress.tryUse(request.getRemoteAddr());
			boolean userOk = limits.loginPerUser.tryUse(userKey(request));
			if (!addressOk || !userOk) {
				response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
				response.setContentType(MediaType.TEXT_PLAIN_VALUE);
				response.getWriter().write("Too many login attempts. Please wait 15 minutes and try again.");
				return; // stop here: the request never reaches the password check
			}
		}
		next.doFilter(request, response);
	}

	/** After a correct login, the user's earlier mistakes are forgotten. */
	public void loginWorked(HttpServletRequest request) {
		limits.loginPerUser.reset(userKey(request));
	}

	private static String userKey(HttpServletRequest request) {
		String typed = request.getParameter("username");
		// "Alice" and " alice" are the same account, so they must share one counter.
		String username = typed == null ? "" : UserService.normalize(typed);
		if (username.length() > MAX_USERNAME_LENGTH) {
			username = "(too long)"; // no such account; don't keep huge texts in memory
		}
		return request.getRemoteAddr() + " " + username;
	}
}
