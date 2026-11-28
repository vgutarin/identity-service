package vg.identity.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import vg.identity.BaseIntegrationTest;
import vg.identity.model.IdentityApplicationClaimUser;
import vg.identity.model.access.Permission;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WithMockUser(username = "claims-viewer", roles = "USER")
class IdentityApplicationClaimUsersIntegrationTest extends BaseIntegrationTest {
    @Autowired private IdentityApplicationClaimService claims;
    @Autowired private IdentityApplicationUserService members;
    private UniqueId app;
    private UniqueId otherApp;
    private UniqueId alice;
    private UniqueId bob;
    private UniqueId carol;
    private UniqueId otherAppUser;

    @BeforeEach
    void setUp() {
        var viewer = createIdentityUser("claims-viewer");
        var workspace = createWorkspace();
        app = new UniqueId(createApplication(workspace).getUniqueId());
        otherApp = new UniqueId(createApplication(workspace).getUniqueId());
        grantWorkspacePermission(viewer, workspace, Permission.App.READ);
        grantWorkspacePermission(viewer, workspace, Permission.App.CLAIM_CREATE);
        grantWorkspacePermission(viewer, workspace, Permission.App.CLAIM_DELETE);
        alice = createIdentityUser("alice-member").getUniqueId();
        bob = createIdentityUser("bob-outsider").getUniqueId();
        carol = createIdentityUser("carol-feature-member").getUniqueId();
        var noClaims = createIdentityUser("member-without-claims").getUniqueId();
        otherAppUser = createIdentityUser("other-app-user").getUniqueId();
        members.recordAuthentication(app, alice.getLongValue());
        members.recordAuthentication(app, carol.getLongValue());
        members.recordAuthentication(app, noClaims.getLongValue());
        members.recordAuthentication(app, otherAppUser.getLongValue());
        // Membership of another application does not qualify Bob for the members-only result.
        members.recordAuthentication(otherApp, bob.getLongValue());
        claims.grantClaim(app, alice, "permissions", "read");
        claims.grantClaim(app, alice, "permissions", "write");
        claims.grantClaim(app, alice, "features", "beta");
        claims.grantClaim(app, bob, "features", "beta");
        claims.grantClaim(app, carol, "features", "beta");
        claims.grantClaim(otherApp, otherAppUser, "permissions", "read");
    }

    @Test
    void findUsersWithClaims_whenOnlyApplicationReadIsGranted_returnsDistinctMembersWithDecryptedNames() {
        assertThat(claims.findUsersWithClaims(app)).containsExactly(
                IdentityApplicationClaimUser.builder().uniqueId(alice).displayName("alice-member").build(),
                IdentityApplicationClaimUser.builder().uniqueId(carol).displayName("carol-feature-member").build());
        assertThat(claims.findUsersWithClaims(otherApp)).isEmpty();
    }

    @Test
    @WithMockUser(username = "claims-viewer", roles = "OWNER")
    void findUsersWithClaims_whenUserReadIsAlsoGranted_includesNonmembersAndIsolatesApplicationGrants() {
        assertThat(claims.findUsersWithClaims(app)).extracting(IdentityApplicationClaimUser::uniqueId)
                .containsExactly(alice, bob, carol);
        assertThat(claims.findUsersWithClaims(otherApp)).extracting(IdentityApplicationClaimUser::uniqueId)
                .containsExactly(otherAppUser);
    }

    @Test
    void findUsersWithClaims_whenApplicationReadIsMissing_deniesAccess() {
        roleAssignmentRepository.deleteAll();

        assertThatThrownBy(() -> claims.findUsersWithClaims(app)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void findUsersWithClaims_whenFirstClaimIsGrantedAndLastIsRevoked_addsAndRemovesMemberFromResults() {
        claims.revokeClaim(app, carol, "features", "beta");
        assertThat(claims.findUsersWithClaims(app)).extracting(IdentityApplicationClaimUser::uniqueId).containsExactly(alice);

        claims.grantClaim(app, carol, "other-scope", "enabled");

        assertThat(claims.findUsersWithClaims(app)).extracting(IdentityApplicationClaimUser::uniqueId)
                .containsExactly(alice, carol);
    }
}
