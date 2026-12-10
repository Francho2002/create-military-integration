param(
    [Parameter(Mandatory)][string]$Sable,
    [Parameter(Mandatory)][string]$Warium,
    [Parameter(Mandatory)][string]$Radars,
    [string]$Artifact = "$PSScriptRoot/../build/libs/create-military-integration-0.1.0-dev.jar"
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$pins = @{}
Get-Content -LiteralPath (Join-Path $root 'dependency-hashes.properties') | ForEach-Object {
    if ($_ -match '^([^#=]+)=([0-9A-Fa-f]{64})$') { $pins[$Matches[1]] = $Matches[2].ToUpperInvariant() }
}
function RequireHash([string]$jar, [string]$name) {
    if (!(Test-Path -LiteralPath $jar)) { throw "Missing pinned dependency: $jar" }
    if (!$pins.ContainsKey($name) -or (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash -ne $pins[$name]) { throw "Dependency hash mismatch: $name" }
}
function Listing([string]$jar, [string]$type, [string[]]$nested = @()) {
    $classpath = (@($jar) + $nested) -join [IO.Path]::PathSeparator
    $result = (& javap -p -c -s -classpath $classpath $type 2>&1) -join "`n"
    if ($LASTEXITCODE -ne 0) { throw "javap failed for $type : $result" }
    return $result
}
function VerboseListing([string]$jar, [string]$type, [string[]]$nested = @()) {
    $classpath = (@($jar) + $nested) -join [IO.Path]::PathSeparator
    $result = (& javap -p -c -v -classpath $classpath $type 2>&1) -join "`n"
    if ($LASTEXITCODE -ne 0) { throw "javap -v failed for $type : $result" }
    return $result
}
function Section([string]$listing, [string]$header) {
    $start = $listing.IndexOf($header, [StringComparison]::Ordinal)
    if ($start -lt 0) { throw "Missing bytecode method: $header" }
    $rest = $listing.Substring($start + $header.Length)
    $next = [regex]::Match($rest, '(?m)^  (?:public|private|protected|static)\s')
    if ($next.Success) { return $rest.Substring(0, $next.Index) }
    return $rest
}
function Descriptor([string]$listing, [string]$method, [string]$descriptor) {
    if ($listing -notmatch ([regex]::Escape($method) + '\([^\r\n]*\);\s*descriptor:\s*' + [regex]::Escape($descriptor))) {
        throw "Descriptor mismatch: $method $descriptor"
    }
}
function Has([string]$text, [string]$term, [string]$description) {
    if ($text.IndexOf($term, [StringComparison]::Ordinal) -lt 0) { throw "Missing $description : $term" }
}
function HasPattern([string]$text, [string]$pattern, [string]$description) {
    if ($text -notmatch $pattern) { throw "Missing $description : $pattern" }
}

RequireHash $Sable 'sable-neoforge-1.21.1-2.0.6.jar'
RequireHash $Warium 'wariumce-1.0.4.jar'
RequireHash $Radars 'create_radar-5.1.3-1.21.1.jar'
if (!(Test-Path -LiteralPath $Artifact)) { throw "Missing built artifact: $Artifact" }
$nested = @((Get-ChildItem -LiteralPath "$root/build/compile-nested" -File -Filter '*.jar').FullName)

$container = Listing $Sable 'dev.ryanhcode.sable.api.sublevel.SubLevelContainer' $nested
Descriptor $container 'getContainer' '(Lnet/minecraft/server/level/ServerLevel;)Ldev/ryanhcode/sable/api/sublevel/ServerSubLevelContainer;'
Descriptor $container 'getSubLevel' '(Ljava/util/UUID;)Ldev/ryanhcode/sable/sublevel/SubLevel;'
Descriptor $container 'getAllSubLevels' '()Ljava/util/List;'
Descriptor $container 'getPlot' '(Lnet/minecraft/world/level/ChunkPos;)Ldev/ryanhcode/sable/sublevel/plot/LevelPlot;'
Descriptor $container 'getChunk' '(Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/chunk/LevelChunk;'
$containerVerbose = VerboseListing $Sable 'dev.ryanhcode.sable.api.sublevel.SubLevelContainer' $nested
Has $containerVerbose 'REF_invokeVirtual dev/ryanhcode/sable/sublevel/SubLevel.tick:()V' 'parent container to sublevel tick method reference'
$plot = Listing $Sable 'dev.ryanhcode.sable.sublevel.plot.LevelPlot' $nested
Descriptor $plot 'toLocal' '(Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/ChunkPos;'
Descriptor $plot 'toGlobal' '(Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/ChunkPos;'
Descriptor $plot 'getChunk' '(Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/chunk/LevelChunk;'
Descriptor $plot 'contains' '(Lnet/minecraft/world/level/ChunkPos;)Z'
$sublevel = Listing $Sable 'dev.ryanhcode.sable.sublevel.SubLevel' $nested
Descriptor $sublevel 'getLevel' '()Lnet/minecraft/world/level/Level;'
Descriptor $sublevel 'getPlot' '()Ldev/ryanhcode/sable/sublevel/plot/LevelPlot;'
$sublevelTick = Section $sublevel 'public void tick();'
Has $sublevelTick 'LevelPlot.tick:()V' 'sublevel plot tick call'
$serverPlot = Listing $Sable 'dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot' $nested
$plotSave = Section $serverPlot 'public net.minecraft.nbt.CompoundTag save();'
Has $plotSave 'LevelChunk.getBlockEntityNbtForSaving' 'Sable plot full block-entity serialization'
$plotLoad = Section $serverPlot 'public void load(net.minecraft.nbt.CompoundTag);'
Has $plotLoad 'LevelChunk.setBlockEntityNbt' 'Sable plot block-entity restoration'
Has $plotLoad 'BlockEntity.loadStatic' 'Sable plot BlockEntity reconstruction'
$assembly = Listing $Sable 'dev.ryanhcode.sable.api.SubLevelAssemblyHelper'
Descriptor $assembly 'moveBlocks' '(Lnet/minecraft/server/level/ServerLevel;Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper$AssemblyTransform;Ljava/lang/Iterable;)V'
$moveBlocks = Section $assembly 'public static void moveBlocks(net.minecraft.server.level.ServerLevel, dev.ryanhcode.sable.api.SubLevelAssemblyHelper$AssemblyTransform, java.lang.Iterable<net.minecraft.core.BlockPos>);'
foreach ($term in @('BlockEntity.saveWithFullMetadata', 'LevelChunk.setBlockState', 'BlockEntity.loadWithComponents',
        'ServerLevel.removeBlockEntity')) { Has $moveBlocks $term 'Sable assembly/remapping full component transfer' }
$plotTick = Section $serverPlot 'public void tick();'
foreach ($term in @('LevelLightEngine.runLightUpdates', 'LevelLightEngine.hasLightWork')) { Has $plotTick $term 'ServerLevelPlot tick path' }
foreach ($forbidden in @('LevelChunk.tickBlockEntities', 'BlockEntityTicker', 'BlockEntity.tick', 'LevelChunk$BoundTickingBlockEntity')) {
    if ($plotTick.Contains($forbidden)) { throw "Sable plot tick unexpectedly calls block-entity ticking: $forbidden" }
}
$embedded = Listing $Sable 'dev.ryanhcode.sable.sublevel.plot.EmbeddedPlotLevelAccessor' $nested
Has $embedded 'implements net.minecraft.world.level.CommonLevelAccessor,net.minecraft.world.level.ServerLevelAccessor' 'embedded plot accessor interface'
Has (Section $embedded 'public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos);') 'BlockPos.offset' 'embedded plot block lookup offset'

$pose = Listing $Sable 'dev.ryanhcode.sable.companion.math.Pose3dc' $nested
Descriptor $pose 'transformPosition' '(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;'
$access = Listing $Sable 'dev.ryanhcode.sable.companion.SubLevelAccess' $nested
Descriptor $access 'logicalPose' '()Ldev/ryanhcode/sable/companion/math/Pose3dc;'

$fire = Listing $Warium 'com.wariumce.procedures.MissileHardpointFireProcedure'
Descriptor $fire 'execute' '(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/level/block/state/BlockState;)V'
$fireMethod = Section $fire 'public static void execute(net.minecraft.world.level.LevelAccessor, double, double, double, net.minecraft.world.level.block.state.BlockState);'
HasPattern $fireMethod '(?m)\binstanceof\s+#\d+\s+// class net/minecraft/server/level/ServerLevel\b' 'Warium ServerLevel-gated projectile branch'
HasPattern $fireMethod '(?m)\bcheckcast\s+#\d+\s+// class net/minecraft/server/level/ServerLevel\b' 'Warium parent ServerLevel cast'
Has $fireMethod 'BlockWeaponRecoil.spawn:(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/core/BlockPos;Lcom/wariumce/util/BlockWeaponRecoil$Weapon;)Z' 'Warium native projectile insertion route'
$recoil = Listing $Warium 'com.wariumce.util.BlockWeaponRecoil'
Descriptor $recoil 'spawn' '(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/core/BlockPos;Lcom/wariumce/util/BlockWeaponRecoil$Weapon;)Z'
$reload = Listing $Warium 'com.wariumce.procedures.HardpointReloadProcedure'
Descriptor $reload 'execute' '(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V'
$reloadBody = Section $reload 'public static void execute(net.minecraft.world.level.LevelAccessor, double, double, double, net.minecraft.world.entity.Entity);'
Has $reloadBody 'BlockEntity.saveWithFullMetadata' 'Warium hardpoint full-NBT reload source'
Has $reloadBody 'BlockEntity.loadWithComponents' 'Warium hardpoint full-NBT reload destination'
Has $reloadBody 'LevelAccessor.setBlock' 'Warium native hardpoint state transition'

$refs = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/core/MountedBlockReference.java')
foreach ($term in @('Space.WORLD', 'Space.SABLE', 'ResourceKey.create', 'level.hasChunkAt(position)', 'container.getSubLevel(shipUuid)',
        'ship.isRemoved()', 'plot.toGlobal(localChunk)', 'plot.getChunk(localChunk)', 'chunk.getBlockEntity(storedPosition)',
        'ship.logicalPose()', 'SableOwnershipAdapter.resolve', 'CombatServices.identityConfirmed', 'CombatServices.actor',
        'record Resolved(ServerLevel level, BlockPos requestedPosition, BlockPos storedPosition,',
        'Vec3.atCenterOf(storedPlotPosition)', 'new Resolved(level, position, storedPosition, blockEntity, shipUuid, worldCenter)',
        'currentSableComponent', 'hasBoundSableIdentity', 'matchesCurrentComponent', 'ownerIdentity', 'resolveLocation')) {
    Has $refs $term 'current mounted-reference identity, owner, lookup and pose contract'
}
if ($refs.Contains('CmiData')) { throw 'MountedBlockReference must not use CmiData as a Sable owner registry' }
$ownershipAdapter = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/core/SableOwnershipAdapter.java')
foreach ($term in @('SableCleanupApi.getOwner(level, subLevelId)', 'SubLevelOwner.Source.ASSEMBLED',
        'SubLevelOwner.Source.REPORTED', 'Confidence.CONFIRMED')) {
    Has $ownershipAdapter $term 'confirmed owner authority remains Sable Cleanup'
}
$combatServices = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/core/CombatServices.java')
Has $combatServices 'identityConfirmed' 'current Sable identity confirmation'
$resolveStart = $refs.IndexOf('private Optional<Resolved> resolveSable(', [StringComparison]::Ordinal)
$resolveEnd = $refs.IndexOf('private static boolean validBlockEntity(', $resolveStart, [StringComparison]::Ordinal)
if ($resolveStart -lt 0 -or $resolveEnd -lt 0) { throw 'Cannot isolate MountedBlockReference.resolveSable()' }
$resolveSable = $refs.Substring($resolveStart, $resolveEnd - $resolveStart)
HasPattern $resolveSable 'BlockPos storedPosition\s*=\s*storedPlotPosition\(plot,\s*position,[\s\S]*?worldCenterFromStoredPlotPosition\(ship\.logicalPose\(\),\s*storedPosition\)' 'local reference translated before pose-to-world transform'
if ($resolveSable -match 'worldCenterFromStoredPlotPosition\(ship\.logicalPose\(\),\s*(?:position|requestedPosition)\)') {
    throw 'resolveSable must not transform the CMI-local requested position'
}
if ($resolveSable -match 'getChunkAt|scheduleChunkLoad|setChunkForced') { throw 'Sable reference resolution must not load or force chunks' }

$identity = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/core/MountedComponentIdentity.java')
foreach ($term in @('VERSION_KEY', 'ID_KEY', 'DIMENSION_KEY', 'FAMILY_KEY', 'Tag.TAG_INT', 'Tag.TAG_STRING',
        'supports(component)', 'captureCommittedPlacement', 'UUID.randomUUID()', 'facts.committed()',
        'facts.exactCurrentInstance()', 'invalidateForPlacementAttempt', 'familyForType', 'warium_radar_spear_hardpoint')) {
    Has $identity $term 'versioned component identity and committed-placement guard'
}
if ($identity -match 'CmiData|ensureIdentity|getOrCreateIdentity') { throw 'Component identity must not be backfilled during reference resolution' }

$nativeConfig = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/core/NativeConfigurationService.java')
foreach ($term in @('Denial.IDENTITY_UNAVAILABLE', 'reference.resolveLocation(context)', 'reference.matchesCurrentComponent(current)',
        'return denied(Denial.COMPONENT_REPLACED)', 'MountedComponentIdentity.read(currentComponent)')) {
    Has $nativeConfig $term 'configuration authorization revalidation'
}

$automation = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/missiles/RadarSpearAutomation.java')
$ciws = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/weapons/CiwsCoordinator.java')
foreach ($source in @($automation, $ciws)) {
    Has $source 'MountedBlockReference.currentSableComponent' 'identity-bound Sable endpoint resolution'
    Has $source 'BindingExecutable", false' 'non-executable Sable binding marker'
    if ($source -match 'BindingExecutable"\s*,\s*true') { throw 'Sable reference must not be marked executable' }
}
Has $automation 'if (world.isClientSide() || !(world instanceof ServerLevel level)) return;' 'Radar Spear server-level-only execution gate'
Has $ciws 'private static boolean mainLevel' 'CIWS main-world-only execution gate'
Has $ciws 'if (!mainLevel(level, pos)) return "Sable plot-mounted CIWS is not supported"' 'CIWS execution denial for Sable plots'

$betterMissiles = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/core/BetterMissilesNativeControls.java')
Has $betterMissiles 'MountedBlockReference.currentSableComponent(level, shipId, local)' 'Better Missiles identity-bound Sable reference'

$integration = Get-Content -Raw -LiteralPath (Join-Path $root 'src/main/java/local/cmi/CreateMilitaryIntegration.java')
$placement = [regex]::Replace($integration, '\s+', '')
foreach ($term in @('AirWarNativeControls.observePlacementEvent(event)', 'server.tell(newnet.minecraft.server.TickTask(server.getTickCount()+1,()->{',
        '!event.isCanceled()', 'eventLevel.getBlockEntity(pos)==expectedInstance', 'MountedComponentIdentity.captureCommittedPlacement',
        'AirWarNativeControls.confirmPlacement(confirmation,event,expectedInstance,committed)')) {
    Has $placement $term 'deferred placement confirmation and fresh identity capture'
}

$commandPath = Join-Path $root 'src/main/java/local/cmi/MountedSystemCommands.java'
if (Test-Path -LiteralPath $commandPath) { throw 'Retired MountedSystemCommands.java must not return' }
$productionSources = Get-ChildItem -LiteralPath (Join-Path $root 'src/main/java/local/cmi') -Filter '*.java' -File -Recurse
$commandRegistration = Select-String -Path $productionSources.FullName -Pattern 'RegisterCommandsEvent|Commands\.literal\(|CommandDispatcher<|dispatcher\.register\(' -Quiet
if ($commandRegistration) {
    throw 'CMI command registration must be absent from every production source'
}

$ciwsBindStart = $ciws.IndexOf('public static String bindSableRadar(', [StringComparison]::Ordinal)
$ciwsBindEnd = $ciws.IndexOf('public static String enableError(', $ciwsBindStart, [StringComparison]::Ordinal)
$radarBindStart = $automation.IndexOf('public static String bindSableRadar(', [StringComparison]::Ordinal)
$radarBindEnd = $automation.IndexOf('public static void tick(', $radarBindStart, [StringComparison]::Ordinal)
if ($ciwsBindStart -lt 0 -or $ciwsBindEnd -lt 0 -or $radarBindStart -lt 0 -or $radarBindEnd -lt 0) {
    throw 'Cannot isolate the two typed, inspection-only Sable binding paths'
}
$sableBinders = $ciws.Substring($ciwsBindStart, $ciwsBindEnd - $ciwsBindStart) +
        $automation.Substring($radarBindStart, $radarBindEnd - $radarBindStart)
foreach ($forbidden in @('MissileHardpointFireProcedure.execute(', 'BlockWeaponRecoil.spawn(', 'WeaponAdapters.fire(')) {
    if ($sableBinders.Contains($forbidden)) { throw "Sable reference binding must not fire or create projectiles: $forbidden" }
}

$artifactListing = Listing $Artifact 'local.cmi.core.MountedBlockReference'
foreach ($method in @('resolve', 'resolveLocation', 'actor', 'currentSableComponent', 'matchesCurrentComponent',
        'boundOwnerMatches', 'worldCenterFromStoredPlotPosition', 'storedPlotPosition', 'load', 'save')) {
    if ($artifactListing -notmatch ('\b' + [regex]::Escape($method) + '\(')) { throw "MountedBlockReference method absent from artifact: $method" }
}
$identityListing = Listing $Artifact 'local.cmi.core.MountedComponentIdentity'
foreach ($method in @('read', 'captureCommittedPlacement', 'capture', 'matches', 'familyForType')) {
    if ($identityListing -notmatch ('\b' + [regex]::Escape($method) + '\(')) { throw "MountedComponentIdentity method absent from artifact: $method" }
}
'OK: pinned Sable plot lookup/serialization and tick restrictions, live-pose coordinates, Warium hardpoint NBT transfer and fire signature, v1 mounted identity, current Cleanup owner checks, replaced-component rejection, and permanently non-executable Sable bindings. Static inspection only; no runtime assembly, menu, radar, aiming, mixin or projectile action was executed.'
