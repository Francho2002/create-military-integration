package local.cmi;
import com.mojang.brigadier.arguments.BoolArgumentType;
import java.util.UUID;
import local.cmi.core.*;
import local.cmi.diplomacy.FtbTerritoryExplosionContext;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.network.FtbDiplomacyNetwork;
import local.cmi.diplomacy.FtbDiplomacyService;
import net.minecraft.commands.Commands;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.UuidArgument;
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
    public CreateMilitaryIntegration(){FtbDiplomacyProperties.register();var container=ModLoadingContext.get().getActiveContainer();container.registerConfig(ModConfig.Type.SERVER,CmiConfig.SERVER_SPEC);container.getEventBus().addListener(this::configReloading);container.getEventBus().addListener(this::configUnloading);container.getEventBus().addListener(FtbDiplomacyNetwork::register);NativeRadarDataLinkControls.register();NeoForge.EVENT_BUS.addListener(NativeBlockControls::attachCreateBehaviours);NeoForge.EVENT_BUS.addListener(NativeBlockControls::rightClick);NeoForge.EVENT_BUS.addListener(NativeRadarDataLinkControls::captureSelection);NeoForge.EVENT_BUS.addListener(NativeRadarDataLinkControls::tickPlayer);NeoForge.EVENT_BUS.addListener(BetterMissilesNativeControls::tickPlayer);NeoForge.EVENT_BUS.addListener(AirWarNativeControls::tickPlayer);NeoForge.EVENT_BUS.addListener(this::commands);NeoForge.EVENT_BUS.addListener(this::stopped);NeoForge.EVENT_BUS.addListener(this::loggedOut);NeoForge.EVENT_BUS.addListener(this::airWarDimensionChanged);NeoForge.EVENT_BUS.addListener(this::spawned);NeoForge.EVENT_BUS.addListener(this::explosion);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,local.cmi.diplomacy.NativeExplosionProtection::onDetonate);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,local.cmi.diplomacy.AirWarEffectProtection::onLivingIncomingDamage);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,local.cmi.diplomacy.ProjectExplosiveImpactProtection::onProjectileImpact);NeoForge.EVENT_BUS.addListener(this::levelUnloaded);NeoForge.EVENT_BUS.addListener(this::chunkUnloaded);NeoForge.EVENT_BUS.addListener(this::ownerChanged);NeoForge.EVENT_BUS.addListener(this::componentPlaced);}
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
        var entity=event.getEntity();var actor=ShotContext.current();
        boolean attributedNativeProjectile=actor!=null&&entity instanceof net.minecraft.world.entity.projectile.Projectile;
        if(!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)||actor==null||actor.owner()==null||
                (!CombatServices.projectile(entity)&&!attributedNativeProjectile))return;
        var t=entity.getPersistentData();if(ShotContext.managed())t.putBoolean("cmiManagedShot",true);
        if(!CombatServices.recordLaunchAttribution(t,level,actor))CombatServices.clearLaunchAttribution(t);
        ProjectExplosiveInterception.captureManagedCannonShot(level,entity,actor);
    }
    private void stopped(ServerStoppedEvent event){NativeRadarDataLinkControls.clearAll();BetterMissilesNativeControls.clearAll();AirWarNativeControls.clearAll();CombatServices.clear();local.cmi.weapons.CiwsCoordinator.clear();ProjectExplosiveInterception.clear();FtbDiplomacyService.clearRateLimits();local.cmi.diplomacy.FtbTerritoryAdapter.clearWarnings();}
    private void loggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event){if(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player){FtbDiplomacyService.clearRateLimit(player.getUUID());NativeRadarDataLinkControls.clear(player.getUUID());BetterMissilesNativeControls.clear(player);AirWarNativeControls.onPlayerLogout(player);}}
    private void airWarDimensionChanged(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event){if(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)AirWarNativeControls.onPlayerDimensionChanged(player);}
    private void levelUnloaded(LevelEvent.Unload event){
        if(event.getLevel() instanceof ServerLevel level){AirWarNativeControls.onLevelUnload(level);local.cmi.weapons.CiwsCoordinator.clearDimension(level.dimension().location().toString());ProjectExplosiveInterception.clearDimension(level.dimension().location());}
    }
    private void chunkUnloaded(ChunkEvent.Unload event){
        if(event.getLevel() instanceof ServerLevel level){AirWarNativeControls.onChunkUnload(level,event.getChunk().getPos());local.cmi.weapons.CiwsCoordinator.clearChunk(level.dimension().location().toString(),event.getChunk().getPos());ProjectExplosiveInterception.clearChunk(level.dimension().location(),event.getChunk().getPos());}
    }
    private void ownerChanged(SubLevelOwnerChangedEvent event){
        ServerLevel level=event.getLevel();UUID subLevelId=event.getSubLevelId();
        if(level==null||subLevelId==null||java.util.Objects.equals(event.getPrevious(),event.getOwner()))return;
        Runnable invalidate=()->CombatServices.invalidateContacts(level);
        if(level.getServer().isSameThread())invalidate.run();else level.getServer().execute(invalidate);
    }
    private void componentPlaced(BlockEvent.EntityPlaceEvent event){
        var confirmation=AirWarNativeControls.observePlacementEvent(event);
        if(!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer placer)){
            AirWarNativeControls.rejectPlacement(confirmation);
            return;
        }
        var eventLevel=event.getLevel();
        ServerLevel schedulingLevel=placer.serverLevel();
        if(eventLevel.isClientSide()||schedulingLevel==null||schedulingLevel.getServer()==null||!schedulingLevel.getServer().isSameThread()){
            AirWarNativeControls.rejectPlacement(confirmation);
            return;
        }
        if(event.isCanceled()){
            AirWarNativeControls.rejectPlacement(confirmation);
            return;
        }
        var pos=event.getPos().immutable();
        var expectedBlock=event.getPlacedBlock().getBlock();
        if(!eventLevel.hasChunkAt(pos)){
            AirWarNativeControls.rejectPlacement(confirmation);
            return;
        }
        var expectedInstance=eventLevel.getBlockEntity(pos);
        if(expectedInstance==null||expectedInstance.getLevel()==null||
                !expectedInstance.getLevel().dimension().location().equals(placer.serverLevel().dimension().location())){
            AirWarNativeControls.rejectPlacement(confirmation);
            return;
        }
        MountedComponentIdentity.invalidateForPlacementAttempt(expectedInstance,schedulingLevel);
        // The event may still be cancelled or the block replaced by a later listener; finalize next tick.
        var server=schedulingLevel.getServer();
        try{
            server.tell(new net.minecraft.server.TickTask(server.getTickCount()+1,()->{
                try{
                    boolean committed=!event.isCanceled()&&eventLevel.hasChunkAt(pos)&&eventLevel.getBlockEntity(pos)==expectedInstance&&
                            eventLevel.getBlockState(pos).getBlock()==expectedBlock;
                    if(committed)MountedComponentIdentity.captureCommittedPlacement(
                            expectedInstance,eventLevel,placer,pos,expectedBlock,true);
                    if(confirmation!=null&&eventLevel instanceof ServerLevel level){
                        AirWarNativeControls.confirmPlacement(confirmation,event,expectedInstance,committed);
                    }else if(confirmation!=null){
                        AirWarNativeControls.rejectPlacement(confirmation);
                    }else if(committed&&eventLevel instanceof ServerLevel level&&!AirWarNativeControls.isDataLinkController(expectedInstance)&&
                            NativeConfigurationService.capturePlacedLandComponent(
                            level,placer,pos,expectedBlock,expectedInstance,true)){
                        AirWarNativeControls.initializePlacedIdentity(expectedInstance,placer.getUUID());
                    }
                }catch(RuntimeException|Error failure){
                    AirWarNativeControls.rejectPlacement(confirmation);
                    throw failure;
                }
            }));
        }catch(RuntimeException|Error failure){
            AirWarNativeControls.rejectPlacement(confirmation);
            throw failure;
        }
    }
    private void commands(RegisterCommandsEvent event){registerCommands(event.getDispatcher());}
    static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher){
        dispatcher.register(Commands.literal("cmi").requires(source->source.hasPermission(2))
            .then(Commands.literal("heat").then(Commands.argument("ship",UuidArgument.uuid())
                .then(Commands.argument("enabled",BoolArgumentType.bool()).executes(context->{
                    var source=context.getSource();
                    var result=NativeConfigurationService.persistThermalSignature(source.getLevel(),
                            source.getPlayerOrException(),UuidArgument.getUuid(context,"ship"),
                            BoolArgumentType.getBool(context,"enabled"));
                    if(!result.allowed()){source.sendFailure(Component.translatable("cmi.control.denial."+result.denial().name().toLowerCase(java.util.Locale.ROOT)));return 0;}
                    source.sendSuccess(()->Component.translatable("cmi.command.heat.updated"),false);
                    return 1;
                })))));
    }
}
