package local.cmi.core;

import java.util.UUID;

/** CMI-owned Sable ownership and the precedence rules for explicit hostility. */
public final class ShipOwnership {
    private ShipOwnership() {}

    /** Explicit CMI hostility applies only after ownership and IFF have ruled out friends. */
    public static Relation ownerRelation(UUID shooterOwner, UUID targetOwner, boolean iffFriendly, boolean explicitlyHostile) {
        if (shooterOwner == null) return Relation.UNKNOWN;
        if (targetOwner != null && shooterOwner.equals(targetOwner)) return Relation.FRIEND;
        if (iffFriendly) return Relation.FRIEND;
        if (targetOwner == null) return Relation.UNKNOWN;
        return explicitlyHostile ? Relation.ENEMY : Relation.NEUTRAL;
    }
}
