package local.cmi.core;
import java.util.*;
import com.mrvew.firecontrol.iff.*;
import com.mrvew.firecontrol.ship.Ships;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.*;
import local.cmi.diplomacy.FtbDiplomacyAdapter;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.FtbTerritoryAdapter;
/** Server-thread shared contact snapshots; references are resolved afresh for every engagement. */
public final class CombatServices {
    private CombatServices(){}
    private record Snapshot(long tick,List<MilitaryContact> contacts){}
    private static final Map<ServerLevel,Snapshot> CACHE=new WeakHashMap<>();
    private static final Map<ServerLevel,ReservationBook<TargetId>> RESERVED=new WeakHashMap<>();
    private static void server(ServerLevel l){if(!l.getServer().isSameThread())throw new IllegalStateException("CMI world access off server thread");}
    public static Actor actor(ServerLevel level,BlockPos pos){
        server(level);
        UUID subLevelId=platform(level,pos);
        if(subLevelId!=null){
            var ownership=SableOwnershipAdapter.resolve(level,subLevelId);
            var block=level.getBlockEntity(pos);
            if(block instanceof com.mrvew.firecontrol.block.BallisticComputerBlockEntity computer)
                return SableOwnershipAdapter.actorWithNativeIff(subLevelId,ownership,computer.owner(),computer.iffCode());
            return SableOwnershipAdapter.actor(subLevelId,ownership);
        }
        var claimed=CmiData.get(level).claim(pos);if(claimed!=null)return activeLandClaim(claimed);
        var be=level.getBlockEntity(pos);
        if(be!=null&&be.getPersistentData().hasUUID("cmiOwner")){var t=be.getPersistentData();return new Actor(t.getUUID("cmiOwner"),t.getString("cmiIff"),null);}
        if(be instanceof com.mrvew.firecontrol.block.BallisticComputerBlockEntity computer)return new Actor(computer.owner(),computer.iffCode(),null);
        return new Actor(null,"",null);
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
    static Actor projectileAuthor(net.minecraft.nbt.CompoundTag tag){return tag!=null&&tag.hasUUID("cmiOwner")?new Actor(tag.getUUID("cmiOwner"),tag.getString("cmiIff"),tag.hasUUID("cmiPlatform")?tag.getUUID("cmiPlatform"):null):null;}
    static Actor projectileActor(net.minecraft.nbt.CompoundTag tag,java.util.function.Supplier<Actor> nativeOwner){
        Actor historical=projectileAuthor(tag);if(historical!=null)return historical;
        Actor owner=nativeOwner==null?null:nativeOwner.get();return owner==null?new Actor(null,"",null):owner;
    }
    static Actor activeLandClaim(Actor stored){
        if(stored==null)return null;
        return stored.platform()==null?stored:new Actor(null,"",stored.platform());
    }
    public static boolean projectile(Entity e){
        if(e instanceof rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile||e instanceof riftyboi.cbcmodernwarfare.munitions.contraptions.MunitionsPhysicsContraptionEntity)return true;
        if(!(e instanceof Projectile))return false;
        String type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
        return Set.of("wariumce:fire_spear_rocket_projectile","wariumce:radar_spear_missile_projectile","wariumce:seeker_spear_missile_projectile","wariumce:large_rocket","wariumce:cluster_rocket","wariumce:ir_missile").contains(type);
    }
    /** Destructive permission is a separate policy from recognition and preserves the legacy whitelist. */
    public static boolean neutralizable(Entity e){
        if(e==null)return false;var key=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return key!=null&&NeutralizationPolicy.allows(key.toString(),projectile(e));
    }
    private static MilitaryContact entity(ServerLevel l,Entity e){var a=actor(l,e);return new MilitaryContact(new TargetId(TargetId.Kind.ENTITY,e.getUUID()),e.getBoundingBox().getCenter(),e.getDeltaMovement(),e.getBoundingBox(),a.owner(),a.platform(),projectile(e),e instanceof LivingEntity&&!e.fireImmune(),l.getGameTime());}
    private static MilitaryContact ship(ServerLevel l,SubLevelAccess s){var b=s.boundingBox();var id=s.getUniqueId();var a=SableOwnershipAdapter.actor(id,SableOwnershipAdapter.resolve(l,id));return new MilitaryContact(new TargetId(TargetId.Kind.SABLE,id),Ships.boundsCenter(s),Ships.velocityAt(l,s,Ships.boundsCenter(s)),new AABB(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()),a.owner(),id,false,CmiData.get(l).hot(id),l.getGameTime());}
    public static List<MilitaryContact> contacts(ServerLevel l){server(l);var old=CACHE.get(l);if(old!=null&&l.getGameTime()-old.tick()<10)return old.contacts();var out=new ArrayList<MilitaryContact>();int budget=4096;for(var e:l.getAllEntities()){if(--budget<0)break;if(e.isAlive()&&(e instanceof LivingEntity||projectile(e)||e instanceof com.simibubi.create.content.contraptions.AbstractContraptionEntity))out.add(entity(l,e));}var c=SubLevelContainer.getContainer(l);if(c!=null)for(var s:c.getAllSubLevels()){if(!s.isRemoved())out.add(ship(l,s));}var list=List.copyOf(out);CACHE.put(l,new Snapshot(l.getGameTime(),list));return list;}
    public static Optional<MilitaryContact> resolve(ServerLevel l,TargetId id){server(l);if(id.kind()==TargetId.Kind.ENTITY){var e=l.getEntity(id.uuid());return e==null||!e.isAlive()?Optional.empty():Optional.of(entity(l,e));}var c=SubLevelContainer.getContainer(l);var s=c==null?null:c.getSubLevel(id.uuid());return s==null||s.isRemoved()?Optional.empty():Optional.of(ship(l,s));}
    public static Relation relation(ServerLevel l,Actor a,MilitaryContact c){
        server(l);
        FtbDiplomacyAdapter.PairAssessment pair = a != null && c != null && a.owner() != null && c.owner() != null
                ? FtbDiplomacyAdapter.assessPair(a.owner(), c.owner()) : null;
        return relation(l, a, c, pair);
    }
    private static Relation relation(ServerLevel l,Actor a,MilitaryContact c,
                                     FtbDiplomacyAdapter.PairAssessment pair){
        if(a==null||c==null||a.owner()==null)return Relation.UNKNOWN;
        Entity targetEntity=c.id().kind()==TargetId.Kind.ENTITY?l.getEntity(c.id().uuid()):null;
        if(targetEntity!=null&&net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(targetEntity.getType()).getNamespace().equals("minecolonies"))return Relation.FRIEND;
        if(samePlatformFriendly(a.platform(),c.platform(),targetEntity instanceof Projectile))return Relation.FRIEND;
        if(a.owner().equals(c.owner()))return Relation.FRIEND;
        var allegiance=Iff.Allegiance.of(l,a.owner(),"",List.of(),a.iff()==null?"":a.iff());
        if(c.id().kind()==TargetId.Kind.SABLE){var container=SubLevelContainer.getContainer(l);var s=container==null?null:container.getSubLevel(c.id().uuid());if(s!=null&&Iff.ship(l,allegiance,c.id().uuid(),s.getName(),com.mrvew.firecontrol.target.Sensor.crews(l).getOrDefault(c.id().uuid(),List.of()))==Iff.Side.FRIEND)return Relation.FRIEND;}
        if(c.owner()!=null)return resolveKnownOwnerRelation(a.owner(),c.owner(),Iff.playerId(l,allegiance,c.owner())==Iff.Side.FRIEND,
                pair==null?Relation.UNKNOWN:pair.observerRelation());
        if(c.id().kind()==TargetId.Kind.ENTITY&&l.getEntity(c.id().uuid()) instanceof Enemy)return Relation.ENEMY;
        return Relation.UNKNOWN;
    }
    /** Native allied IFF remains a friend signal; only FTB/CMI diplomacy may establish directed hostility. */
    static Relation resolveKnownOwnerRelation(UUID observerOwner, UUID targetOwner, boolean nativeIffFriend,
                                              Relation diplomaticRelation) {
        if(observerOwner==null)return Relation.UNKNOWN;
        if(targetOwner!=null&&observerOwner.equals(targetOwner))return Relation.FRIEND;
        if(nativeIffFriend)return Relation.FRIEND;
        return diplomaticRelation==null?Relation.UNKNOWN:diplomaticRelation;
    }
    static boolean samePlatformFriendly(UUID observerPlatform,UUID targetPlatform,boolean targetProjectile){
        return !targetProjectile&&observerPlatform!=null&&observerPlatform.equals(targetPlatform);
    }
    /** Fresh, pairwise operational classification and combat permission for a target identity. */
    public static OperationalCore.Decision operationalDecision(ServerLevel level, Actor observer, MilitaryContact observed){
        return operationalDecision(level, observer, observed==null?null:observed.id());
    }
    public static OperationalCore.Decision operationalDecision(ServerLevel level, Actor observer, TargetId targetId){
        if(level==null||observer==null||targetId==null||targetId.uuid()==null)return OperationalCore.evaluate(null);
        server(level);
        var current=resolve(level,targetId);
        if(current.isEmpty())return OperationalCore.evaluate(new OperationalCore.Evidence(targetId,false,
                new OperationalCore.Identity(observer.owner(),observer.platform(),confirmedIdentity(level,observer)),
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
        Relation relation=relation(level,observer,contact,pair);
        boolean hostileMob=targetEntity instanceof Enemy&&targetActor.owner()==null;
        boolean observerConfirmed=confirmedIdentity(level,observer);
        // Projectile platform data identifies the historical launch context, not current Sable ownership.
        boolean targetConfirmed=targetActor.owner()!=null&&
                (targetEntity instanceof Projectile||confirmedIdentity(level,targetActor));
        FtbTerritoryAdapter.Territory observerTerritory=FtbTerritoryAdapter.resolve(level,contact.position(),observer.owner());
        FtbTerritoryAdapter.Territory targetTerritory=FtbTerritoryAdapter.resolve(level,contact.position(),targetActor.owner());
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
        boolean iffClaim=landIffClaimProtected(level,observer,contact.position());
        FtbTerritoryAdapter.Action action=targetEntity instanceof net.minecraft.world.entity.player.Player
                ?FtbTerritoryAdapter.Action.PVP:FtbTerritoryAdapter.Action.GENERAL;
        boolean ftbProtected=FtbTerritoryAdapter.isProtected(level,observer,contact.position(),action);
        OperationalCore.Diplomacy diplomacy=new OperationalCore.Diplomacy(pair!=null&&pair.available(),relation,
                pair!=null&&pair.observerDirectedHostility(),pair!=null&&pair.targetDirectedHostility(),
                pair!=null&&pair.reciprocalWar(),pair!=null&&pair.contradictory());
        return OperationalCore.evaluate(new OperationalCore.Evidence(targetId,true,
                new OperationalCore.Identity(observer.owner(),observer.platform(),observerConfirmed),
                new OperationalCore.Identity(targetActor.owner(),targetActor.platform(),targetConfirmed),diplomacy,
                new OperationalCore.Territory(territoryKnown,targetInsideOwnClaim,targetClaimMemberOrAlly,policy,defensiveAllowed),
                new OperationalCore.Protection(independent,pvpBlocked,iffClaim,ftbProtected),hostileMob));
    }
    private static boolean knownTerritory(FtbTerritoryAdapter.Status status){
        return status==FtbTerritoryAdapter.Status.UNCLAIMED||status==FtbTerritoryAdapter.Status.CLAIMED;
    }
    private static boolean confirmedIdentity(ServerLevel level,Actor actor){
        if(actor==null||actor.owner()==null)return false;
        if(actor.platform()==null)return true;
        var ownership=SableOwnershipAdapter.resolve(level,actor.platform());
        return ownership!=null&&ownership.confirmed()&&actor.owner().equals(ownership.playerId());
    }
    private static boolean independentCombatProtection(ServerLevel level,Vec3 position){
        BlockPos block=FtbTerritoryAdapter.validatedBlockPos(position,level.getMinBuildHeight(),level.getMaxBuildHeight());
        if(block==null||!level.getWorldBorder().isWithinBounds(block)||!level.hasChunkAt(block))return true;
        return net.neoforged.fml.ModList.get().isLoaded("minecolonies")&&
                com.minecolonies.api.colony.IColonyManager.getInstance().isCoordinateInAnyColony(level,block);
    }
    private static boolean landIffClaimProtected(ServerLevel level,Actor actor,Vec3 position){
        if(actor==null||actor.owner()==null)return false;
        BlockPos block=FtbTerritoryAdapter.validatedBlockPos(position,level.getMinBuildHeight(),level.getMaxBuildHeight());
        if(block==null)return true;
        var allegiance=Iff.Allegiance.of(level,actor.owner(),"",List.of(),actor.iff()==null?"":actor.iff());
        return Iff.claim(level,allegiance,new net.minecraft.world.level.ChunkPos(block))==Iff.Side.FRIEND;
    }
    public static boolean canEngage(ServerLevel l,Actor a,MilitaryContact c){
        return operationalDecision(l,a,c).combatAuthorized();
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
    private static boolean isProtectedForAction(ServerLevel level,Actor actor,Vec3 position,FtbTerritoryAdapter.Action action,boolean accreditedExplosion){
        if(level==null||actor==null||action==null)return true;
        server(level);
        BlockPos block=FtbTerritoryAdapter.validatedBlockPos(position,level.getMinBuildHeight(),level.getMaxBuildHeight());
        if(block==null||!level.getWorldBorder().isWithinBounds(block)||!level.hasChunkAt(block))return true;
        boolean colonyProtected=net.neoforged.fml.ModList.get().isLoaded("minecolonies")&&
                com.minecolonies.api.colony.IColonyManager.getInstance().isCoordinateInAnyColony(level,block);
        if(independentProtectionBlocks(colonyProtected,false))return true;
        // Preserve the established IFF territorial friend signal. Its ENEMY result is never an authorization.
        if(actor.owner()!=null){
            var allegiance=Iff.Allegiance.of(level,actor.owner(),"",List.of(),actor.iff()==null?"":actor.iff());
            if(independentProtectionBlocks(false,
                    Iff.claim(level,allegiance,new net.minecraft.world.level.ChunkPos(block))==Iff.Side.FRIEND))return true;
        }
        return action==FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN
                ?FtbTerritoryAdapter.isProtectedExplosion(level,actor,position,accreditedExplosion)
                :FtbTerritoryAdapter.isProtected(level,actor,position,action);
    }
    /** Independent CMI safeguards remain authoritative regardless of FTB territorial policy. */
    public static boolean independentProtectionBlocks(boolean mineColoniesProtected,boolean iffFriend){
        return mineColoniesProtected||iffFriend;
    }
    public static boolean reserve(ServerLevel l,TargetId threat,UUID interceptor,int ttl){server(l);return RESERVED.computeIfAbsent(l,k->new ReservationBook<>()).reserve(threat,interceptor,l.getGameTime(),ttl);}
    public static void release(ServerLevel l,TargetId threat,UUID interceptor){server(l);var m=RESERVED.get(l);if(m!=null)m.release(threat,interceptor);}
    public static boolean neutralize(ServerLevel l,Actor actor,MilitaryContact contact){server(l);if(!contact.projectile()||!canEngage(l,actor,contact)||contact.id().kind()!=TargetId.Kind.ENTITY)return false;var e=l.getEntity(contact.id().uuid());if(e==null||!neutralizable(e))return false;e.discard();return true;}
    public static void invalidateContacts(ServerLevel level){server(level);CACHE.remove(level);}
    public static void clear(){CACHE.clear();RESERVED.clear();}
}
