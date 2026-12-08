package local.cmi;
import com.mojang.brigadier.arguments.*;
import java.util.UUID;
import java.util.List;
import local.cmi.core.*;
import local.cmi.diplomacy.FtbTerritoryExplosionContext;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.network.FtbDiplomacyNetwork;
import local.cmi.diplomacy.FtbDiplomacyService;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.commands.Commands;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.*;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import com.swigbox.sablecleanup.api.SubLevelOwnerChangedEvent;

@Mod(CreateMilitaryIntegration.ID)
public final class CreateMilitaryIntegration {
    public static final String ID="create_military_integration";
    public CreateMilitaryIntegration(){FtbDiplomacyProperties.register();var container=ModLoadingContext.get().getActiveContainer();container.registerConfig(ModConfig.Type.SERVER,CmiConfig.SERVER_SPEC);container.getEventBus().addListener(this::configReloading);container.getEventBus().addListener(this::configUnloading);container.getEventBus().addListener(FtbDiplomacyNetwork::register);NeoForge.EVENT_BUS.addListener(this::commands);NeoForge.EVENT_BUS.addListener(this::stopped);NeoForge.EVENT_BUS.addListener(this::loggedOut);NeoForge.EVENT_BUS.addListener(this::spawned);NeoForge.EVENT_BUS.addListener(this::explosion);NeoForge.EVENT_BUS.addListener(this::levelUnloaded);NeoForge.EVENT_BUS.addListener(this::chunkUnloaded);NeoForge.EVENT_BUS.addListener(this::ownerChanged);NeoForge.EVENT_BUS.addListener(this::componentPlaced);}
    private void configReloading(ModConfigEvent.Reloading event){if(CreateMilitaryIntegration.ID.equals(event.getConfig().getModId())&&event.getConfig().getType()==ModConfig.Type.SERVER)ProjectExplosiveInterception.clear();}
    private void configUnloading(ModConfigEvent.Unloading event){if(CreateMilitaryIntegration.ID.equals(event.getConfig().getModId())&&event.getConfig().getType()==ModConfig.Type.SERVER)ProjectExplosiveInterception.clear();}
    private void explosion(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event){
        if(!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level))return;
        var source=event.getExplosion().getDirectSourceEntity();if(source==null||!CombatServices.projectile(source)||!(source.getPersistentData().getBoolean("cmiManagedShot")||source.getPersistentData().getBoolean("cmiManaged")))return;
        if(!source.getPersistentData().hasUUID("cmiOwner")){event.getAffectedEntities().clear();event.getAffectedBlocks().clear();return;}
        var actor=CombatServices.actor(level,source);
        boolean accreditedExplosion=FtbTerritoryExplosionContext.isAccredited(level,event.getExplosion(),actor);
        for(var target:java.util.List.copyOf(event.getAffectedEntities())){
            if(ProjectExplosiveCompatibility.isProjectExplosive(target)){event.getAffectedEntities().remove(target);continue;}
            if(target==source||!CombatServices.neutralizable(target))continue;
            var contact=CombatServices.resolve(level,new TargetId(TargetId.Kind.ENTITY,target.getUUID()));
            if(contact.isPresent()&&CombatServices.canNeutralize(level,actor,contact.get())&&net.minecraft.world.level.Explosion.getSeenPercent(event.getExplosion().center(),target)>0&&CombatServices.neutralize(level,actor,contact.get())) event.getAffectedEntities().remove(target);
        }
        event.getAffectedEntities().removeIf(target->{
            if(ProjectExplosiveCompatibility.isProjectExplosive(target))return true;
            var contact=CombatServices.resolve(level,new TargetId(TargetId.Kind.ENTITY,target.getUUID()));
            if(contact.isEmpty())return true;
            // Projectiles follow the independent legacy neutralization rules; territorial defense
            // combat authority applies only to ordinary entity damage.
            return CombatServices.projectile(target)
                    ?!CombatServices.canNeutralize(level,actor,contact.get())
                    :!CombatServices.canEngage(level,actor,contact.get());
        });
        event.getAffectedBlocks().removeIf(pos->CombatServices.isProtectedFromExplosionTerrain(
                level,actor,net.minecraft.world.phys.Vec3.atCenterOf(pos),accreditedExplosion));
    }
    private void spawned(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event){
        var actor=ShotContext.current();if(!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)||actor==null||actor.owner()==null||!CombatServices.projectile(event.getEntity()))return;
        var t=event.getEntity().getPersistentData();if(ShotContext.managed())t.putBoolean("cmiManagedShot",true);
        if(!CombatServices.recordLaunchAttribution(t,level,actor))CombatServices.clearLaunchAttribution(t);
        ProjectExplosiveInterception.captureManagedCannonShot(level,event.getEntity(),actor);
    }
    private void stopped(ServerStoppedEvent event){CombatServices.clear();local.cmi.weapons.CiwsCoordinator.clear();ProjectExplosiveInterception.clear();FtbDiplomacyService.clearRateLimits();local.cmi.diplomacy.FtbTerritoryAdapter.clearWarnings();}
    private void loggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event){if(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)FtbDiplomacyService.clearRateLimit(player.getUUID());}
    private void levelUnloaded(LevelEvent.Unload event){
        if(event.getLevel() instanceof ServerLevel level){local.cmi.weapons.CiwsCoordinator.clearDimension(level.dimension().location().toString());ProjectExplosiveInterception.clearDimension(level.dimension().location());}
    }
    private void chunkUnloaded(ChunkEvent.Unload event){
        if(event.getLevel() instanceof ServerLevel level){local.cmi.weapons.CiwsCoordinator.clearChunk(level.dimension().location().toString(),event.getChunk().getPos());ProjectExplosiveInterception.clearChunk(level.dimension().location(),event.getChunk().getPos());}
    }
    private void ownerChanged(SubLevelOwnerChangedEvent event){
        ServerLevel level=event.getLevel();UUID subLevelId=event.getSubLevelId();
        if(level==null||subLevelId==null||java.util.Objects.equals(event.getPrevious(),event.getOwner()))return;
        Runnable invalidate=()->CombatServices.invalidateContacts(level);
        if(level.getServer().isSameThread())invalidate.run();else level.getServer().execute(invalidate);
    }
    private void componentPlaced(BlockEvent.EntityPlaceEvent event){
        if(!(event.getLevel() instanceof ServerLevel level)||!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer placer))return;
        if(event.isCanceled())return;
        var pos=event.getPos();
        var expectedBlock=event.getPlacedBlock().getBlock();
        var expectedInstance=level.getBlockEntity(pos);
        if(expectedInstance==null)return;
        // Wait until all placement listeners have had a chance to cancel or replace the block.
        var server=level.getServer();
        server.tell(new net.minecraft.server.TickTask(server.getTickCount()+1,()->{
            boolean committed=!event.isCanceled();
            NativeConfigurationService.capturePlacedLandComponent(level,placer,pos,expectedBlock,expectedInstance,committed);
        }));
    }
    private static List<? extends SubLevelAccess> loadedShips(ServerLevel level){
        var container=SubLevelContainer.getContainer(level);
        if(container==null)return List.of();
        return container.getAllSubLevels().stream().filter(s->!s.isRemoved()).toList();
    }
    private void commands(RegisterCommandsEvent e){registerCommands(e.getDispatcher());}
    static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher){
        dispatcher.register(Commands.literal("cmi").requires(s->s.hasPermission(2))
            .then(Commands.literal("claim").then(Commands.argument("pos",BlockPosArgument.blockPos()).executes(ctx->{
                var source=ctx.getSource();var player=source.getPlayerOrException();var l=source.getLevel();var p=BlockPosArgument.getLoadedBlockPos(ctx,"pos");
                if(!SableOwnershipAdapter.mayClaimBlock(CombatServices.sableSubLevelAt(l,p)!=null))throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("Sable sublevel ownership is managed by Sable Cleanup; /cmi claim only applies to world blocks")).create();
                var be=l.getBlockEntity(p);
                if(be==null)throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("No block entity at position")).create();
                var current=CombatServices.actor(l,p);var data=be.getPersistentData();
                if(LandComponentOwnership.hasNativeOwnerSource(be)||
                        data.contains("cmiOwner")&&(!data.hasUUID("cmiOwner")||!data.getUUID("cmiOwner").equals(player.getUUID()))||
                        current.owner()!=null&&!current.owner().equals(player.getUUID()))
                    throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("This component already has another or indeterminate owner; CMI will not reassign it.")).create();
                data.putUUID("cmiOwner",player.getUUID());be.setChanged();source.sendSuccess(()->Component.literal("CMI ownership recorded for this unowned world component"),false);return 1;
            })))
            .then(Commands.literal("ships").executes(ctx->{
                var source=ctx.getSource();var level=source.getLevel();var ships=loadedShips(level);
                source.sendSuccess(()->Component.literal("Loaded Sable ships: "+ships.size()),false);
                for(var ship:ships){var owner=SableOwnershipAdapter.resolve(level,ship.getUniqueId());String ownerText=owner.confirmed()?owner.name()+" ("+owner.playerId()+") confirmed via "+owner.source():owner.confidence()==SableOwnershipAdapter.Confidence.PROVISIONAL?owner.name()+" ("+owner.playerId()+") provisional via "+owner.source():"unknown";String name=String.valueOf(ship.getName());source.sendSuccess(()->Component.literal(ship.getUniqueId()+" | "+name+" | owner: "+ownerText),false);}
                return ships.size();
            }))
            .then(Commands.literal("relation").then(Commands.argument("shipUuid",UuidArgument.uuid()).executes(ctx->{
                var source=ctx.getSource();var level=source.getLevel();UUID shipId=UuidArgument.getUuid(ctx,"shipUuid");
                var contact=CombatServices.resolve(level,new TargetId(TargetId.Kind.SABLE,shipId));
                if(contact.isEmpty()){source.sendFailure(Component.literal("Sable UUID is not currently loaded: "+shipId));return 0;}
                var player=source.getPlayerOrException();var actor=CombatServices.actor(level,player);var owner=SableOwnershipAdapter.resolve(level,shipId);
                String ownerText=owner.confirmed()?owner.name()+" ("+owner.playerId()+") confirmed via "+owner.source():owner.confidence()==SableOwnershipAdapter.Confidence.PROVISIONAL?owner.name()+" ("+owner.playerId()+") provisional via "+owner.source():"unknown";Relation relation=CombatServices.relation(level,actor,contact.get());
                source.sendSuccess(()->Component.literal("Sable "+shipId+" | owner: "+ownerText+" | platform: "+String.valueOf(contact.get().platform())+" | relation to you: "+relation),false);return 1;
            })))
            .then(Commands.literal("heat").then(Commands.argument("ship",UuidArgument.uuid()).then(Commands.argument("enabled",BoolArgumentType.bool()).executes(ctx->{var s=ctx.getSource();var player=s.getPlayerOrException();UUID ship=UuidArgument.getUuid(ctx,"ship");var access=NativeConfigurationService.authorizeSublevelOwner(s.getLevel(),player,ship);if(!access.allowed()){s.sendFailure(Component.literal("Thermal setting rejected: "+access.denial()));return 0;}CmiData.get(s.getLevel()).hot(ship,BoolArgumentType.getBool(ctx,"enabled"));s.sendSuccess(()->Component.literal("CMI explicit thermal signature updated"),false);return 1;}))))
            .then(Commands.literal("interceptor").then(Commands.argument("pos",BlockPosArgument.blockPos()).then(Commands.argument("enabled",BoolArgumentType.bool()).executes(ctx->{
                var s=ctx.getSource();var p=BlockPosArgument.getLoadedBlockPos(ctx,"pos");var be=s.getLevel().getBlockEntity(p);
                if(!(be instanceof riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.infrared_homing.InfraredSeekerGuidanceBlockEntity)&&!(be instanceof rbasamoyai.createbigcannons.cannon_control.cannon_mount.CannonMountBlockEntity)&&!(be instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity))return 0;
                var player=s.getPlayerOrException();var access=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),p),be);if(!access.allowed()){s.sendFailure(Component.literal("Interceptor setting rejected: "+access.denial()));return 0;}
                if(!NativeConfigurationService.persistBoolean(access,"cmiInterceptor",BoolArgumentType.getBool(ctx,"enabled")))return 0;s.sendSuccess(()->Component.literal("CMI interceptor mode set; preserve its NBT when loading"),false);return 1;
            }))))
            .then(Commands.literal("ciwsradar").then(Commands.argument("mount",BlockPosArgument.blockPos()).then(Commands.argument("radar",BlockPosArgument.blockPos()).executes(ctx->{
                var s=ctx.getSource();var mount=BlockPosArgument.getLoadedBlockPos(ctx,"mount");var radar=BlockPosArgument.getLoadedBlockPos(ctx,"radar");
                var player=s.getPlayerOrException();var mountBe=s.getLevel().getBlockEntity(mount);var radarBe=s.getLevel().getBlockEntity(radar);
                var mountAccess=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),mount),mountBe);
                var radarAccess=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),radar),radarBe);
                if(!mountAccess.allowed()||!radarAccess.allowed()){s.sendFailure(Component.literal("CIWS binding rejected: mount/radar ownership, identity, reach, or loaded component is invalid."));return 0;}
                String error=local.cmi.weapons.CiwsCoordinator.bindRadar(s.getLevel(),mount,radar,player.getUUID());
                if(error!=null){s.sendFailure(Component.literal("CIWS radar link rejected: "+error));return 0;}
                s.sendSuccess(()->Component.literal("CIWS linked to physical radar "+radar+" at mount "+mount),false);return 1;
            }))))
            .then(Commands.literal("ciws").then(Commands.argument("mount",BlockPosArgument.blockPos()).then(Commands.argument("enabled",BoolArgumentType.bool()).executes(ctx->{
                var s=ctx.getSource();var level=s.getLevel();var pos=BlockPosArgument.getLoadedBlockPos(ctx,"mount");var be=level.getBlockEntity(pos);var player=s.getPlayerOrException();boolean enabled=BoolArgumentType.getBool(ctx,"enabled");
                if(!(be instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity mount)){s.sendFailure(Component.literal("Position is not a compact cannon mount."));return 0;}
                var access=NativeConfigurationService.authorize(level,player,MountedBlockReference.world(level.dimension().location(),pos),be);if(!access.allowed()){s.sendFailure(Component.literal("CIWS setting rejected: "+access.denial()));return 0;}
                var actor=CombatServices.actor(level,pos);
                if(enabled){String error=local.cmi.weapons.CiwsCoordinator.enableError(level,pos,player.getUUID());if(error!=null){s.sendFailure(Component.literal("CIWS activation rejected: "+error));return 0;}}
                local.cmi.weapons.CiwsCoordinator.setEnabled(level,mount,enabled);
                s.sendSuccess(()->Component.literal("CIWS "+(enabled?"enabled":"disabled")+" at "+pos),false);return 1;
            }))))
            .then(Commands.literal("radarspearprofile").then(Commands.argument("pos",BlockPosArgument.blockPos()).then(Commands.argument("profile",StringArgumentType.word()).executes(ctx->{
                var s=ctx.getSource();var p=BlockPosArgument.getLoadedBlockPos(ctx,"pos");var be=s.getLevel().getBlockEntity(p);
                if(!(be instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity))return 0;
                String profile=StringArgumentType.getString(ctx,"profile");
                if(!NativeConfigurationService.validRadarSpearProfile(profile))return 0;
                var player=s.getPlayerOrException();var access=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),p),be);if(!access.allowed()){s.sendFailure(Component.literal("Radar Spear profile rejected: "+access.denial()));return 0;}
                var data=be.getPersistentData();if(data.contains("cmiRadarAuto")&&(!data.contains("cmiRadarAuto",net.minecraft.nbt.Tag.TAG_BYTE)||data.getBoolean("cmiRadarAuto"))){s.sendFailure(Component.literal("Disable automatic mode before changing the Radar Spear profile."));return 0;}
                if(!NativeConfigurationService.persistRadarSpearProfile(access,profile)){s.sendFailure(Component.literal("Radar Spear profile could not be persisted."));return 0;}
                s.sendSuccess(()->Component.literal("Radar Spear profile set to "+profile+". explosive_sable is a CMI-only, block-structural area effect; Warium's fragments and native explosions stay disabled for this managed launch."),false);return 1;
            }))))
            .then(Commands.literal("radarspearradar").then(Commands.argument("hardpoint",BlockPosArgument.blockPos()).then(Commands.argument("radar",BlockPosArgument.blockPos()).executes(ctx->{
                var s=ctx.getSource();var hardpoint=BlockPosArgument.getLoadedBlockPos(ctx,"hardpoint");var radar=BlockPosArgument.getLoadedBlockPos(ctx,"radar");
                var player=s.getPlayerOrException();var hardpointBe=s.getLevel().getBlockEntity(hardpoint);var radarBe=s.getLevel().getBlockEntity(radar);
                var hardpointAccess=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),hardpoint),hardpointBe);
                var radarAccess=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),radar),radarBe);
                if(!hardpointAccess.allowed()||!radarAccess.allowed()){s.sendFailure(Component.literal("Radar Spear binding rejected: hardpoint/radar ownership, identity, reach, or loaded component is invalid."));return 0;}
                String error=local.cmi.missiles.RadarSpearAutomation.bindRadar(s.getLevel(),hardpoint,radar,player.getUUID());
                if(error!=null){s.sendFailure(Component.literal("Radar Spear radar link rejected: "+error));return 0;}
                s.sendSuccess(()->Component.literal("Linked physical Create: Radars block at "+radar+" to Radar Spear hardpoint at "+hardpoint+" in "+s.getLevel().dimension().location()),false);return 1;
            }))))
            .then(Commands.literal("radarspearauto").then(Commands.argument("pos",BlockPosArgument.blockPos()).then(Commands.argument("enabled",BoolArgumentType.bool()).executes(ctx->{
                var s=ctx.getSource();var pos=BlockPosArgument.getLoadedBlockPos(ctx,"pos");var be=s.getLevel().getBlockEntity(pos);var player=s.getPlayerOrException();boolean enabled=BoolArgumentType.getBool(ctx,"enabled");
                if(be==null){s.sendFailure(Component.literal("No loaded block entity at "+pos));return 0;}
                if(!(be instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity)&&!(be instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity)){s.sendFailure(Component.literal("Position is not a Radar Spear hardpoint or its empty replacement."));return 0;}
                var access=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),pos),be);if(!access.allowed()){s.sendFailure(Component.literal("Radar Spear auto setting rejected: "+access.denial()));return 0;}
                if(enabled){String error=local.cmi.missiles.RadarSpearAutomation.enableError(s.getLevel(),pos,player.getUUID());if(error!=null){s.sendFailure(Component.literal("Radar Spear auto rejected: "+error));return 0;}}
                local.cmi.missiles.RadarSpearAutomation.setEnabled(be,enabled);
                s.sendSuccess(()->Component.literal("Radar Spear automatic mode "+(enabled?"enabled":"disabled")+" at "+pos+". Radar track must pass current CMI IFF before Warium is asked to fire."),false);return 1;
            }))))
            .then(Commands.literal("managed").then(Commands.argument("pos",BlockPosArgument.blockPos()).then(Commands.argument("enabled",BoolArgumentType.bool()).executes(ctx->{
                var s=ctx.getSource();var p=BlockPosArgument.getLoadedBlockPos(ctx,"pos");var be=s.getLevel().getBlockEntity(p);var player=s.getPlayerOrException();if(!(be instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity))return 0;
                var access=NativeConfigurationService.authorize(s.getLevel(),player,MountedBlockReference.world(s.getLevel().dimension().location(),p),be);if(!access.allowed()){s.sendFailure(Component.literal("Managed launcher setting rejected: "+access.denial()));return 0;}
                if(!NativeConfigurationService.persistBoolean(access,"cmiManaged",BoolArgumentType.getBool(ctx,"enabled")))return 0;s.sendSuccess(()->Component.literal("CMI managed launcher flag updated; native Radar Spear coordinate contract remains required"),false);return 1;
            })))));
        MountedSystemCommands.register(dispatcher);
    }
}
