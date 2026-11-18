package vg.identity.model;

import lombok.Builder;
import vg.unique.id.model.UniqueId;

/** User identity for application-claim administration, independent of application membership. */
@Builder
public record IdentityApplicationClaimUser(UniqueId uniqueId, String displayName) {
}
