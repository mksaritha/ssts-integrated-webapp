package org.sstamilschool.config;

import java.util.function.Supplier;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

import org.sstamilschool.service.FeatureFlagService;

/**
 * Second half of the /superadmin/** gate: a module resolves only when it has
 * been RELEASED.
 *
 * <p>Composed onto the existing {@code hasRole("SUPER_ADMIN")} check in
 * SecurityConfig via {@code AuthorizationManagers.allOf}, so authorization
 * still lives in one place and this only adds the release condition. The role
 * and the flag are deliberately separate questions: the role says who you are,
 * the flag says whether the screen is finished.
 *
 * <p><b>Why a security-chain AuthorizationManager and not a HandlerInterceptor
 * or a @ControllerAdvice.</b> A {@code HandlerInterceptor} or
 * {@code @ControllerAdvice} is auto-detected by the @WebMvcTest slice, so
 * putting the gate there would silently add a FeatureFlagService dependency to
 * all fifteen slice tests (and their Mockito defaults would gate every module
 * to "not released"). SecurityConfig is NOT loaded by a slice -- the slices
 * import TestSecurityConfig instead -- so this class keeps the gate out of the
 * slice context entirely and it is verified by its own unit test plus the live
 * run, exactly like the hasRole rule beside it.
 *
 * <p><b>Fails closed.</b> A module with no flag row is treated as unreleased,
 * so forgetting the seed row hides a module instead of exposing a
 * half-finished one. An unknown path that is not a well-formed module key is
 * GRANTED so the normal dispatcher can 404 it: there is no module there to
 * release, and denying would turn a typo into a confusing "not released".
 */
@Component
public class FeatureFlagAuthorizationManager
        implements AuthorizationManager<RequestAuthorizationContext> {

    /** Prefix the module key sits under. */
    static final String MODULE_PREFIX = "/superadmin/";

    private final FeatureFlagService featureFlags;

    public FeatureFlagAuthorizationManager(FeatureFlagService featureFlags) {
        this.featureFlags = featureFlags;
    }

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication,
            RequestAuthorizationContext context) {
        String moduleKey = moduleKeyOf(context.getRequest());
        if (moduleKey == null) {
            // Either the module space root (/superadmin itself) or a path that
            // is not shaped like a module. Both are somebody else's problem.
            return new AuthorizationDecision(true);
        }
        return new AuthorizationDecision(featureFlags.isReleased(moduleKey));
    }

/**
     * The module key from a /superadmin/&lt;key&gt; path, or null when the path
     * is the module-space root or is not a well-formed key.
     *
     * <p>The shape test is the same {@code ^[a-z][a-z0-9_-]*$} the DB CHECK on
     * ssts_feature_flags.module_key enforces, so a key can never contain
     * anything that would need escaping downstream, and the "not a module"
     * answer is the same one the database would give.
     */
    static String moduleKeyOf(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        if (!path.startsWith(MODULE_PREFIX)) {
            return null;
        }
        // Only the FIRST segment identifies the module, so /superadmin/users/5/edit
        // gates on "users" exactly as /superadmin/users does.
        String remainder = path.substring(MODULE_PREFIX.length());
        int slash = remainder.indexOf('/');
        String key = slash < 0 ? remainder : remainder.substring(0, slash);
        if (key.isEmpty() || key.indexOf('.') >= 0) {
            return null;
        }
        return isModuleKeyShaped(key) ? key : null;
    }

    /** Transcribed from chk_ssts_feature_flags_module_key, as DonorPathConstraintTest does for the donor CHECKs. */
    private static boolean isModuleKeyShaped(String key) {
        if (key.isEmpty() || !(key.charAt(0) >= 'a' && key.charAt(0) <= 'z')) {
            return false;
        }
        for (int i = 1; i < key.length(); i++) {
            char c = key.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}