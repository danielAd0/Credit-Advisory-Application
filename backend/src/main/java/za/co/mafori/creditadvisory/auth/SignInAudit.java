package za.co.mafori.creditadvisory.auth;

import static za.co.mafori.creditadvisory.audit.AuditLogWriter.meta;

import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import za.co.mafori.creditadvisory.audit.AuditLogWriter;

/**
 * Records every sign-in in the audit log, so an administrator can see who
 * signed in, when and from where, and every attempt that failed.
 *
 * <ul>
 * <li>{@code SIGN_IN_SUCCEEDED} - the session is fully signed in: after the
 * password, or after the second step when two-step sign-in is on. Metadata:
 * {@code method}, {@code address}.</li>
 * <li>{@code SIGN_IN_PASSWORD_ACCEPTED} - the password was right and the
 * session now waits for the authenticator code. A wrong code is
 * {@code MFA_CODE_FAILED} (MfaService). Metadata: {@code address}.</li>
 * <li>{@code SIGN_IN_FAILED} - the password step failed. Metadata:
 * {@code reason}, {@code address}. For an unknown email there is no target, and
 * the email itself is never recorded: people sometimes type their password into
 * the email box.</li>
 * </ul>
 *
 * Never recorded: passwords, codes, or the email typed in. The address is the
 * client's, as the proxy reports it (server.forward-headers-strategy).
 */
@Component
public class SignInAudit {

    public static final String SUCCEEDED = "SIGN_IN_SUCCEEDED";
    public static final String PASSWORD_ACCEPTED = "SIGN_IN_PASSWORD_ACCEPTED";
    public static final String FAILED = "SIGN_IN_FAILED";

    /** Why the password step failed. Recorded as e.g. "wrong-password". */
    public enum Reason {
        UNKNOWN_ACCOUNT, WRONG_PASSWORD, ACCOUNT_LOCKED, ACCOUNT_DISABLED;

        String code() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    /** How the sign-in was completed. Recorded as e.g. "recovery-code". */
    public enum Method {
        PASSWORD, AUTHENTICATOR, RECOVERY_CODE, NEW_AUTHENTICATOR;

        String code() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    private final AuditLogWriter audit;

    public SignInAudit(AuditLogWriter audit) {
        this.audit = audit;
    }

    /** The password step failed. {@code userId} is null for an unknown email. */
    public void failed(Long userId, Reason reason) {
        audit.record(FAILED, userId == null ? null : "USER", userId,
                meta("reason", reason.code(), "address", clientAddress()));
    }

    /** The password was right; the second step is still to come. */
    public void passwordAccepted(long userId) {
        audit.record(PASSWORD_ACCEPTED, "USER", userId, meta("address", clientAddress()));
    }

    /** The session is fully signed in. */
    public void succeeded(long userId, Method method) {
        audit.record(SUCCEEDED, "USER", userId, meta("method", method.code(), "address", clientAddress()));
    }

    /** The address of the request being handled, or null outside a request. */
    static String clientAddress() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getRemoteAddr();
        }
        return null;
    }
}
