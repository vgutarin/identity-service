package vg.identity.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import vg.identity.BaseIntegrationTest;
import vg.identity.model.IdentityApplicationUserPrincipal;
import vg.identity.model.access.Permission;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static vg.test.TestHelper.nextString;

/**
 * Exercises the write path of {@link IdentityApplicationClaimService#grantClaim} end-to-end against the
 * database as a real workspace administrator — the path the read-focused {@code IdentityApplicationClaimIntegrationTest}
 * cannot drive because it authenticates as an application principal, which {@code grantClaim} rejects.
 * Verifies claim normalization and per-workspace dictionary interning/dedup across users.
 */
class IdentityApplicationClaimGrantIntegrationTest extends BaseIntegrationTest {
    private static final String ADMIN = "workspace-admin";

    @Autowired
    private IdentityApplicationClaimService claimService;
    @Autowired
    private EncryptionService encryptionService;

    @Test
    @WithMockUser(username = ADMIN, roles = "USER")
    void manageClaims_whenTargetIsANonmemberOfAnotherWorkspace_doesNotCreateMembership() {
        var admin = createIdentityUser(ADMIN);
        var workspace = createWorkspace();
        var application = createApplication(workspace);
        grantWorkspacePermission(admin, workspace, Permission.App.READ);
        grantWorkspacePermission(admin, workspace, Permission.App.CLAIM_CREATE);
        grantWorkspacePermission(admin, workspace, Permission.App.CLAIM_DELETE);
        var subject = createIdentityUser("outside-app-" + nextString());
        var applicationUniqueId = new UniqueId(application.getUniqueId());
        assertThat(applicationUserRepository.count()).isZero();

        claimService.grantClaim(applicationUniqueId, subject.getUniqueId(), "permissions", "Orders.READ");

        assertThat(claimService.getUserClaims(applicationUniqueId, subject.getUniqueId()))
                .containsEntry("permissions", java.util.Set.of("orders.read"));
        assertThat(applicationUserRepository.count()).isZero();

        claimService.revokeClaim(applicationUniqueId, subject.getUniqueId(), "permissions", "orders.read");

        assertThat(claimService.getUserClaims(applicationUniqueId, subject.getUniqueId())).isEmpty();
        assertThat(applicationUserRepository.count()).isZero();
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "USER")
    void grantClaim_whenClaimNeedsNormalization_normalizesBeforeInterningAndReferencing() {
        var admin = createIdentityUser(ADMIN);
        var workspace = createWorkspace();
        var application = createApplication(workspace);
        grantWorkspacePermission(admin, workspace, Permission.App.CLAIM_CREATE);
        var subject = createIdentityUser("subject-" + nextString());

        claimService.grantClaim(
                new UniqueId(application.getUniqueId()),
                subject.getUniqueId(),
                IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE,
                "  Orders.READ  "
        );

        var grants = applicationUserClaimRepository.findAll();
        assertThat(grants).hasSize(1);
        // Stored via the dictionary as the trimmed + lower-cased value, not the raw input.
        assertThat(grants.get(0).getClaim().getName()).isEqualTo("orders.read");
        assertThat(grants.get(0).getScope().getName()).isEqualTo(IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE);
        assertThat(scopeClaimDictionaryRepository.findByWorkspace_UniqueIdAndNameBlindIndex(
                workspace.getUniqueId(), encryptionService.hashCaseSensitive("orders.read"))).isPresent();
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "USER")
    void findClaimsByScope_whenUserHasClaimsInMultipleScopes_groupsThemByScope() {
        var admin = createIdentityUser(ADMIN);
        var workspace = createWorkspace();
        var application = createApplication(workspace);
        grantWorkspacePermission(admin, workspace, Permission.App.CLAIM_CREATE);
        var applicationUniqueId = new UniqueId(application.getUniqueId());
        var subject = createIdentityUser("subject-" + nextString());

        claimService.grantClaim(applicationUniqueId, subject.getUniqueId(), IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE, "orders.read");
        claimService.grantClaim(applicationUniqueId, subject.getUniqueId(), IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE, "orders.write");
        claimService.grantClaim(applicationUniqueId, subject.getUniqueId(), "features", "beta");

        var claimsByScope = claimService.findClaimsByScope(applicationUniqueId, subject.getUniqueId());

        assertThat(claimsByScope).containsOnlyKeys(IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE, "features");
        assertThat(claimsByScope.get(IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE))
                .containsExactlyInAnyOrder("orders.read", "orders.write");
        assertThat(claimsByScope.get("features")).containsExactly("beta");
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "USER")
    void grantClaim_whenSameClaimIsGrantedToTwoUsers_internsOneDictionaryEntryPerWorkspace() {
        var admin = createIdentityUser(ADMIN);
        var workspace = createWorkspace();
        var application = createApplication(workspace);
        grantWorkspacePermission(admin, workspace, Permission.App.CLAIM_CREATE);
        var applicationUniqueId = new UniqueId(application.getUniqueId());
        var user1 = createIdentityUser("subject-1-" + nextString());
        var user2 = createIdentityUser("subject-2-" + nextString());

        claimService.grantClaim(applicationUniqueId, user1.getUniqueId(), IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE, "orders.read");
        claimService.grantClaim(applicationUniqueId, user2.getUniqueId(), IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE, "orders.read");

        var grants = applicationUserClaimRepository.findAll();
        assertThat(grants).hasSize(2);
        // Both grants reference the SAME interned scope entry and the SAME interned claim entry.
        assertThat(grants.stream().map(grant -> grant.getScope().getId()).distinct()).hasSize(1);
        assertThat(grants.stream().map(grant -> grant.getClaim().getId()).distinct()).hasSize(1);
        // The workspace dictionary holds exactly the two distinct strings (scope + claim), interned once each.
        assertThat(scopeClaimDictionaryRepository.findAll()).hasSize(2);
    }
}
