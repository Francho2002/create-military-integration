param(
    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string]$WarnauticsJar
)

$ErrorActionPreference = 'Stop'
$expectedHash = '99534470A8FD5AAA6E5465C73746D44485D3A0D493186EA5C4DAA3366B11DE19'
$actualHash = (Get-FileHash -LiteralPath $WarnauticsJar -Algorithm SHA256).Hash
if ($actualHash -ne $expectedHash) {
    throw "Warnautics artifact hash mismatch: expected $expectedHash, received $actualHash"
}

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($WarnauticsJar)
try {
    $metadataEntry = $archive.GetEntry('META-INF/neoforge.mods.toml')
    if ($null -eq $metadataEntry) { throw 'Warnautics metadata is missing' }
    $reader = [IO.StreamReader]::new($metadataEntry.Open())
    try { $metadata = $reader.ReadToEnd() } finally { $reader.Dispose() }
} finally { $archive.Dispose() }
if (-not $metadata.Contains('modId="cbc_more_content"')) { throw 'Unexpected Warnautics mod ID' }
if (-not $metadata.Contains('version="1.2.1"')) { throw 'Unexpected Warnautics version' }

function Get-JavapText([string]$ClassName) {
    $output = & javap -classpath $WarnauticsJar -p -s -c $ClassName 2>&1
    if ($LASTEXITCODE -ne 0) { throw "javap failed for $ClassName`: $($output -join ' ')" }
    return ($output -join [Environment]::NewLine)
}

function Get-JavapMethodSection([string]$Text, [string]$HeaderPattern) {
    $lines = $Text -split '\r?\n'
    $start = -1
    for ($index = 0; $index -lt $lines.Length; $index++) {
        if ($lines[$index] -match $HeaderPattern) { $start = $index; break }
    }
    if ($start -lt 0) { throw "Could not locate javap method section: $HeaderPattern" }
    $end = $lines.Length
    for ($index = $start + 1; $index -lt $lines.Length; $index++) {
        if ($lines[$index] -match '^  (public|protected|private|static) ') { $end = $index; break }
    }
    return ($lines[$start..($end - 1)] -join [Environment]::NewLine)
}

function Assert-Contains([string]$Text, [string]$Needle, [string]$Description) {
    if (-not $Text.Contains($Needle)) { throw "Missing exact Warnautics contract: $Description ($Needle)" }
}

$jarEntries = & jar tf $WarnauticsJar 2>&1
if ($LASTEXITCODE -ne 0) { throw 'jar tf failed for the pinned Warnautics artifact' }
foreach ($entry in @(
    'com/cbc_more_content/network/ModNetworking.class',
    'com/cbc_more_content/block/MissileLaunchpadBlock.class',
    'com/cbc_more_content/block/RocketPodBlock.class',
    'com/cbc_more_content/block/Aim9BlockEntity.class',
    'com/cbc_more_content/compat/SableDropCompat.class',
    'com/cbc_more_content/compat/SableDropCompat$LaunchFrame.class',
    'com/cbc_more_content/effects/WarnauticsExplosion.class',
    'com/cbc_more_content/effects/BlastScorch$Change.class',
    'com/cbc_more_content/effects/MineExplosionHandler.class',
    'com/cbc_more_content/block/C4BlockEntity.class',
    'com/cbc_more_content/compat/RadarCompat.class',
    'META-INF/neoforge.mods.toml'
)) {
    if ($entry -notin $jarEntries) { throw "Missing pinned artifact entry: $entry" }
}

$networking = Get-JavapText 'com.cbc_more_content.network.ModNetworking'
$payloadDescriptors = @{
    'lambda$handleLaunchpadSettings$0' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/LaunchpadSettingsPayload;)V'
    'lambda$handleAim9Settings$18' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/Aim9SettingsPayload;)V'
    'lambda$handleRocketPodSettings$17' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/RocketPodSettingsPayload;)V'
    'lambda$handleRadarSettings$16' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/RadarSettingsPayload;)V'
    'lambda$handleHardpointMode$5' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/HardpointModePayload;)V'
    'lambda$handleConfigureC4$6' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/ConfigureC4Payload;)V'
    'lambda$handleConfigureBomb$4' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/ConfigureBombPayload;)V'
    'lambda$handleC4Code$8' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/C4CodePayload;)V'
    'lambda$handleSirenSettings$14' = '(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lcom/cbc_more_content/network/SirenSettingsPayload;)V'
}
foreach ($contract in $payloadDescriptors.GetEnumerator()) {
    Assert-Contains $networking $contract.Key "server payload handler $($contract.Key)"
    Assert-Contains $networking "descriptor: $($contract.Value)" "server payload descriptor $($contract.Key)"
}

$launchpad = Get-JavapText 'com.cbc_more_content.block.MissileLaunchpadBlock'
Assert-Contains $launchpad 'launch(net.minecraft.server.level.ServerLevel, net.minecraft.core.BlockPos,' 'launch entry point'
Assert-Contains $launchpad 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lcom/cbc_more_content/block/MissileLaunchpadBlock$Result;' 'launch handler descriptor'
Assert-Contains $launchpad 'CruiseMissileProjectile.setGuidance:(Lcom/cbc_more_content/block/CruiseMissileBlockEntity$Guidance;Lnet/minecraft/core/BlockPos;I)V' 'native effective guidance target setter'
Assert-Contains $launchpad 'CruiseMissileProjectile.setTargetEntity:(Lnet/minecraft/world/entity/Entity;)V' 'native effective radar entity setter'
Assert-Contains $launchpad 'RadarCompat.selectedContact:' 'native selected contact read'
Assert-Contains $launchpad 'RadarCompat.selectedTargetPos:' 'native coordinate fallback site requiring CMI rejection'
Assert-Contains $launchpad 'SableDropCompat.resolveLaunch:' 'native launch frame and Sable transform callsite'
Assert-Contains $launchpad 'SableDropCompat.resolveLaunch:(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lcom/cbc_more_content/compat/SableDropCompat$LaunchFrame;' 'exact native launch frame descriptor'
Assert-Contains $launchpad 'ServerLevel.addFreshEntity:(Lnet/minecraft/world/entity/Entity;)Z' 'native cruise missile spawn callsite'
Assert-Contains $launchpad 'MissileLaunchpadBlockEntity.setMissile:(Lnet/minecraft/world/item/ItemStack;)V' 'native loaded missile consumption after spawn'
$launchpadMethod = Get-JavapMethodSection $launchpad '^  public static .* launch\('
$launchpadSpawnAt = $launchpadMethod.IndexOf('ServerLevel.addFreshEntity:(Lnet/minecraft/world/entity/Entity;)Z')
$launchpadConsumeAt = $launchpadMethod.IndexOf('MissileLaunchpadBlockEntity.setMissile:(Lnet/minecraft/world/item/ItemStack;)V')
if ($launchpadSpawnAt -lt 0 -or $launchpadConsumeAt -lt $launchpadSpawnAt) {
    throw 'Missile launchpad must reach addFreshEntity before clearing its loaded missile'
}

$rocketPod = Get-JavapText 'com.cbc_more_content.block.RocketPodBlock'
Assert-Contains $rocketPod 'launchRocket(net.minecraft.server.level.ServerLevel, net.minecraft.core.BlockPos,' 'aircraft Rocket Pod launch entry'
Assert-Contains $rocketPod 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z' 'Rocket Pod launch handler descriptor'
Assert-Contains $rocketPod 'SableDropCompat.resolveLaunch:' 'native Rocket Pod launch frame and Sable transform callsite'
Assert-Contains $rocketPod 'SableDropCompat.resolveLaunch:(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lcom/cbc_more_content/compat/SableDropCompat$LaunchFrame;' 'exact Rocket Pod launch frame descriptor'
Assert-Contains $rocketPod 'ServerLevel.addFreshEntity:(Lnet/minecraft/world/entity/Entity;)Z' 'native Rocket Pod projectile spawn callsite'
$rocketPodEntity = Get-JavapText 'com.cbc_more_content.block.RocketPodBlockEntity'
Assert-Contains $rocketPodEntity 'RocketPodBlock.launchRocket:(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z' 'caller that consumes a Rocket Pod salvo item only after launch success'
Assert-Contains $rocketPodEntity 'NonNullList.set:(ILjava/lang/Object;)Ljava/lang/Object;' 'native Rocket Pod salvo item consumption'
$rocketPodTick = Get-JavapMethodSection $rocketPodEntity '^  public static void serverTick\('
$rocketLaunchAt = $rocketPodTick.IndexOf('RocketPodBlock.launchRocket:(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z')
$rocketConsumeAt = $rocketPodTick.IndexOf('NonNullList.set:(ILjava/lang/Object;)Ljava/lang/Object;')
if ($rocketLaunchAt -lt 0 -or $rocketConsumeAt -lt $rocketLaunchAt) {
    throw 'Rocket Pod salvo item is not consumed after launchRocket reports success'
}

$launchpadMixinPath = Join-Path $PSScriptRoot '..\src\main\java\local\cmi\mixin\warn\WarnauticsLaunchpadAuthorizationMixin.java'
$launchpadMixin = Get-Content -LiteralPath $launchpadMixinPath -Raw
foreach ($contract in @(
    '@WrapMethod(method = LAUNCH',
    'withCruiseMissileLaunch',
    'SableDropCompat;resolveLaunch(',
    'acceptNativeCruiseLaunchFrame',
    'validateNativeCruiseGuidanceTarget',
    'validateNativeCruiseTargetEntity',
    'beforeNativeCruiseMissileSpawn',
    'afterNativeCruiseMissileSpawn'
)) { Assert-Contains $launchpadMixin $contract "Cruise launch lifecycle handler $contract" }
if ($launchpadMixin.Contains('setController(')) { throw 'Cruise launch attribution must use the scoped launchpad owner, not setController/radar identity' }

$rocketMixinPath = Join-Path $PSScriptRoot '..\src\main\java\local\cmi\mixin\warn\WarnauticsRocketPodAuthorizationMixin.java'
$rocketMixin = Get-Content -LiteralPath $rocketMixinPath -Raw
foreach ($contract in @(
    'withRocketPodLaunch',
    'SableDropCompat;resolveLaunch(',
    'acceptNativeRocketPodLaunchFrame',
    'beforeNativeRocketPodSpawn',
    'afterNativeRocketPodSpawn'
)) { Assert-Contains $rocketMixin $contract "Rocket Pod launch lifecycle handler $contract" }

$aim9 = Get-JavapText 'com.cbc_more_content.block.Aim9BlockEntity'
Assert-Contains $aim9 'lambda$serverTick$3(net.minecraft.server.level.ServerLevel, net.minecraft.core.BlockPos,' 'Aim-9 target predicate'
Assert-Contains $aim9 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lcom/cbc_more_content/munitions/CruiseMissileProjectile;)Z' 'Aim-9 handler descriptor'
$scorch = Get-JavapText 'com.cbc_more_content.effects.BlastScorch$Change'
Assert-Contains $scorch 'apply(net.minecraft.server.level.ServerLevel, net.minecraft.core.BlockPos)' 'direct scorch call'
Assert-Contains $scorch 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V' 'direct scorch descriptor'
Assert-Contains $scorch 'ServerLevel.setBlock:' 'direct scorch block write'
$scorchPass = Get-JavapText 'com.cbc_more_content.effects.BlastScorch'
Assert-Contains $scorchPass 'scuffAt(net.minecraft.server.level.ServerLevel, net.minecraft.world.phys.Vec3, double, float)' 'bounded scorch pass'
Assert-Contains $scorchPass 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;DF)V' 'bounded scorch descriptor'

$radarCompat = Get-JavapText 'com.cbc_more_content.compat.RadarCompat'
Assert-Contains $radarCompat 'monitorController(net.minecraft.world.level.Level, net.minecraft.core.BlockPos)' 'radar controller resolver'
Assert-Contains $radarCompat 'descriptor: (Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;' 'radar controller resolver descriptor'
Assert-Contains $radarCompat 'selectedContact(net.minecraft.world.level.Level, net.minecraft.core.BlockPos)' 'native selected contact resolver'
Assert-Contains $radarCompat 'descriptor: (Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Ljava/lang/String;' 'native selected contact descriptor'

$mine = Get-JavapText 'com.cbc_more_content.effects.MineExplosionHandler'
Assert-Contains $mine 'detonateSmallShrapnel(net.minecraft.server.level.ServerLevel,' 'mine detonation scope'
Assert-Contains $mine 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/phys/Vec3;F)V' 'mine detonation descriptor'
Assert-Contains $mine 'applyPressure(net.minecraft.server.level.ServerLevel,' 'direct mine pressure effects'
Assert-Contains $mine 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/phys/Vec3;F)V' 'mine pressure descriptor'
Assert-Contains $mine 'LivingEntity.hurt:' 'mine pressure damage callsite'
Assert-Contains $mine 'ConcussionHandler.offer:' 'mine concussion callsite'

$explosion = Get-JavapText 'com.cbc_more_content.effects.WarnauticsExplosion'
Assert-Contains $explosion 'explode();' 'custom explosion method'
Assert-Contains $explosion 'descriptor: ()V' 'custom explosion descriptor'
Assert-Contains $explosion 'finalizeExplosion(boolean)' 'custom explosion finalizer'
Assert-Contains $explosion 'descriptor: (Z)V' 'custom explosion finalizer descriptor'
Assert-Contains $explosion 'BlastScorch$Change.apply:' 'scorch finalizer callsite'
$c4 = Get-JavapText 'com.cbc_more_content.block.C4BlockEntity'
Assert-Contains $c4 'blow(net.minecraft.server.level.ServerLevel, net.minecraft.core.BlockPos)' 'C4 block-removal entry'
Assert-Contains $c4 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V' 'C4 block-removal descriptor'
Assert-Contains $c4 'explode:(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;)V' 'C4 dependent explosion call'

$bomb = Get-JavapText 'com.cbc_more_content.effects.BombExplosionHandler'
Assert-Contains $bomb 'detonateBreachingCharge(net.minecraft.server.level.ServerLevel,' 'C4 native blast route'
Assert-Contains $bomb 'detonateInternal:(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/phys/Vec3;FFLcom/cbc_more_content/bomb/BombSize;ILcom/cbc_more_content/effects/BombExplosionHandler$FxStyle;)V' 'breaching charge dispatch'
Assert-Contains $bomb 'detonateInternal(net.minecraft.server.level.ServerLevel,' 'bounded native bomb body'
Assert-Contains $bomb 'descriptor: (Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/phys/Vec3;FFLcom/cbc_more_content/bomb/BombSize;ILcom/cbc_more_content/effects/BombExplosionHandler$FxStyle;)V' 'bounded native bomb descriptor'
Assert-Contains $bomb 'applyBlastToEntities(net.minecraft.server.level.ServerLevel,' 'direct entity effect body'
Assert-Contains $bomb 'Entity.ignoreExplosion:(Lnet/minecraft/world/level/Explosion;)Z' 'whole target effect gate'
Assert-Contains $bomb 'Entity.hurt:(Lnet/minecraft/world/damagesource/DamageSource;F)Z' 'native blast damage callsite'

$mixinConfig = Get-Content -LiteralPath (Join-Path $PSScriptRoot '..\src\main\resources\cmi.mixins.json') -Raw
try { $null = $mixinConfig | ConvertFrom-Json } catch { throw "Invalid cmi.mixins.json: $($_.Exception.Message)" }
$mixins = @(
    'warn.WarnauticsExplosionProtectionMixin',
    'warn.WarnauticsFinalizationProtectionMixin',
    'warn.WarnauticsBombEffectProtectionMixin',
    'warn.WarnauticsBlastScorchScopeMixin',
    'warn.WarnauticsBlastScorchProtectionMixin',
    'warn.WarnauticsMineEffectProtectionMixin',
    'warn.WarnauticsC4ProtectionMixin',
    'warn.WarnauticsPayloadAuthorizationMixin',
    'warn.WarnauticsLaunchpadAuthorizationMixin',
    'warn.WarnauticsRocketPodAuthorizationMixin',
    'warn.WarnauticsAim9TargetAuthorizationMixin'
)
foreach ($mixin in $mixins) {
    if (-not $mixinConfig.Contains('"' + $mixin + '"')) { throw "Mixin not registered: $mixin" }
    $path = Join-Path $PSScriptRoot ('..\src\main\java\local\cmi\mixin\' + $mixin.Replace('.', '\') + '.java')
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Mixin source missing: $path" }
    if (-not (Select-String -LiteralPath $path -Pattern '@Pseudo' -Quiet)) { throw "Optional mixin is not @Pseudo: $mixin" }
}

$toml = Get-Content -LiteralPath (Join-Path $PSScriptRoot '..\src\main\resources\META-INF\neoforge.mods.toml') -Raw
if ($toml -notmatch '(?s)\[\[dependencies\.create_military_integration\]\]\s*modId="cbc_more_content"\s*type="optional"\s*versionRange="\[1\.2\.1\]"\s*side="BOTH"') {
    throw 'Warnautics must remain an optional 1.2.1 dependency'
}

$directImports = Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot '..\src\main\java') -Filter '*.java' -Recurse |
    Select-String -Pattern '^\s*import\s+com\.cbc_more_content\.'
if ($directImports) { throw 'Optional Warnautics types must not be linked from Java imports' }

Write-Output "Warnautics static contract verification passed: $actualHash"
