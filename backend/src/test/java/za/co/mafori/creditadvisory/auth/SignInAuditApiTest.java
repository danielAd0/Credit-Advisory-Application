package za.co.mafori.creditadvisory.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import za.co.mafori.creditadvisory.consultant.ConsultantStatus;
import za.co.mafori.creditadvisory.support.ApiClient;
import za.co.mafori.creditadvisory.support.ApiTestBase;
import za.co.mafori.creditadvisory.user.RoleName;

/**
 * Every sign-in is in the audit log: SIGN_IN_SUCCEEDED and SIGN_IN_FAILED with
 * the reason and the address, never a password or the email typed in. (With
 * two-step sign-in on: MfaApiTest.)
 */
class SignInAuditApiTest extends ApiTestBase {

    private static final String WRONG_PASSWORD = "Wrong-Password-000";

    private List<Map<String, Object>> entries(String action) {
        return jdbc.queryForList("""
                select actor_user_id, target_type, target_id, metadata ->> 'reason' as reason,
                       metadata ->> 'method' as method, metadata ->> 'address' as address
                from audit_logs where action = ? order by id
                """, action);
    }

    private List<String> reasons() {
        return jdbc.queryForList("""
                select metadata ->> 'reason' from audit_logs where action = 'SIGN_IN_FAILED' order by id
                """, String.class);
    }

    @Test
    void aSuccessfulSignInIsRecordedWithWhoAndWhere() {
        signIn(ADMIN_EMAIL);

        List<Map<String, Object>> succeeded = entries(SignInAudit.SUCCEEDED);
        assertThat(succeeded).hasSize(1);
        Map<String, Object> entry = succeeded.get(0);
        assertThat(((Number) entry.get("actor_user_id")).longValue()).isEqualTo(adminId);
        assertThat(entry.get("target_type")).isEqualTo("USER");
        assertThat(entry.get("target_id")).isEqualTo(String.valueOf(adminId));
        assertThat(entry.get("method")).isEqualTo("password");
        assertThat((String) entry.get("address")).isIn("127.0.0.1", "0:0:0:0:0:0:0:1");

        assertThat(entries(SignInAudit.FAILED)).isEmpty();
        assertThat(entries(SignInAudit.PASSWORD_ACCEPTED)).as("only with two-step sign-in").isEmpty();
    }

    @Test
    void aWrongPasswordIsRecordedAgainstTheAccount() {
        assertThat(browser().signIn(ADMIN_EMAIL, WRONG_PASSWORD).status()).isEqualTo(401);

        List<Map<String, Object>> failed = entries(SignInAudit.FAILED);
        assertThat(failed).hasSize(1);
        assertThat(failed.get(0).get("actor_user_id")).as("nobody was signed in").isNull();
        assertThat(failed.get(0).get("target_id")).isEqualTo(String.valueOf(adminId));
        assertThat(failed.get(0).get("reason")).isEqualTo("wrong-password");
        assertThat(failed.get(0).get("address")).isNotNull();
        assertThat(entries(SignInAudit.SUCCEEDED)).isEmpty();
    }

    @Test
    void anUnknownEmailIsRecordedWithoutTheEmail() {
        assertThat(browser().signIn("nobody@test.local", PASSWORD).status()).isEqualTo(401);

        List<Map<String, Object>> failed = entries(SignInAudit.FAILED);
        assertThat(failed).hasSize(1);
        assertThat(failed.get(0).get("target_type")).isNull();
        assertThat(failed.get(0).get("target_id")).isNull();
        assertThat(failed.get(0).get("reason")).isEqualTo("unknown-account");

        String metadata = jdbc.queryForObject(
                "select metadata::text from audit_logs where action = 'SIGN_IN_FAILED'", String.class);
        assertThat(metadata).doesNotContain("nobody").doesNotContain(PASSWORD);
    }

    @Test
    void aLockedAccountAndASuspendedConsultantAreRecordedWithTheirReason() {
        long lockedId = createUser("locked@test.local", null, RoleName.MANAGER);
        for (int attempt = 1; attempt <= 5; attempt++) {
            browser().signIn("locked@test.local", WRONG_PASSWORD);
        }
        // Locked now: even the right password is refused, and recorded as such.
        assertThat(browser().signIn("locked@test.local", PASSWORD).status()).isEqualTo(401);

        long consultantId = createConsultant("C001", "Thandi Test");
        long thandiId = createUser("thandi@test.local", consultantId, RoleName.CONSULTANT);
        setConsultantStatus(consultantId, ConsultantStatus.SUSPENDED);
        assertThat(browser().signIn("thandi@test.local", PASSWORD).status()).isEqualTo(401);

        assertThat(reasons()).containsExactly("wrong-password", "wrong-password", "wrong-password",
                "wrong-password", "wrong-password", "account-locked", "account-disabled");
        List<Map<String, Object>> failed = entries(SignInAudit.FAILED);
        assertThat(failed.get(5).get("target_id")).isEqualTo(String.valueOf(lockedId));
        assertThat(failed.get(6).get("target_id")).isEqualTo(String.valueOf(thandiId));
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where action = 'ACCOUNT_LOCKED'", Long.class))
                .as("the lock itself is still its own entry").isEqualTo(1);
    }

    @Test
    void noPasswordIsEverRecorded() {
        browser().signIn(ADMIN_EMAIL, WRONG_PASSWORD);
        browser().signIn("nobody@test.local", WRONG_PASSWORD);
        signIn(ADMIN_EMAIL);

        String everything = String.join("\n", jdbc.queryForList(
                "select coalesce(metadata::text, '') || ' ' || action from audit_logs", String.class));
        assertThat(everything).doesNotContain(PASSWORD).doesNotContain(WRONG_PASSWORD)
                .doesNotContain("nobody@test.local");
    }

    @Test
    void theAdminCanFilterTheAuditLogBySignIns() {
        browser().signIn(ADMIN_EMAIL, WRONG_PASSWORD);
        ApiClient admin = signIn(ADMIN_EMAIL);

        ApiClient.Response failed = admin.get("/api/audit-logs?action=sign_in_failed");
        assertThat(failed.status()).as(failed.body()).isEqualTo(200);
        assertThat(failed.texts("$.items[*].action")).containsExactly("SIGN_IN_FAILED");
        assertThat(failed.text("$.items[0].metadata.reason")).isEqualTo("wrong-password");

        ApiClient.Response succeeded = admin.get("/api/audit-logs?action=sign_in_succeeded");
        assertThat(succeeded.text("$.items[0].actor.email")).isEqualTo(ADMIN_EMAIL);
        assertThat(succeeded.text("$.items[0].metadata.method")).isEqualTo("password");
    }
}
