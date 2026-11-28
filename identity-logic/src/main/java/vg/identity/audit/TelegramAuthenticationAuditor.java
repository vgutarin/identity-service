package vg.identity.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vg.unique.id.model.UniqueId;

/**
 * Emits security-audit records for consent-gated Telegram authentication (constitution Principle V).
 *
 * <p>Records are written through the dedicated {@code vg.identity.security.audit} logger — route it to an
 * append-only sink for tamper-evidence. Users are referenced by their stable {@code userUniqueId} only; the
 * raw Telegram init data, Telegram profile fields, and any credential/token are never logged. Logged values
 * are sanitized against log injection.</p>
 */
@Component
public class TelegramAuthenticationAuditor {

    private static final Logger AUDIT = LoggerFactory.getLogger("vg.identity.security.audit");

    /** Records that consent was given and a brand-new identity user was created for a Telegram identity. */
    public void userProvisioned(UniqueId applicationUniqueId, long identityUserUniqueId) {
        AUDIT.info("event=telegram.user.provision outcome=CREATED applicationUniqueId={} userUniqueId={}",
                sanitize(applicationUniqueId.toString()),
                sanitize(new UniqueId(identityUserUniqueId).toString()));
    }

    /** Records a successful Telegram authentication resolving to an established user. */
    public void authenticationSucceeded(UniqueId applicationUniqueId, long identityUserUniqueId) {
        AUDIT.info("event=telegram.auth outcome=SUCCESS applicationUniqueId={} userUniqueId={}",
                sanitize(applicationUniqueId.toString()),
                sanitize(new UniqueId(identityUserUniqueId).toString()));
    }

    public void bindingCompletedAfterCommit(UniqueId applicationId, UniqueId userId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                AUDIT.info("event=telegram.binding outcome=LINKED applicationUniqueId={} userUniqueId={}", applicationId, userId);
            }
        });
    }

    private static String sanitize(String value) {
        return value == null ? "none" : value.replaceAll("[\\p{Cntrl}\\s]", "_");
    }
}
