package local.cmi.core;

import com.mrvew.firecontrol.block.BallisticComputerBlockEntity;
import com.mrvew.firecontrol.iff.Iff;
import com.mrvew.firecontrol.target.AutoTargeting;
import com.mrvew.firecontrol.target.Contact;
import com.mrvew.firecontrol.target.Sensor;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Adapts Better Targeting's identity-bearing contacts to CMI's current combat authorization.
 * It changes only the contacts handed to ComputerFireControl; AutoTargeting's original pick,
 * flags, roles, distances, memory, distribution, unreachable map, and predicate remain in charge.
 */
public final class BetterTargetingContactAdapter {
    public record TargetReference(TargetId id, boolean missile) {}

    /** One-operation authorization result used by the production list adapter and regressions. */
    public record CandidateAuthority(boolean identityValid, boolean combatAuthorized,
                                     boolean nativeFriend, boolean legacyHostileMob) {}

    private BetterTargetingContactAdapter() {}

    /**
     * Runs at the three allContacts() read points in ComputerFireControl.resolveTarget. The list
     * is filtered and copied only for this selection operation; no authorization cache persists.
     */
    public static List<Contact> contactsForSelection(BallisticComputerBlockEntity computer,
                                                      List<Contact> original) {
        if (computer == null || computer.isRemoved() || !(computer.getLevel() instanceof ServerLevel level))
            return List.of();
        Actor observer = CombatServices.actor(level, computer.getBlockPos());
        Iff.Allegiance allegiance = computer.allegiance(level);
        if (!CombatServices.nativeAllegianceMatches(observer, allegiance) ||
                !CombatServices.identityConfirmed(level, observer)) return List.of();

        // Sensor.crews walks the active player set. Compute it once for this selection operation.
        Map<UUID, List<ServerPlayer>> crews = Sensor.crews(level);
        Map<TargetId, OperationalCore.Decision> decisions = new HashMap<>();
        return prepareSelectionContacts(original, contact -> {
            Optional<TargetReference> reference = identify(contact);
            if (reference.isEmpty() || !currentTargetMatches(level, reference.get(), contact.kind()))
                return new CandidateAuthority(false, false, contact != null && contact.side() == Iff.Side.FRIEND, false);

            OperationalCore.Decision decision = decisionForSelection(decisions, reference.get().id(), id ->
                    CombatServices.operationalDecision(level, observer, id, allegiance, crews));
            return evaluateAuthority(contact, true, decision);
        });
    }

    /**
     * Strictly correlates Contact.kind/id/key. Static BASE/GUN contacts have no dynamic identity
     * contract here and are deliberately excluded from automatic combat selection.
     */
    public static Optional<TargetReference> identify(Contact contact) {
        if (contact == null || contact.kind() == null || contact.key() == null || contact.id() == null ||
                contact.side() == null || !finite(contact.pos())) return Optional.empty();
        String uuid = contact.id().toString();
        return switch (contact.kind()) {
            case SHIP -> matchesKey(contact.key(), "ship:", uuid)
                    ? Optional.of(new TargetReference(new TargetId(TargetId.Kind.SABLE, contact.id()), false))
                    : Optional.empty();
            case MISSILE -> matchesKey(contact.key(), "missile:", uuid)
                    ? Optional.of(new TargetReference(new TargetId(TargetId.Kind.SABLE, contact.id()), true))
                    : Optional.empty();
            case PLAYER, FLYER, MOB -> matchesKey(contact.key(), "ent:", uuid)
                    ? Optional.of(new TargetReference(new TargetId(TargetId.Kind.ENTITY, contact.id()), false))
                    : Optional.empty();
            case BASE, GUN -> Optional.empty();
        };
    }

    private static boolean matchesKey(String key, String prefix, String uuid) {
        String expected = prefix + uuid;
        return key.equals(expected);
    }

    private static boolean finite(Vec3 pos) {
        return pos != null && Double.isFinite(pos.x) && Double.isFinite(pos.y) && Double.isFinite(pos.z);
    }

    private static boolean currentTargetMatches(ServerLevel level, TargetReference reference, Contact.Kind kind) {
        if (level == null || reference == null || reference.id() == null || reference.id().uuid() == null) return false;
        UUID id = reference.id().uuid();
        if (reference.id().kind() == TargetId.Kind.ENTITY) {
            Entity entity = level.getEntity(id);
            if (entity == null || !entity.isAlive() || entity.level() != level || !entity.getUUID().equals(id)) return false;
            return switch (kind) {
                case PLAYER -> entity instanceof Player player && !player.isSpectator() && !player.isCreative();
                case FLYER -> entity instanceof LivingEntity living && living instanceof Enemy && Sensor.isFlyer(living);
                case MOB -> entity instanceof LivingEntity living && living instanceof Enemy && !Sensor.isFlyer(living);
                default -> false;
            };
        }

        var container = SubLevelContainer.getContainer(level);
        var subLevel = container == null ? null : container.getSubLevel(id);
        if (subLevel == null || subLevel.isRemoved()) return false;
        boolean isMissile = Sensor.isMissile(subLevel);
        return reference.missile() ? kind == Contact.Kind.MISSILE && isMissile
                : kind == Contact.Kind.SHIP && !isMissile;
    }

    public static CandidateAuthority evaluateAuthority(Contact contact, boolean identityValid,
                                                        OperationalCore.Decision decision) {
        // Contact.side is a scan snapshot. Current IFF/faction friendship is recomputed by
        // CombatServices from the full Allegiance before reaching this method.
        boolean nativeFriend = decision != null && decision.relation() == Relation.FRIEND;
        return new CandidateAuthority(identityValid, decision != null && decision.combatAuthorized(),
                nativeFriend, decision != null &&
                decision.basis() == OperationalCore.CombatBasis.LEGACY_HOSTILE_MOB);
    }

    /**
     * Pure policy seam used by the runtime adapter and deterministic regressions. ENEMY is only
     * a Better Targeting selection projection after current CMI combat authorization. It is never
     * structural or neutralization permission. Legacy ownerless hostile mobs keep the original
     * UNKNOWN side so Better Targeting's UNKNOWN_HOSTILE flag continues to control them.
     */
    public static List<Contact> prepareSelectionContacts(List<Contact> original,
            Function<Contact, CandidateAuthority> evaluate) {
        if (original == null || original.isEmpty() || evaluate == null) return List.of();
        List<Contact> result = new ArrayList<>(original.size());
        for (Contact contact : original) {
            CandidateAuthority authority = evaluate.apply(contact);
            if (contact == null || authority == null || !authority.identityValid() ||
                    !authority.combatAuthorized() || authority.nativeFriend()) continue;
            if (authority.legacyHostileMob() || contact.side() == Iff.Side.ENEMY) {
                result.add(contact);
            } else {
                result.add(new Contact(contact.kind(), contact.key(), contact.id(), contact.label(),
                        Iff.Side.ENEMY, contact.pos(), contact.airborne()));
            }
        }
        return List.copyOf(result);
    }

    /** Memoizes only one in-progress contact list; callers discard the map after the selection. */
    public static OperationalCore.Decision decisionForSelection(
            Map<TargetId, OperationalCore.Decision> decisions, TargetId id,
            Function<TargetId, OperationalCore.Decision> evaluate) {
        if (decisions == null || id == null || evaluate == null) return null;
        return decisions.computeIfAbsent(id, evaluate);
    }

    /** Fresh authorization for the Target record returned by ComputerFireControl.resolveTarget. */
    public static boolean authorizeResolvedTarget(ServerLevel level, BallisticComputerBlockEntity computer,
            net.minecraft.core.BlockPos firingMount, String key) {
        if (level == null || computer == null || computer.isRemoved() || computer.getLevel() != level ||
                firingMount == null || !level.hasChunkAt(firingMount)) return false;
        Actor observer = CombatServices.actor(level, firingMount);
        Iff.Allegiance allegiance = computer.allegiance(level);
        if (!CombatServices.nativeAllegianceMatches(observer, allegiance) ||
                !CombatServices.identityConfirmed(level, observer)) return false;
        Optional<TargetReference> reference = identifyTargetKey(key);
        if (reference.isEmpty() || !currentTargetMatchesKey(level, reference.get())) return false;
        Map<UUID, List<ServerPlayer>> crews = Sensor.crews(level);
        OperationalCore.Decision decision = CombatServices.operationalDecision(
                level, observer, reference.get().id(), allegiance, crews);
        return finalAuthorization(reference.get(), true, decision);
    }

    /** Target keys emitted by Better Targeting's entityTarget/shipTarget factories. */
    public static Optional<TargetReference> identifyTargetKey(String key) {
        if (key == null) return Optional.empty();
        if (key.startsWith("ent:")) return targetReference(key, "ent:", TargetId.Kind.ENTITY, false);
        if (key.startsWith("ship:")) return targetReference(key, "ship:", TargetId.Kind.SABLE, false);
        if (key.startsWith("missile:")) return targetReference(key, "missile:", TargetId.Kind.SABLE, true);
        return Optional.empty();
    }

    private static Optional<TargetReference> targetReference(String key, String prefix, TargetId.Kind kind,
                                                              boolean missile) {
        String value = key.substring(prefix.length());
        try {
            UUID uuid = UUID.fromString(value);
            if (!uuid.toString().equals(value)) return Optional.empty();
            return Optional.of(new TargetReference(new TargetId(kind, uuid), missile));
        } catch (IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private static boolean currentTargetMatchesKey(ServerLevel level, TargetReference reference) {
        if (reference.id().kind() == TargetId.Kind.ENTITY) {
            Entity entity = level.getEntity(reference.id().uuid());
            return entity != null && entity.isAlive() && entity.level() == level &&
                    entity.getUUID().equals(reference.id().uuid());
        }
        var container = SubLevelContainer.getContainer(level);
        var subLevel = container == null ? null : container.getSubLevel(reference.id().uuid());
        return subLevel != null && !subLevel.isRemoved() && Sensor.isMissile(subLevel) == reference.missile();
    }

    /** Shared final gate makes stale side snapshots and stale target keys non-authoritative. */
    public static boolean finalAuthorization(TargetReference reference, boolean identityAndTargetCurrent,
                                               OperationalCore.Decision currentDecision) {
        return reference != null && reference.id() != null && identityAndTargetCurrent &&
                currentDecision != null && currentDecision.combatAuthorized();
    }
}
