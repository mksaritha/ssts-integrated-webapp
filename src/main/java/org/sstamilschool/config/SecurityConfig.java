package org.sstamilschool.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import org.sstamilschool.service.SstsUserDetailsService;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final SstsUserDetailsService userDetailsService;

    /** Releases (or withholds) each /superadmin module. */
    private final FeatureFlagAuthorizationManager featureFlagAuthorizationManager;

    public SecurityConfig(SstsUserDetailsService userDetailsService,
            FeatureFlagAuthorizationManager featureFlagAuthorizationManager) {
        this.userDetailsService = userDetailsService;
        this.featureFlagAuthorizationManager = featureFlagAuthorizationManager;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        // Opt out of Spring Security's DEFERRED csrf token.
        //
        // By default CsrfTokenRequestAttributeHandler resolves the token lazily, on
        // first access -- which for a Thymeleaf page is th:action injecting the hidden
        // _csrf input. The token is stored in the HTTP session, so that first access
        // calls request.getSession(). If the page has already written more than
        // Tomcat's 8KB response buffer at that point, the buffer auto-flushes, the
        // response is COMMITTED, and getSession() throws
        // "Cannot create a session after the response has been committed".
        //
        // That is not hypothetical: it truncated /contact at exactly 8302 bytes the
        // moment its markup grew past 8KB, returning a 200 with the form, the footer
        // and the closing tags missing. It is a size-triggered 500 that only affects
        // pages whose POST form sits late in a large document, so it looks random.
        //
        // Setting the request attribute name to null makes CsrfFilter load the token
        // EAGERLY, in the filter chain, while the response is still uncommitted. The
        // session therefore always exists before Thymeleaf renders. Cost is one token
        // generation per request instead of per rendered form.
        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        http
            .csrf(csrf -> csrf.csrfTokenRequestHandler(csrfRequestHandler))
            .authorizeHttpRequests(authz -> authz
                // Parent module: /parent/login is a parent-branded VIEW of the same
                // form login, and /parent/register is the parent self-registration.
                // Both are public. There is deliberately no staff or admin
                // self-registration -- those accounts are created by a super-admin
                // through /superadmin/users.
                .requestMatchers("/parent/login", "/parent/register").permitAll()
                // Parent SELF-SERVICE, listed explicitly to make the intent
                // unambiguous even though anyRequest().authenticated() would catch
                // it anyway: a parent viewing and updating their OWN volunteering
                // answer. It must never join the permitAll pair above. Not
                // role-gated because it touches no shared state -- the controller
                // resolves the account from the authentication principal and
                // redirects a non-parent to their own dashboard.
                .requestMatchers("/parent/volunteering").authenticated()
                .requestMatchers("/", "/login", "/register", "/forgot-password", "/reset-password", "/css/**", "/js/**", "/images/**", "/error").permitAll()
                .requestMatchers("/about", "/team", "/calendar", "/contact", "/gallery").permitAll()
                .requestMatchers("/actuator/**", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .requestMatchers(HttpMethod.PATCH, "/api/team/**", "/api/calendar/**", "/api/gallery/**")
                    .hasAnyRole("ADMIN", "SUPER_ADMIN")
                // Super-admin module space: unauthenticated/expired users are sent
                // to /login with a saved request (continue after login); authenticated
                // non-super-admins get 403. See AGENTS.md "Roles & auth".
                //
                // Two independent conditions, composed with allOf: WHO you are
                // (hasRole) and WHETHER the module is released (feature flag).
                // A module resolves only when it is both super-admin-visible and
                // switched on in ssts_feature_flags, so a screen that is not
                // finished cannot be reached even by a super-admin, and the flag
                // never widens access to a non-super-admin.
                .requestMatchers("/superadmin/**")
                    .access(AuthorizationManagers.allOf(
                        AuthorityAuthorizationManager.hasRole("SUPER_ADMIN"),
                        featureFlagAuthorizationManager))
                .anyRequest().authenticated()
            )
            .userDetailsService(userDetailsService)
            .formLogin(login -> login
                .loginPage("/login")
                .loginProcessingUrl("/login")
                // RoleAwareAuthenticationSuccessHandler is the single source of truth for
                // the post-login target. It extends SavedRequestAwareAuthenticationSuccessHandler,
                // so a saved request (e.g. /superadmin/** hit while logged out) takes
                // precedence; only when no saved request exists does the handler's own
                // determineTargetUrl(...) choose /superadmin for SUPER_ADMIN or /dashboard
                // otherwise. (It does not use a TargetUrlDeterminer -- it overrides the
                // determineTargetUrl(...) method directly.)
                .successHandler(new RoleAwareAuthenticationSuccessHandler())
                // Routes a failed attempt back to the login page it came from, so
                // a parent who mistypes a password is not dropped onto the staff
                // form. See LoginPageAwareFailureHandler.
                .failureHandler(new LoginPageAwareFailureHandler())
                .usernameParameter("username")
                .passwordParameter("password")
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
            );
        return http.build();
    }
}
