package org.sstamilschool.config;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;

/**
 * Sends a failed login back to the page it was submitted from.
 *
 * <p>The app has two login VIEWS -- the staff one at {@code /login} and the
 * parent one at {@code /parent/login} -- but a single authentication endpoint,
 * because there is a single credential store ({@code ssts_users}) and a single
 * password encoder. Spring Security's {@code failureUrl} is a fixed string, so
 * without this a parent who mistyped their password would be bounced to the staff
 * login form: a confusing, off-brand dead end for the exact person least able to
 * recover from it.
 *
 * <p>Routing is decided by the {@code parentLogin} marker the parent form posts.
 * The default is the staff login, so any form that omits the marker (including the
 * password-reset links) behaves exactly as before.
 *
 * <p>This handler runs while the response is still uncommitted, which is why it
 * can safely start a session to stash the error message.
 */
public class LoginPageAwareFailureHandler implements AuthenticationFailureHandler {

    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        boolean parentLogin = request.getParameter("parentLogin") != null;
        String target = parentLogin ? "/parent/login?error" : "/login?error";
        redirectStrategy.sendRedirect(request, response, target);
    }
}
