package local.cmi.core;
import java.util.*;
import com.mrvew.firecontrol.iff.*;
import com.mrvew.firecontrol.ship.Ships;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.*;
import java.util.function.Function;
import local.cmi.diplomacy.FtbDiplomacyAdapter;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.FtbTerritoryAdapter;
/** Server-thread shared contact snapshots; references are resolved afresh for every engagement. */
public final class CombatServices {
    private CombatServices(){}
    private record Snapshot(long tick,List<MilitaryContact> contacts){}
    private static final Map<ServerLevel,Snapshot> CACHE=new WeakHashMap<>();
    private static final Map<ServerLevel,ReservationBook<TargetId>> RESERVED=new WeakHashMap<>();
    private static final Set<String> WARIUM_PROJECTILE_IDS=Set.of("wariumce:fire_spear_rocket_projectile",
            "wariumce:radar_spear_missile_projectile","wariumce:seeker_spear_missile_projectile",
            "wariumce:large_rocket","wariumce:cluster_rocket","wariumce:ir_missile");
    private static void server(ServerLevel l){if(!l.getServer().isSameThread())throw new IllegalStateException("CMI world access off server thread");}
    public static Actor actor(ServerLevel level,BlockPos pos){
        server(level);
        if(pos==null||!level.hasChunkAt(pos))return new Actor(null,"",null);
        UUID subLevelId=platform(level,pos);
        if(subLevelId!=null){
            var ownership=SableOwnershipAdapter.resolve(level,subLevelId);
            var block=level.getBlockEntity(pos);
            if(block instanceof com.mrvew.firecontrol.block.BallisticComputerBlockEntity computer)
                return SableOwnershipAdapter.actorWithNativeIff(subLevelId,ownership,computer.owner(),computer.iffCode());
            return SableOwnershipAdapter.actor(subLevelId,ownership);
        }
        return LandComponentOwnership.resolve(level.getBlockEntity(pos)).actor();
    }
    public static UUID sableSubLevelAt(ServerLevel level,BlockPos p){server(level);return platform(level,p);}
    private static UUID platform(ServerLevel level,BlockPos p){var s=Ships.containing(level,p);return s==null?null:s.getUniqueId();}
    public static Actor actor(ServerLevel level,Entity e){
        server(level);var tag=e.getPersistentData();
        if(e instanceof Projectile p)return projectileActor(tag,()->p.getOwner()==null?null:actor(level,p.getOwner()));
        if(projectile(e))return projectileActor(tag,()->null);
        if(e instanceof net.minecraft.world.entity.player.Player)return new Actor(e.getUUID(),"",null);
        var subLevel=Sable.HELPER.getTrackingOrVehicleSubLevel(e);
        if(subLevel!=null){UUID id=subLevel.getUniqueId();return SableOwnershipAdapter.actor(id,SableOwnershipAdapter.resolve(level,id));}
        if(e instanceof rbasamoyai.createbigcannons.cannon_control.contraption.PitchOrientedContraptionEntity cannon && cannon.getController() instanceof net.minecraft.world.level.block.entity.BlockEntity be)return actor(level,be.getBlockPos());
        if(tag.hasUUID("cmiOwner"))return new Actor(tag.getUUID("cmiOwner"),tag.getString("cmiIff"),tag.hasUUID("cmiPlatform")?tag.getUUID("cmiPlatform"):null);
        return new Actor(null,"",null);
    }
    /**
     * Historical attribution is accepted only in the complete shape written by CMI's launch
     * paths. An isolated owner UUID (or malformed platform field) is not provenance.
     * Version 1 marks new writes; the complete legacy tuple remains readable for in-flight saves.
     */
    public static Actor projectileAuthor(net.minecraft.nbt.CompoundTag tag){
        if(tag==null||!tag.hasUUID("cmiOwner")||!tag.contains("cmiIff",net.minecraft.nbt.Tag.TAG_STRING)||
                tag.contains("cmiPlatform")&&!tag.hasUUID("cmiPlatform"))return null;
        if(tag.contains("cmiLaunchAttributionVersion")&&
                (!tag.contains("cmiLaunchAttributionVersion",net.minecraft.nbt.Tag.TAG_INT)||tag.getInt("cmiLaunchAttributionVersion")!=1))return null;
        return Actor.historicalLaunch(tag.getUUID("cmiOwner"),tag.getString("cmiIff"),
                tag.hasUUID("cmiPlatform")?tag.getUUID("cmiPlatform"):null);
    }
    public static boolean requiresLaunchAttribution(net.minecraft.nbt.CompoundTag tag){
        return projectileAuthor(tag)==null;
    }
    public static Actor projectileActor(net.minecraft.nbt.CompoundTag tag,java.util.function.Supplier<Actor> nativeOwner){
        Actor historical=projectileAuthor(tag);if(historical!=null)return historical;
        Actor owner=nativeOwner==null?null:nativeOwner.get();return owner==null?new Actor(null,"",null):owner;
    }
    /** Called only from a launch path that has already resolved the active owner. */
    public static boolean markLaunchAttribution(net.minecraft.nbt.CompoundTag tag,ServerLevel level,Actor actor){
        return markLaunchAttribution(tag,identityConfirmed(level,actor));
    }
    static boolean markLaunchAttribution(net.minecraft.nbt.CompoundTag tag,boolean accredited){
        if(tag==null||!accredited)return false;
        tag.putInt("cmiLaunchAttributionVersion",1);
        return true;
    }
    /** Clear stale fields, validate before writing, and discard the tuple if its marker is rejected. */
    static boolean recordLaunchAttribution(net.minecraft.nbt.CompoundTag tag,Actor actor,boolean identityAccredited,
            java.util.function.Predicate<net.minecraft.nbt.CompoundTag> marker){
        clearLaunchAttribution(tag);
        if(tag==null||actor==null||actor.owner()==null||!identityAccredited)return false;
        tag.putUUID("cmiOwner",actor.owner());
        tag.putString("cmiIff",actor.iff()==null?"":actor.iff());
        if(actor.platform()!=null)tag.putUUID("cmiPlatform",actor.platform());
        if(marker==null||!marker.test(tag)||projectileAuthor(tag)==null){
            clearLaunchAttribution(tag);
            return false;
        }
        return true;
    }
    public static boolean recordLaunchAttribution(net.minecraft.nbt.CompoundTag tag,ServerLevel level,Actor actor){
        if(tag==null)return false;
        boolean accredited=identityConfirmed(level,actor);
        return recordLaunchAttribution(tag,actor,accredited,t->markLaunchAttribution(t,level,actor));
    }
    /** Keeps an existing accredited launch tuple immutable; only captures a missing/invalid one once. */
    public static Actor preserveOrRecordLaunchAttribution(net.minecraft.nbt.CompoundTag tag,ServerLevel level,Actor activeLauncher){
        if(!requiresLaunchAttribution(tag))return projectileAuthor(tag);
        boolean accredited=identityConfirmed(level,activeLauncher);
        return preserveOrRecordLaunchAttribution(tag,activeLauncher,accredited,
                t->markLaunchAttribution(t,level,activeLauncher));
    }
    static Actor preserveOrRecordLaunchAttribution(net.minecraft.nbt.CompoundTag tag,Actor activeLauncher,
            boolean identityAccredited,java.util.function.Predicate<net.minecraft.nbt.CompoundTag> marker){
        if(!requiresLaunchAttribution(tag))return projectileAuthor(tag);
        return recordLaunchAttribution(tag,activeLauncher,identityAccredited,marker)?projectileAuthor(tag):null;
    }
    public static void clearLaunchAttribution(net.minecraft.nbt.CompoundTag tag){
        if(tag==null)return;
        tag.remove("cmiOwner");tag.remove("cmiIff");tag.remove("cmiPlatform");tag.remove("cmiLaunchAttributionVersion");
    }
    public static boolean projectile(Entity e){
        if(e==null)return false;
        var key=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return projectileClassification(e.getClass(),key==null?null:key.toString(),e instanceof Projectile,e.getPersistentData());
    }
    /** Exact production classifier, factored so pinned CBC families can be exercised deterministically. */
    static boolean projectileClassification(Class<?> entityClass,String registryId,boolean vanillaProjectile,
                                            net.minecraft.nbt.CompoundTag launchData){
        return legacyProjectileClassification(entityClass,registryId,vanillaProjectile)||
                vanillaProjectile&&hasVersionedLaunchAttribution(launchData);
    }
    static boolean legacyProjectileClassification(Class<?> entityClass,String registryId,boolean vanillaProjectile){
        if(entityClass==null)return false;
        if(rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile.class.isAssignableFrom(entityClass)||
                riftyboi.cbcmodernwarfare.munitions.contraptions.MunitionsPhysicsContraptionEntity.class.isAssignableFrom(entityClass))return true;
        return registryId!=null&&WarnauticsNativeControlsPolicy.projectileId(registryId)||
                vanillaProjectile&&registryId!=null&&WARIUM_PROJECTILE_IDS.contains(registryId);
    }
    private static boolean hasVersionedLaunchAttribution(net.minecraft.nbt.CompoundTag data){
        return data!=null&&data.contains("cmiLaunchAttributionVersion",net.minecraft.nbt.Tag.TAG_INT)&&
                data.getInt("cmiLaunchAttributionVersion")==1&&projectileAuthor(data)!=null;
    }
    /** Destructive permission is a separate policy from recognition and preserves the legacy whitelist. */
    public static boolean neutralizable(Entity e){
        if(e==null)return false;var key=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return key!=null&&neutralizableClassification(key.toString(),e.getClass(),e instanceof Projectile);
    }
    static boolean neutralizableClassification(String registryId,Class<?> entityClass,boolean vanillaProjectile){
        boolean recognized=legacyProjectileClassification(entityClass,registryId,vanillaProjectile)&&
                !WarnauticsNativeControlsPolicy.projectileId(registryId);
        return NeutralizationPolicy.allows(registryId,recognized);
    }
    private static MilitaryContact entity(ServerLevel l,Entity e){var a=actor(l,e);return new MilitaryContact(new TargetId(TargetId.Kind.ENTITY,e.getUUID()),e.getBoundingBox().getCenter(),e.getDeltaMovement(),e.getBoundingBox(),a.owner(),a.platform(),projectile(e),e instanceof LivingEntity&&!e.fireImmune(),l.getGameTime());}
    private static MilitaryContact ship(ServerLevel l,SubLevelAccess s){var b=s.boundingBox();var id=s.getUniqueId();var a=SableOwnershipAdapter.actor(id,SableOwnershipAdapter.resolve(l,id));return MilitaryContact.sableSublevel(id,Ships.boundsCenter(s),Ships.velocityAt(l,s,Ships.boundsCenter(s)),new AABB(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()),a.owner(),l.getGameTime());}
    public static List<MilitaryContact> contacts(ServerLevel l){server(l);var old=CACHE.get(l);if(old!=null&&l.getGameTime()-old.tick()<10)return old.contacts();var out=new ArrayList<MilitaryContact>();int budget=4096;for(var e:l.getAllEntities()){if(--budget<0)break;if(e.isAlive()&&(e instanceof LivingEntity||projectile(e)||e instanceof com.simibubi.create.content.contraptions.AbstractContraptionEntity))out.add(entity(l,e));}var c=SubLevelContainer.getContainer(l);if(c!=null)for(var s:c.getAllSubLevels()){if(!s.isRemoved())out.add(ship(l,s));}var list=List.copyOf(out);CACHE.put(l,new Snapshot(l.getGameTime(),list));return list;}
    public static Optional<MilitaryContact> resolve(ServerLevel l,TargetId id){server(l);if(id.kind()==TargetId.Kind.ENTITY){var e=l.getEntity(id.uuid());return e==null||!e.isAlive()?Optional.empty():Optional.of(entity(l,e));}var c=SubLevelContainer.getContainer(l);var s=c==null?null:c.getSubLevel(id.uuid());return s==null||s.isRemoved()?Optional.empty():Optional.of(ship(l,s));}
    public static Relation relation(ServerLevel l,Actor a,MilitaryContact c){
        server(l);
        FtbDiplomacyAdapter.PairAssessment pair = a != null && c != null && a.owner() != null && c.owner() != null
                ? FtbDiplomacyAdapter.assessPair(a.owner(), c.owner()) : null;
        return relation(l, a, c, pair, null, null);
    }
    /**
     * Resolves Better Targeting contacts with the computer's complete native IFF context.
     * The supplied Allegiance is evidence only when its owner matches the confirmed CMI actor;
     * Iff.Side.ENEMY is never consumed as authorization.
     */
    public static Relation relation(ServerLevel level, Actor actor, MilitaryContact contact,
            Iff.Allegiance nativeAllegiance,
            Map<UUID, List<net.minecraft.server.level.ServerPlayer>> crewsBySublevel) {
        server(level);
        if (!nativeAllegianceMatches(actor, nativeAllegiance)) return Relation.UNKNOWN;
        FtbDiplomacyAdapter.PairAssessment pair = actor != null && contact != null && actor.owner() != null && contact.owner() != null
                ? FtbDiplomacyAdapter.assessPair(actor.owner(), contact.owner()) : null;
        return relation(level, actor, contact, pair, nativeAllegiance, crewsBySublevel);
    }
    private static Relation relation(ServerLevel l,Actor a,MilitaryContact c,
                                     FtbDiplomacyAdapter.PairAssessment pair,
                                     Iff.Allegiance nativeAllegiance,
                                     Map<UUID, List<net.minecraft.server.level.ServerPlayer>> crewsBySublevel){
        if(a==null||c==null||a.owner()==null)return Relation.UNKNOWN;
        Iff.Allegiance allegiance = nativeAllegiance == null
                ? Iff.Allegiance.of(l,a.owner(),"",List.of(),a.iff()==null?"":a.iff())
                : nativeAllegiance;
        if (!nativeAllegianceMatches(a, allegiance)) return Relation.UNKNOWN;
        Entity targetEntity=c.id().kind()==TargetId.Kind.ENTITY?l.getEntity(c.id().uuid()):null;
        if(targetEntity!=null&&net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(targetEntity.getType()).getNamespace().equals("minecolonies"))return Relation.FRIEND;
        boolean targetProjectile=attributedProjectile(targetEntity);
        Actor targetActor=targetProjectile?actor(l,targetEntity):new Actor(c.owner(),"",c.platform());
        if(samePlatformFriendly(a,targetActor,targetProjectile))return Relation.FRIEND;
        if(a.owner().equals(c.owner()))return Relation.FRIEND;
        if(c.id().kind()==TargetId.Kind.SABLE){var container=SubLevelContainer.getContainer(l);var s=container==null?null:container.getSubLevel(c.id().uuid());if(s!=null){var crews=crewsBySublevel==null?com.mrvew.firecontrol.target.Sensor.crews(l):crewsBySublevel;if(Iff.ship(l,allegiance,c.id().uuid(),s.getName(),crews.getOrDefault(c.id().uuid(),List.of()))==Iff.Side.FRIEND)return Relation.FRIEND;}}
        if(c.owner()!=null)return resolveKnownOwnerRelation(a.owner(),c.owner(),
                nativePlayerSide(l,allegiance,c.owner())==Iff.Side.FRIEND,
                pair==null?Relation.UNKNOWN:pair.observerRelation());
        if(c.id().kind()==TargetId.Kind.ENTITY&&l.getEntity(c.id().uuid()) instanceof Enemy)return Relation.ENEMY;
        return Relation.UNKNOWN;
    }
    /** Use Better Targeting's full player check when online; retain UUID-only evidence offline. */
    private static Iff.Side nativePlayerSide(ServerLevel level,Iff.Allegiance allegiance,UUID playerId){
        if(level==null||allegiance==null||allegiance.owner()==null||playerId==null)return Iff.Side.UNKNOWN;
        server(level);
        ServerPlayer player=level.getServer().getPlayerList().getPlayer(playerId);
        return resolveNativePlayerSide(playerId,player,
                online->Iff.player(level,allegiance,online),
                id->Iff.playerId(level,allegiance,id));
    }
    /** Shared production branch and deterministic seam for the online/offline native IFF choice. */
    static <P> Iff.Side resolveNativePlayerSide(UUID playerId,P onlinePlayer,
            Function<? super P,Iff.Side> onlineEvidence,Function<UUID,Iff.Side> uuidEvidence){
        if(playerId==null)return Iff.Side.UNKNOWN;
        Iff.Side side=onlinePlayer!=null
                ?onlineEvidence==null?null:onlineEvidence.apply(onlinePlayer)
                :uuidEvidence==null?null:uuidEvidence.apply(playerId);
        return side==null?Iff.Side.UNKNOWN:side;
    }
    public static boolean nativeAllegianceMatches(Actor actor, Iff.Allegiance allegiance) {
        return actor != null && actor.owner() != null && allegiance != null &&
                actor.owner().equals(allegiance.owner());
    }
    /** Native allied IFF remains a friend signal; only FTB/CMI diplomacy may establish directed hostility. */
    static Relation resolveKnownOwnerRelation(UUID observerOwner, UUID targetOwner, boolean nativeIffFriend,
                                              Relation diplomaticRelation) {
        if(observerOwner==null)return Relation.UNKNOWN;
        if(targetOwner!=null&&observerOwner.equals(targetOwner))return Relation.FRIEND;
        if(nativeIffFriend)return Relation.FRIEND;
        return diplomaticRelation==null?Relation.UNKNOWN:diplomaticRelation;
    }
    static boolean samePlatformFriendly(Actor observer,Actor target,boolean targetProjectile){
        return observer!=null&&target!=null&&samePlatformFriendly(observer.platform(),target.platform(),
                observer.historicalLaunch(),target.historicalLaunch(),targetProjectile);
    }
    static boolean samePlatformFriendly(UUID observerPlatform,UUID targetPlatform,boolean targetProjectile){
        return samePlatformFriendly(observerPlatform,targetPlatform,false,false,targetProjectile);
    }
    static boolean samePlatformFriendly(UUID observerPlatform,UUID targetPlatform,boolean observerHistorical,
            boolean targetHistorical,boolean targetProjectile){
        return !observerHistorical&&!targetHistorical&&!targetProjectile&&observerPlatform!=null&&
                observerPlatform.equals(targetPlatform);
    }
    /** Both vanilla projectiles and CMI's already-recognized non-Projectile munitions carry launch context. */
    static boolean attributedProjectile(Entity entity){
        return entity!=null&&usesProjectileAttribution(entity instanceof Projectile,projectile(entity));
    }
    static boolean usesProjectileAttribution(boolean nativeProjectile,boolean recognizedNonProjectileMunition){
        return nativeProjectile||recognizedNonProjectileMunition;
    }
    /** Fresh, pairwise operational classification and combat permission for a target identity. */
    public static OperationalCore.Decision operationalDecision(ServerLevel level, Actor observer, MilitaryContact observed){
        return operationalDecision(level, observer, observed==null?null:observed.id());
    }
    public static OperationalCore.Decision operationalDecision(ServerLevel level, Actor observer, TargetId targetId){
        return operationalDecision(level, observer, targetId, null, null);
    }
    /** Fresh pairwise authorization using Better Targeting's full native IFF evidence. */
    public static OperationalCore.Decision operationalDecision(ServerLevel level, Actor observer, TargetId targetId,
            Iff.Allegiance nativeAllegiance,
            Map<UUID, List<net.minecraft.server.level.ServerPlayer>> crewsBySublevel){
        if(level==null||observer==null||targetId==null||targetId.uuid()==null)return OperationalCore.evaluate(null);
        server(level);
        if(nativeAllegiance!=null&&!nativeAllegianceMatches(observer,nativeAllegiance))return OperationalCore.evaluate(null);
        var current=resolve(level,targetId);
        if(current.isEmpty())return OperationalCore.evaluate(new OperationalCore.Evidence(targetId,false,
                new OperationalCore.Identity(observer.owner(),observer.platform(),confirmedIdentity(level,observer),observer.historicalLaunch()),
                new OperationalCore.Identity(null,null,false),new OperationalCore.Diplomacy(false,Relation.UNKNOWN,false,false,false,false),
                new OperationalCore.Territory(false,false,false,FtbDiplomacyProperties.TerritorialPolicy.WARNING,false),
                new OperationalCore.Protection(true,true,true,true),false));
        MilitaryContact contact=current.get();
        Actor targetActor;
        Entity targetEntity=null;
        if(targetId.kind()==TargetId.Kind.ENTITY){
            targetEntity=level.getEntity(targetId.uuid());
            targetActor=targetEntity==null?new Actor(null,"",null):actor(level,targetEntity);
        }else targetActor=new Actor(contact.owner(),"",contact.platform());
        FtbDiplomacyAdapter.PairAssessment pair=observer.owner()!=null&&targetActor.owner()!=null
                ?FtbDiplomacyAdapter.assessPair(observer.owner(),targetActor.owner()):null;
        Relation relation=relation(level,observer,contact,pair,nativeAllegiance,crewsBySublevel);
        boolean hostileMob=targetEntity instanceof Enemy&&targetActor.owner()==null;
        boolean observerConfirmed=confirmedIdentity(level,observer);
        // Projectile platform data identifies the historical launch context, not current Sable ownership.
        boolean targetConfirmed=targetActor.owner()!=null&&
                (targetActor.historicalLaunch()||confirmedIdentity(level,targetActor));
        FtbTerritoryAdapter.TerritoryPair territoryViews=FtbTerritoryAdapter.resolvePair(
                level,contact.position(),observer.owner(),targetActor.owner());
        FtbTerritoryAdapter.Territory observerTerritory=territoryViews.first();
        FtbTerritoryAdapter.Territory targetTerritory=territoryViews.second();
        boolean territoryKnown=knownTerritory(observerTerritory.status());
        boolean targetInsideOwnClaim=pair!=null&&pair.available()&&!pair.contradictory()&&
                observerTerritory.status()==FtbTerritoryAdapter.Status.CLAIMED&&
                observerTerritory.teamMember()&&pair.observerTeamId()!=null&&
                pair.observerTeamId().equals(observerTerritory.teamId())&&
                targetTerritory.status()==FtbTerritoryAdapter.Status.CLAIMED&&
                observerTerritory.teamId().equals(targetTerritory.teamId())&&
                !targetTerritory.teamMember()&&!targetTerritory.ally();
        boolean targetClaimMemberOrAlly=targetTerritory.status()==FtbTerritoryAdapter.Status.CLAIMED&&
                (targetTerritory.teamMember()||targetTerritory.ally());
        FtbDiplomacyProperties.TerritorialPolicy policy=targetInsideOwnClaim
                ?FtbDiplomacyAdapter.territorialPolicy(observerTerritory.teamId())
                :FtbDiplomacyProperties.TerritorialPolicy.WARNING;
        boolean defensiveAllowed=targetInsideOwnClaim&&FtbTerritoryAdapter.allowsDefensiveCombat(
                observerTerritory,targetTerritory,observer,targetActor,observerConfirmed&&targetConfirmed,pair,policy);
        boolean independent=independentCombatProtection(level,contact.position());
        boolean pvpBlocked=targetEntity instanceof net.minecraft.world.entity.player.Player&&
                targetTerritory.status()==FtbTerritoryAdapter.Status.CLAIMED&&!targetTerritory.allowPvp();
        boolean iffClaim=landIffClaimProtected(level,observer,contact.position(),nativeAllegiance);
        FtbTerritoryAdapter.Action action=targetEntity instanceof net.minecraft.world.entity.player.Player
                ?FtbTerritoryAdapter.Action.PVP:FtbTerritoryAdapter.Action.GENERAL;
        boolean ftbProtected=FtbTerritoryAdapter.isProtected(observerTerritory,observer.owner(),action);
        OperationalCore.Diplomacy diplomacy=new OperationalCore.Diplomacy(pair!=null&&pair.available(),relation,
                pair!=null&&pair.observerDirectedHostility(),pair!=null&&pair.targetDirectedHostility(),
                pair!=null&&pair.reciprocalWar(),pair!=null&&pair.contradictory());
        OperationalCore.Decision decision=OperationalCore.evaluate(new OperationalCore.Evidence(targetId,true,
                new OperationalCore.Identity(observer.owner(),observer.platform(),observerConfirmed,observer.historicalLaunch()),
                new OperationalCore.Identity(targetActor.owner(),targetActor.platform(),targetConfirmed,targetActor.historicalLaunch()),diplomacy,
                new OperationalCore.Territory(territoryKnown,targetInsideOwnClaim,targetClaimMemberOrAlly,policy,defensiveAllowed),
                new OperationalCore.Protection(independent,pvpBlocked,iffClaim,ftbProtected),hostileMob));
        FtbTerritoryAdapter.notifyIncursionIfWarning(level,observerTerritory,
                pair==null?null:pair.targetTeamId(),decision.state(),policy);
        return decision;
    }
    private static boolean knownTerritory(FtbTerritoryAdapter.Status status){
        return status==FtbTerritoryAdapter.Status.UNCLAIMED||status==FtbTerritoryAdapter.Status.CLAIMED;
    }
    private static boolean confirmedIdentity(ServerLevel level,Actor actor){
        if(actor==null||actor.owner()==null)return false;
        if(!actor.hasCurrentPlatformMembership())return true;
        var ownership=SableOwnershipAdapter.resolve(level,actor.platform());
        return identityConfirmation(true,false,ownership!=null&&ownership.confirmed()&&actor.owner().equals(ownership.playerId()));
    }
    static boolean identityConfirmation(boolean ownerPresent,boolean historicalLaunch,boolean currentPlatformOwnerConfirmed){
        return ownerPresent&&(historicalLaunch||currentPlatformOwnerConfirmed);
    }
    /** Public for the scoped launch writers; active Sable actors are checked against Cleanup. */
    public static boolean identityConfirmed(ServerLevel level,Actor actor){
        return level!=null&&actor!=null&&actor.owner()!=null&&confirmedIdentity(level,actor);
    }
    private static boolean independentCombatProtection(ServerLevel level,Vec3 position){
        BlockPos block=FtbTerritoryAdapter.validatedBlockPos(position,level.getMinBuildHeight(),level.getMaxBuildHeight());
        if(block==null||!level.getWorldBorder().isWithinBounds(block)||!level.hasChunkAt(block))return true;
        return net.neoforged.fml.ModList.get().isLoaded("minecolonies")&&
                com.minecolonies.api.colony.IColonyManager.getInstance().isCoordinateInAnyColony(level,block);
    }
    private static boolean landIffClaimProtected(ServerLevel level,Actor actor,Vec3 position,Iff.Allegiance nativeAllegiance){
        if(actor==null||actor.owner()==null)return false;
        BlockPos block=FtbTerritoryAdapter.validatedBlockPos(position,level.getMinBuildHeight(),level.getMaxBuildHeight());
        if(block==null)return true;
        if(nativeAllegiance!=null&&!nativeAllegianceMatches(actor,nativeAllegiance))return true;
        var allegiance=nativeAllegiance==null
                ?Iff.Allegiance.of(level,actor.owner(),"",List.of(),actor.iff()==null?"":actor.iff())
                :nativeAllegiance;
        return Iff.claim(level,allegiance,new net.minecraft.world.level.ChunkPos(block))==Iff.Side.FRIEND;
    }
    public static boolean canEngage(ServerLevel l,Actor a,MilitaryContact c){
        return operationalDecision(l,a,c).combatAuthorized();
    }
    /** Strict hostile combat gate for interceptors with a separate destructive-permission policy. */
    public static boolean canEngageWithoutTerritorialDefense(ServerLevel level,Actor observer,MilitaryContact observed){
        if(level==null||observer==null||observed==null||observed.id()==null||observed.id().kind()!=TargetId.Kind.ENTITY)return false;
        server(level);
        var current=resolve(level,observed.id());
        if(current.isEmpty())return false;
        Entity target=level.getEntity(observed.id().uuid());
        if(target==null||!target.isAlive()||target.level()!=level||level.getEntity(target.getUUID())!=target)return false;
        Actor targetActor=actor(level,target);
        Relation currentRelation=relation(level,observer,current.get());
        boolean protectedTarget=isProtectedForEntityDamage(level,observer,target);
        return NeutralizationPolicy.allowsStrictHostileTargeting(true,identityConfirmed(level,observer),
                targetActor.owner()!=null&&(targetActor.historicalLaunch()||identityConfirmed(level,targetActor)),
                currentRelation,protectedTarget);
    }
    /** Strict legacy corridor gate: contextual territorial defense cannot make a hull penetrable. */
    public static boolean canEngageForTransit(ServerLevel l,Actor a,MilitaryContact c){
        return operationalDecision(l,a,c).transitAuthorized();
    }
    public static boolean isProtected(ServerLevel level,Actor actor,Vec3 position){
        return isProtectedForAction(level,actor,position,FtbTerritoryAdapter.Action.GENERAL,false);
    }
    public static boolean isProtectedFromExplosionTerrain(ServerLevel level,Actor actor,Vec3 position,boolean accreditedExplosion){
        return isProtectedForAction(level,actor,position,FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN,accreditedExplosion);
    }
    public static boolean isProtectedForEntityDamage(ServerLevel level,Actor actor,Entity target){
        if(target==null)return true;
        FtbTerritoryAdapter.Action action=target instanceof net.minecraft.world.entity.player.Player
                ?FtbTerritoryAdapter.Action.PVP:FtbTerritoryAdapter.Action.GENERAL;
        return isProtectedForAction(level,actor,target.position(),action,false);
    }
    /** MineColonies and native IFF-claim protection without a duplicate FTB Chunks lookup. */
    public static boolean isIndependentlyProtected(ServerLevel level,Actor actor,BlockPos block){
        if(level==null||actor==null)return true;
        try {
            server(level);
            if(block==null||!level.getWorldBorder().isWithinBounds(block)||!level.hasChunkAt(block))return true;
            return independentlyProtectedAtLoadedBlock(level,actor,block);
        } catch(RuntimeException unavailable) {
            return true;
        }
    }
    /**
     * Chunk-specific transit check after TrajectorySafety has freshly authorized one exact target.
     * The only bypass is the actor's current FTB member claim; MineColonies and all other claims
     * remain protected. Iff.claim's FRIEND result is the same FTB Chunks membership signal here.
     */
    public static boolean isProtectedForAuthorizedTransitChunk(ServerLevel level, Actor actor, BlockPos block,
            boolean targetCurrentlyAuthorized, UUID effectiveTeamId) {
        if (level == null || actor == null || actor.owner() == null) return true;
        try {
            server(level);
            if (block == null || block.getY() < level.getMinBuildHeight() || block.getY() >= level.getMaxBuildHeight() ||
                    !level.getWorldBorder().isWithinBounds(block) || !level.hasChunkAt(block)) return true;
            FtbTerritoryAdapter.Territory territory = FtbTerritoryAdapter.resolve(level, block, actor.owner());
            boolean colonyProtected = net.neoforged.fml.ModList.get().isLoaded("minecolonies") &&
                    com.minecolonies.api.colony.IColonyManager.getInstance().isCoordinateInAnyColony(level, block);
            boolean sameEffectiveTeam = territory.teamId() != null &&
                    territory.teamId().equals(effectiveTeamId) && territory.teamMember();
            boolean ownClaimTransit = FtbTerritoryAdapter.allowsOwnClaimTransit(territory, true,
                    targetCurrentlyAuthorized, sameEffectiveTeam, colonyProtected);
            if (colonyProtected) return true;
            if (ownClaimTransit) return false;

            var allegiance = Iff.Allegiance.of(level, actor.owner(), "", List.of(), actor.iff() == null ? "" : actor.iff());
            if (Iff.claim(level, allegiance, new net.minecraft.world.level.ChunkPos(block)) == Iff.Side.FRIEND)
                return true;
            return FtbTerritoryAdapter.isProtected(territory, actor.owner(), FtbTerritoryAdapter.Action.GENERAL);
        } catch (RuntimeException unavailable) {
            return true;
        }
    }
    private static boolean isProtectedForAction(ServerLevel level,Actor actor,Vec3 position,FtbTerritoryAdapter.Action action,boolean accreditedExplosion){
        if(level==null||actor==null||action==null)return true;
        server(level);
        BlockPos block=FtbTerritoryAdapter.validatedBlockPos(position,level.getMinBuildHeight(),level.getMaxBuildHeight());
        if(block==null||!level.getWorldBorder().isWithinBounds(block)||!level.hasChunkAt(block))return true;
        if(independentlyProtectedAtLoadedBlock(level,actor,block))return true;
        return action==FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN
                ?FtbTerritoryAdapter.isProtectedExplosion(level,actor,position,accreditedExplosion)
                :FtbTerritoryAdapter.isProtected(level,actor,position,action);
    }
    private static boolean independentlyProtectedAtLoadedBlock(ServerLevel level,Actor actor,BlockPos block){
        boolean colonyProtected=net.neoforged.fml.ModList.get().isLoaded("minecolonies")&&
                com.minecolonies.api.colony.IColonyManager.getInstance().isCoordinateInAnyColony(level,block);
        if(independentProtectionBlocks(colonyProtected,false))return true;
        // Preserve the established IFF territorial friend signal. Its ENEMY result is never an authorization.
        if(actor.owner()!=null){
            var allegiance=Iff.Allegiance.of(level,actor.owner(),"",List.of(),actor.iff()==null?"":actor.iff());
            if(independentProtectionBlocks(false,
                    Iff.claim(level,allegiance,new net.minecraft.world.level.ChunkPos(block))==Iff.Side.FRIEND))return true;
        }
        return false;
    }
    /** Independent CMI safeguards remain authoritative regardless of FTB territorial policy. */
    public static boolean independentProtectionBlocks(boolean mineColoniesProtected,boolean iffFriend){
        return mineColoniesProtected||iffFriend;
    }
    public static boolean reserve(ServerLevel l,TargetId threat,UUID interceptor,int ttl){server(l);return RESERVED.computeIfAbsent(l,k->new ReservationBook<>()).reserve(threat,interceptor,l.getGameTime(),ttl);}
    public static void release(ServerLevel l,TargetId threat,UUID interceptor){server(l);var m=RESERVED.get(l);if(m!=null)m.release(threat,interceptor);}
    private record NeutralizationCandidate(Entity entity,String registryId,boolean recognized,
            boolean attackerConfirmed,boolean targetAttributed,Relation relation,boolean protectedTarget){
        boolean authorized(){
            return NeutralizationPolicy.authorizes(registryId,true,recognized,attackerConfirmed,
                    targetAttributed,relation,protectedTarget);
        }
        boolean execute(){
            return NeutralizationPolicy.executeIfAuthorized(registryId,true,recognized,attackerConfirmed,
                    targetAttributed,relation,protectedTarget,entity::discard);
        }
    }
    private static NeutralizationCandidate currentNeutralizationCandidate(ServerLevel level,Actor observer,MilitaryContact observed){
        if(level==null||observer==null||observed==null||observed.id()==null||observed.id().kind()!=TargetId.Kind.ENTITY)return null;
        server(level);
        var current=resolve(level,observed.id());
        if(current.isEmpty())return null;
        Entity target=level.getEntity(observed.id().uuid());
        if(target==null||!target.isAlive()||target.level()!=level||level.getEntity(target.getUUID())!=target)return null;
        var key=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String registryId=key==null?null:key.toString();
        boolean recognized=legacyProjectileClassification(target.getClass(),registryId,target instanceof Projectile)&&
                !WarnauticsNativeControlsPolicy.projectileId(registryId);
        Actor targetActor=actor(level,target);
        boolean targetAttributed=targetActor.owner()!=null&&
                (targetActor.historicalLaunch()||identityConfirmed(level,targetActor));
        Relation currentRelation=relation(level,observer,current.get());
        boolean protectedTarget=isProtectedForEntityDamage(level,observer,target);
        return new NeutralizationCandidate(target,registryId,recognized,
                identityConfirmed(level,observer),targetAttributed,currentRelation,protectedTarget);
    }
    public static boolean canNeutralize(ServerLevel level,Actor observer,MilitaryContact observed){
        var candidate=currentNeutralizationCandidate(level,observer,observed);
        return candidate!=null&&candidate.authorized();
    }
    public static boolean neutralize(ServerLevel level,Actor observer,MilitaryContact observed){
        var candidate=currentNeutralizationCandidate(level,observer,observed);
        return candidate!=null&&candidate.execute();
    }
    public static void invalidateContacts(ServerLevel level){server(level);CACHE.remove(level);}
    public static void clear(){CACHE.clear();RESERVED.clear();}
}
