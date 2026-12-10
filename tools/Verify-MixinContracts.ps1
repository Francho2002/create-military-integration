param(
    [Parameter(Mandatory)][string]$Mods,
    [Parameter(Mandatory)][string]$Candidates,
    [string]$Minecraft
)
$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
$buildClasses = Join-Path $project 'build/classes/java/main'
if (!$Minecraft) {
    $cache = Join-Path $project '.gradle-home/caches/neoformruntime/intermediate_results'
    $items = @(Get-ChildItem -LiteralPath $cache -File -Filter 'sourcesAndCompiledWithNeoForge*output.jar' -ErrorAction SilentlyContinue)
    if ($items.Count -ne 1) { throw 'Pass -Minecraft with the exact generated NeoForge Minecraft artifact' }
    $Minecraft = $items[0].FullName
}
$jars = @((Get-ChildItem -LiteralPath $Mods -File -Filter '*.jar').FullName) +
        @((Get-ChildItem -LiteralPath $Candidates -File -Filter '*.jar').FullName) +
        @((Get-ChildItem -LiteralPath "$project/build/compile-nested" -File -Filter '*.jar' -ErrorAction SilentlyContinue).FullName) + @($Minecraft)
$classpath = @($buildClasses) + $jars -join [IO.Path]::PathSeparator
Add-Type -AssemblyName System.IO.Compression.FileSystem
$classes = @{}
foreach ($file in $jars) {
    $zip = [IO.Compression.ZipFile]::OpenRead($file)
    try { foreach ($entry in $zip.Entries) { if ($entry.FullName.EndsWith('.class')) { $classes[$entry.FullName.Substring(0,$entry.FullName.Length-6).Replace('/','.')] = $true } } }
    finally { $zip.Dispose() }
}

function Read-Annotations([string]$Text, [string]$Name) {
    $result = @()
    foreach ($m in [regex]::Matches($Text, "@$Name\s*\(")) {
        $open = $Text.IndexOf('(', $m.Index)
        $depth = 0; $quoted = $false; $escaped = $false; $close = -1
        for ($i=$open; $i -lt $Text.Length; $i++) {
            $ch = $Text[$i]
            if ($quoted) {
                if ($escaped) { $escaped=$false; continue }
                if ($ch -eq '\') { $escaped=$true; continue }
                if ($ch -eq '"') { $quoted=$false }
                continue
            }
            if ($ch -eq '"') { $quoted=$true; continue }
            if ($ch -eq '(') { $depth++ }
            elseif ($ch -eq ')') { $depth--; if ($depth -eq 0) { $close=$i; break } }
        }
        if ($close -lt 0) { continue }
        $result += [pscustomobject]@{ Name=$Name; Start=$m.Index; End=$close+1; Text=$Text.Substring($m.Index,$close+1-$m.Index); Body=$Text.Substring($open+1,$close-$open-1) }
    }
    return $result
}
function Split-TopLevel([string]$Text) {
    $parts = @(); $start=0; $depth=0; $quoted=$false; $escaped=$false
    for ($i=0; $i -lt $Text.Length; $i++) {
        $ch=$Text[$i]
        if ($quoted) { if ($escaped) {$escaped=$false;continue}; if ($ch -eq '\') {$escaped=$true;continue}; if ($ch -eq '"') {$quoted=$false}; continue }
        if ($ch -eq '"') {$quoted=$true;continue}
        if ($ch -in @('(','{','[')) {$depth++}
        elseif ($ch -in @(')','}',']')) {$depth--}
        elseif ($ch -eq ',' -and $depth -eq 0) {$parts += $Text.Substring($start,$i-$start).Trim();$start=$i+1}
    }
    if ($start -lt $Text.Length) {$parts += $Text.Substring($start).Trim()}
    return $parts
}
function Get-Properties([string]$Body) {
    $map=@{}
    foreach ($part in (Split-TopLevel $Body)) { $eq=$part.IndexOf('='); if ($eq -gt 0) {$map[$part.Substring(0,$eq).Trim()]=$part.Substring($eq+1).Trim()} elseif($part -and !$map.ContainsKey('__positional')) {$map['__positional']=$part} }
    return $map
}
function Get-JavaStrings([string]$Expression, [hashtable]$Constants, [int]$Depth=0) {
    if ($Depth -gt 8 -or !$Expression) { return @() }
    $e=$Expression.Trim()
    if ($e.StartsWith('{') -and $e.EndsWith('}')) {
        $all=@(); foreach ($part in (Split-TopLevel $e.Substring(1,$e.Length-2))) {$all += @(Get-JavaStrings $part $Constants ($Depth+1))}; return $all
    }
    if ($e -match '^([A-Za-z_$][\w$]*)$' -and $Constants.ContainsKey($Matches[1])) { return @(Get-JavaStrings $Constants[$Matches[1]] $Constants ($Depth+1)) }
    $matches=[regex]::Matches($e,'"((?:\\.|[^"\\])*)"')
    if ($matches.Count -gt 0) {
        if ($e -match '^\s*\{') { return @($matches | ForEach-Object {$_.Groups[1].Value -replace '\\"','"' -replace '\\\\','\'}) }
        return @((($matches | ForEach-Object {$_.Groups[1].Value -replace '\\"','"' -replace '\\\\','\'}) -join ''))
    }
    return @()
}
function Get-StringConstants([string]$Text) {
    $map=@{}
    foreach ($decl in [regex]::Matches($Text,'(?:private\s+|protected\s+|public\s+)?static\s+final\s+String\s+(\w+)\s*=\s*')) {
        $start=$decl.Index+$decl.Length; $quoted=$false; $escaped=$false; $end=-1
        for ($i=$start; $i -lt $Text.Length; $i++) {
            $ch=$Text[$i]
            if ($quoted) {if($escaped){$escaped=$false;continue};if($ch -eq '\'){$escaped=$true;continue};if($ch -eq '"'){$quoted=$false};continue}
            if ($ch -eq '"') {$quoted=$true;continue}
            if ($ch -eq ';') {$end=$i;break}
        }
        if ($end -gt $start) {$map[$decl.Groups[1].Value]=$Text.Substring($start,$end-$start).Trim()}
    }
    return $map
}
function Read-Javap([string]$ClassName, [switch]$Code) {
    $key="$ClassName|$($Code.IsPresent)"
    if ($script:javapCache.ContainsKey($key)) { return $script:javapCache[$key] }
    $javapArgs=@('-classpath',$classpath,'-p','-s'); if ($Code) {$javapArgs += '-c'}; $javapArgs += $ClassName
    $text=(& javap @javapArgs 2>&1) -join "`n"
    if ($LASTEXITCODE -ne 0) { throw "javap failed for $ClassName : $text" }
    $script:javapCache[$key]=$text; return $text
}
function Get-MethodRecords([string]$Text) {
    $lines=$Text -split "`r?`n"; $records=@()
    for ($i=0; $i -lt $lines.Length; $i++) {
        if ($lines[$i] -notmatch '^\s{2,}.+\([^;]*\);\s*$') {continue}
        $header=$lines[$i]; $pre=$header.Substring(0,$header.LastIndexOf('(')).Trim()
        $name=($pre -split '\s+')[-1]
        $d=$i+1
        while ($d -lt [Math]::Min($i+4,$lines.Length) -and $lines[$d] -notmatch '^\s*descriptor:\s*(\S+)') {$d++}
        if ($d -ge $lines.Length -or $lines[$d] -notmatch '^\s*descriptor:\s*(\S+)') {continue}
        $descriptor=$Matches[1]
        $end=$d+1
        while ($end -lt $lines.Length -and $lines[$end] -notmatch '^\s{2,}.+\([^;]*\);\s*$') {$end++}
        $records += [pscustomobject]@{Name=$name;Descriptor=$descriptor;Header=$header;Block=($lines[$d..([Math]::Max($d,$end-1))] -join "`n")}
    }
    return $records
}
function Get-FieldRecords([string]$Text) {
    $lines=$Text -split "`r?`n"; $records=@()
    for ($i=0; $i -lt $lines.Length-1; $i++) {
        if ($lines[$i] -match '^\s{2,}.+\s(?<name>[A-Za-z_$][\w$]*);\s*$') {
            $fieldName=$Matches['name']
            if ($lines[$i+1] -match '^\s*descriptor:\s*(\S+)') {$fieldDescriptor=$Matches[1];$records += [pscustomobject]@{Name=$fieldName;Descriptor=$fieldDescriptor}}
        }
    }
    return $records
}
function Split-Descriptor([string]$Descriptor) {
    if ($Descriptor -notmatch '^\((.*?)\)(.+)$') { throw "Invalid method descriptor: $Descriptor" }
    $argText=$Matches[1]; $ret=$Matches[2]; $args=@()
    for ($i=0; $i -lt $argText.Length;) {
        $start=$i; while ($i -lt $argText.Length -and $argText[$i] -eq '[') {$i++}
        if ($i -ge $argText.Length) {throw "Invalid descriptor: $Descriptor"}
        if ($argText[$i] -eq 'L') {$semi=$argText.IndexOf(';',$i);if($semi -lt 0){throw "Invalid descriptor: $Descriptor"};$i=$semi+1}
        else {$i++}
        $args += $argText.Substring($start,$i-$start)
    }
    return [pscustomobject]@{Args=$args;Return=$ret}
}
function Get-TargetMethods([string]$TargetClass,[string]$Selector) {
    if ($Selector -match '^([^\s(]+)(\(.*\).+)?$') {$name=$Matches[1];$desc=$Matches[2]} else {return @()}
    $all=Get-MethodRecords (Read-Javap $TargetClass -Code)
    $selected=@($all | Where-Object {$_.Name -eq $name -and (!$desc -or $_.Descriptor -eq $desc)})
    if (!$desc -and $selected.Count -gt 1) {$script:unresolved.Add("Overloaded name-only selector $TargetClass.$Selector")}
    return $selected
}
function Get-HandlerDescriptor([string]$MixinClass,[string]$AfterAnnotation) {
    $decl=[regex]::Match($AfterAnnotation,'(?s)^\s*(?:(?:public|private|protected|static|final|synchronized|abstract)\s+)*(?:[\w.$<>?, \[\]]+\s+)(?<name>[A-Za-z_$][\w$]*)\s*\(')
    if (!$decl.Success) {return $null}
    $methods=Get-MethodRecords (Read-Javap $MixinClass)
    $matches=@($methods | Where-Object {$_.Name -eq $decl.Groups['name'].Value})
    if ($matches.Count -ne 1) {return $null}
    return [pscustomobject]@{Name=$decl.Groups['name'].Value;Descriptor=$matches[0].Descriptor}
}
function Test-Callsite([string]$InstructionType,[string]$Target,[int]$Ordinal,[string]$MethodBlock) {
    if ($InstructionType -eq 'INVOKE' -and $Target -match '^L([^;]+);([^(:]+)(\(.*\).+)$') {
        $needle="Method $($Matches[1]).$($Matches[2]):$($Matches[3])"; $owner=$Matches[1]; $memberDesc=$Matches[3]
        $pattern='^\s*\d+:\s+(invokevirtual|invokespecial|invokestatic|invokeinterface)\s+.*// (?:Interface)?'+[regex]::Escape($needle)+'\s*$'
    } elseif ($InstructionType -eq 'FIELD' -and $Target -match '^L([^;]+);([^:]+):(.+)$') {
        $needle="Field $($Matches[1]).$($Matches[2]):$($Matches[3])"; $owner=$Matches[1]; $memberDesc=$Matches[3]
        $pattern='^\s*\d+:\s+(getfield|putfield|getstatic|putstatic)\s+.*// '+[regex]::Escape($needle)+'\s*$'
    } else {return [pscustomobject]@{Resolved=$false;Count=0;Opcode='';Owner='';Descriptor=''}}
    $hits=@(); foreach ($line in ($MethodBlock -split "`r?`n")) {if ($line -match $pattern) {$hits += [pscustomobject]@{Line=$line;Opcode=$Matches[1]}}}
    return [pscustomobject]@{Resolved=$true;Count=$hits.Count;Opcode=$(if($hits.Count -gt 0){$hits[0].Opcode}else{''});Owner=$owner;Descriptor=$memberDesc;Hits=$hits}
}
function Get-EligibleCallsiteCount([int[]]$Counts,[int]$Ordinal) {
    $eligible=0
    foreach($count in $Counts) {
        if($Ordinal -lt 0) {$eligible += $count}
        elseif($count -gt $Ordinal) {$eligible++}
    }
    return $eligible
}

$script:javapCache=@{}; $script:unresolved=[System.Collections.Generic.List[string]]::new(); $script:failures=[System.Collections.Generic.List[string]]::new()
$radars=@($jars | Where-Object { [IO.Path]::GetFileName($_) -eq 'create_radar-5.1.3-1.21.1.jar' })
if ($radars.Count -lt 1) {throw 'Expected create_radar-5.1.3-1.21.1.jar in the verifier fixture'}
$radarHash=(Get-FileHash -LiteralPath $radars[0] -Algorithm SHA256).Hash
if ($radarHash -ne 'F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25') {throw "Unexpected Create: Radars 5.1.3 hash: $radarHash"}
foreach($radarCopy in $radars | Select-Object -Skip 1) {if ((Get-FileHash -LiteralPath $radarCopy -Algorithm SHA256).Hash -ne $radarHash) {throw 'Conflicting Create: Radars JARs in verifier fixture'}}
$radarClass='com.happysg.radar.block.controller.firing.FireControllerBlockEntity'
$writeDesc='(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/core/HolderLookup$Provider;Z)V'
$writeRec=@((Get-MethodRecords (Read-Javap $radarClass -Code)) | Where-Object {$_.Name -eq 'write' -and $_.Descriptor -eq $writeDesc})
if ($writeRec.Count -ne 1 -or $writeRec[0].Block -notmatch 'invokespecial\s+.*// Method com/simibubi/create/foundation/blockEntity/SmartBlockEntity\.write:' -or $writeRec[0].Block -match 'SmartBlockEntity\.read:') {throw 'Radars 5.1.3 FireController.write no longer matches the reviewed native serialization contract'}
$mixinsJson=Get-Content -Raw -LiteralPath (Join-Path $project 'src/main/resources/cmi.mixins.json') | ConvertFrom-Json
$configured=@($mixinsJson.mixins) + @($mixinsJson.client)
if ($configured -contains 'safety.FireControllerPersistenceMixin' -or (Test-Path (Join-Path $project 'src/main/java/local/cmi/mixin/safety/FireControllerPersistenceMixin.java'))) {throw 'Obsolete FireControllerPersistenceMixin was reintroduced'}

$checkedSelectors=0; $checkedCallsites=0; $checkedHandlers=0; $unresolvedKinds=@{}
# Regression for Mixin's multi-method selector semantics: one required match is
# satisfied across the selected methods; removing the last match must fail.
if ((Get-EligibleCallsiteCount -Counts @(0,1) -Ordinal 0) -ne 1 -or
    (Get-EligibleCallsiteCount -Counts @(0,0) -Ordinal 0) -ne 0 -or
    (Get-EligibleCallsiteCount -Counts @(0,2) -Ordinal -1) -ne 2) {
    throw 'Mandatory callsite aggregation self-test failed'
}
foreach ($entry in $configured) {
    $relative=$entry.Replace('.','/')+'.java'; $sourcePath=Join-Path $project ('src/main/java/'+$mixinsJson.package.Replace('.','/')+'/'+$relative)
    if (!(Test-Path $sourcePath)) {throw "Configured mixin source missing: $entry"}
    $source=Get-Content -Raw -LiteralPath $sourcePath
    $constantMap=Get-StringConstants $source
    $imports=@([regex]::Matches($source,'import\s+([\w.$*]+);') | ForEach-Object {$_.Groups[1].Value})
    $mixinAnn=@(Read-Annotations $source 'Mixin' | Select-Object -First 1)
    if (!$mixinAnn) {$script:unresolved.Add("Mixin target not statically parsed: $entry");continue}
    $mProps=Get-Properties $mixinAnn[0].Body; $targetClasses=@()
    foreach($classMatch in [regex]::Matches($mixinAnn[0].Body,'([\w.$]+)\.class')) {
        $short=$classMatch.Groups[1].Value; $resolved=$imports | Where-Object {$_ -eq $short -or $_.EndsWith('.'+$short)} | Select-Object -First 1
        if (!$resolved) {
            foreach($wildcard in ($imports | Where-Object {$_.EndsWith('.*')})) {$candidate=$wildcard.Substring(0,$wildcard.Length-1)+$short;if($classes.ContainsKey($candidate)){$resolved=$candidate;break}}
        }
        if (!$resolved -and $classes.ContainsKey($short)) {$resolved=$short}
        if ($resolved) {$targetClasses += $resolved} else {$script:unresolved.Add("Class-literal target not resolved: $entry -> $short")}
    }
    if ($mProps.ContainsKey('targets')) {$targetClasses += @(Get-JavaStrings $mProps['targets'] $constantMap)}
    $targetClasses=@($targetClasses | Select-Object -Unique)
    if (!$targetClasses.Count) {$script:unresolved.Add("Mixin target is unresolved: $entry");continue}
    $mixinClass=$mixinsJson.package+'.'+$entry
    foreach ($targetClass in $targetClasses) {
    if (!$classes.ContainsKey($targetClass) -and !(Test-Path (Join-Path $buildClasses ($targetClass.Replace('.','/')+'.class')))) {throw "Mixin target absent from fixture: $entry -> $targetClass"}
    $targetRecords=Get-MethodRecords (Read-Javap $targetClass -Code)
    $injectors=@(Read-Annotations $source 'Inject') + @(Read-Annotations $source 'Redirect') + @(Read-Annotations $source 'WrapMethod') + @(Read-Annotations $source 'WrapOperation')
    foreach ($injector in $injectors) {
        $kind=$injector.Name; $props=Get-Properties $injector.Body
        foreach($forbidden in 'require','expect') {
            if($props.ContainsKey($forbidden) -and $props[$forbidden] -match '^0$') {$script:failures.Add("$kind must not set $forbidden=0: $entry")}
        }
        if (!$props.ContainsKey('method')) {$script:unresolved.Add("$kind selector absent/unresolved: $entry");continue}
        $selectors=@(Get-JavaStrings $props['method'] $constantMap)
        if (!$selectors.Count) {$script:unresolved.Add("$kind selector not statically resolved: $entry (method expression: $($props['method']))");continue}
        $selected=@(); foreach($selector in $selectors) {$selected += @(Get-TargetMethods $targetClass $selector)}
        if (!$selected.Count) {$script:failures.Add("Target method missing for $kind in ${targetClass}: $($selectors -join ', ')");continue}
        $checkedSelectors++
        $ats=@(Read-Annotations $injector.Text 'At')
        $callsiteEvidence=@(); $eligibleCallsites=0; $staticallyCheckedCallsite=$false
        foreach ($at in $ats) {
            $atProps=Get-Properties $at.Body; if (!$atProps.ContainsKey('target')) {continue}
            $targets=@(Get-JavaStrings $atProps['target'] $constantMap)
            $atType=''; $atValue=''; if($atProps.ContainsKey('value')) {$atValue=$atProps['value']} elseif($atProps.ContainsKey('__positional')) {$atValue=$atProps['__positional']}; if($atValue) {$vals=@(Get-JavaStrings $atValue $constantMap);if($vals.Count){$atType=$vals[0]}}
            if (!$targets.Count -or $atType -notin @('INVOKE','FIELD')) {$script:unresolved.Add("$kind @At target not statically checked: $entry (type: $atType; target expression: $($atProps['target']))");continue}
            $staticallyCheckedCallsite=$true
            $ordinal=-1; if($atProps.ContainsKey('ordinal') -and $atProps['ordinal'] -match '^\d+$') {$ordinal=[int]$atProps['ordinal']}
            $candidateCounts=@()
            foreach($target in $targets) {
                foreach($method in $selected) {
                    $call=Test-Callsite $atType $target $ordinal $method.Block
                    if (!$call.Resolved) {$script:unresolved.Add("Unparsed $atType target $target in $targetClass.$($method.Name)$($method.Descriptor)");continue}
                    $candidateCounts += [int]$call.Count
                    if ($call.Count -gt $ordinal) {
                        $checkedCallsites++
                        if ($call.Hits.Count -gt 0) {$callsiteEvidence += [pscustomobject]@{Type=$atType;Opcode=$call.Opcode;Owner=$call.Owner;Descriptor=$call.Descriptor;MethodName=$method.Name;MethodDescriptor=$method.Descriptor}}
                    }
                }
            }
            $eligibleCallsites += Get-EligibleCallsiteCount -Counts $candidateCounts -Ordinal $ordinal
        }
        $required=1; if($props.ContainsKey('require') -and $props['require'] -match '^\d+$') {$required=[int]$props['require']}
        if($staticallyCheckedCallsite -and $eligibleCallsites -lt $required) {$targetSummary=($ats | ForEach-Object { (Get-Properties $_.Body)['target'] }) -join '; '; $script:failures.Add("Missing required $kind callsite(s): $atType $targetSummary across selectors [$($selectors -join ', ')] in $targetClass (eligible=$eligibleCallsites, require=$required)")}
        $after=$source.Substring($injector.End)
        $declEnd=$after.IndexOf('{'); if($declEnd -lt 0){$declEnd=$after.Length}
        $handlerDeclaration=$after.Substring(0,$declEnd); $localCount=[regex]::Matches($handlerDeclaration,'@Local\s*\(').Count
        $handler=Get-HandlerDescriptor $mixinClass $after
        if (!$handler) {$script:unresolved.Add("$kind handler descriptor not resolved: $entry");continue}
        $handlerParts=Split-Descriptor $handler.Descriptor
        if ($kind -eq 'WrapMethod' -and $selected.Count -eq 1) {
            $targetParts=Split-Descriptor $selected[0].Descriptor
            if ($handlerParts.Args.Count -ne ($targetParts.Args.Count+1) -or $handlerParts.Args[-1] -ne 'Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;' -or $handlerParts.Return -ne $targetParts.Return) {$script:failures.Add("WrapMethod handler signature mismatch: $entry.$($handler.Name) -> $($selected[0].Name)$($selected[0].Descriptor)")}
            else {
            $checkedHandlers++
            }
        } elseif ($kind -eq 'Inject' -and $selected.Count -eq 1) {
            if ($handlerParts.Return -ne 'V' -or !$handlerParts.Args.Count -or $handlerParts.Args[-1] -notmatch '^Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo(Returnable)?;$') {$script:failures.Add("Inject handler must end with CallbackInfo and return void: $entry.$($handler.Name)");continue}
            $prefix=@($handlerParts.Args | Select-Object -SkipLast 1); $targetParts=Split-Descriptor $selected[0].Descriptor
            if ($prefix.Count -lt $localCount) {$script:failures.Add("Inject handler declares more @Local captures than parameters: $entry.$($handler.Name)")}
            else {$capturedTargetCount=$prefix.Count-$localCount
                if ($capturedTargetCount -gt $targetParts.Args.Count) {$script:unresolved.Add("Inject handler captures additional unannotated locals: $entry.$($handler.Name)")}
                elseif ($capturedTargetCount -gt 0 -and (($prefix | Select-Object -First $capturedTargetCount) -join '|') -ne (($targetParts.Args | Select-Object -First $capturedTargetCount) -join '|')) {$script:unresolved.Add("Inject handler uses coercion or mapped parameter types: $entry.$($handler.Name)")}
                else {$checkedHandlers++}
            }
        } elseif ($kind -in @('Redirect','WrapOperation') -and $callsiteEvidence.Count -gt 0) {
            $uniqueEvidence=@($callsiteEvidence | Select-Object Type,Opcode,Owner,Descriptor -Unique)
            if($uniqueEvidence.Count -ne 1) {$script:unresolved.Add("$kind has multiple distinct static callsite signatures requiring handler review: $entry");continue}
            if($kind -eq 'Redirect' -and $selected.Count -gt 1) {$script:unresolved.Add("Redirect over multiple method selectors requires enclosing-argument review: $entry");continue}
            $callsite=$uniqueEvidence[0]; $expectedArgs=@(); $expectedReturn=''
            if ($callsite.Type -eq 'INVOKE') {
                $targetParts=Split-Descriptor $callsite.Descriptor
                $expectedArgs=@($targetParts.Args)
                if ($callsite.Opcode -ne 'invokestatic') {$expectedArgs=@("L$($callsite.Owner);") + $expectedArgs}
                $expectedReturn=$targetParts.Return
            } elseif ($callsite.Type -eq 'FIELD') {
                $fieldType=$callsite.Descriptor
                switch ($callsite.Opcode) {
                    'getfield' {$expectedArgs=@("L$($callsite.Owner);");$expectedReturn=$fieldType}
                    'putfield' {$expectedArgs=@("L$($callsite.Owner);",$fieldType);$expectedReturn='V'}
                    'getstatic' {$expectedArgs=@();$expectedReturn=$fieldType}
                    'putstatic' {$expectedArgs=@($fieldType);$expectedReturn='V'}
                }
            }
            $baseArgs=@($expectedArgs); $outerParts=Split-Descriptor $selected[0].Descriptor
            $baseMatches=$false; $capturesOuter=$false
            if ($kind -eq 'WrapOperation') {
                if ($handlerParts.Args.Count -lt ($baseArgs.Count+1) -or $handlerParts.Args[$baseArgs.Count] -ne 'Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;') {$script:failures.Add("WrapOperation handler Operation position mismatch: $entry.$($handler.Name)");continue}
                $extraCount=$handlerParts.Args.Count-$baseArgs.Count-1
                if ($extraCount -ne $localCount) {$script:failures.Add("WrapOperation handler local capture count mismatch: $entry.$($handler.Name)");continue}
                $baseMatches=(($handlerParts.Args | Select-Object -First $baseArgs.Count) -join '|') -eq ($baseArgs -join '|')
            } else {
                $actualArgs=@($handlerParts.Args); $extraCount=$actualArgs.Count-$baseArgs.Count
                $allowedWithOuter=($extraCount -eq ($outerParts.Args.Count+$localCount) -and $outerParts.Args.Count -gt 0)
                $allowedWithLocals=($extraCount -eq $localCount)
                if ((!$allowedWithOuter -and !$allowedWithLocals) -or $handlerParts.Return -ne $expectedReturn) {$script:failures.Add("Redirect handler arity/return mismatch: $entry.$($handler.Name)");continue}
                $baseMatches=(($actualArgs | Select-Object -First $baseArgs.Count) -join '|') -eq ($baseArgs -join '|')
                if ($allowedWithOuter -and (($actualArgs | Select-Object -Skip $baseArgs.Count -First $outerParts.Args.Count) -join '|') -ne ($outerParts.Args -join '|')) {$script:unresolved.Add("Redirect captured enclosing args require mapping review: $entry.$($handler.Name)");continue}
            }
            $hasCoerce=([regex]::IsMatch($handlerDeclaration,'@Coerce'))
            if (!$baseMatches -and !$hasCoerce) {$script:unresolved.Add("$kind handler parameter coercion or mapped types require runtime review: $entry.$($handler.Name)")}
            elseif ($handlerParts.Return -ne $expectedReturn) {$script:failures.Add("$kind handler return descriptor mismatch: $entry.$($handler.Name)")}
            else {$checkedHandlers++}
        } elseif ($kind -eq 'WrapMethod' -and $selected.Count -gt 1) {
            $script:unresolved.Add("WrapMethod handler signature spans multiple target methods and needs runtime review: $entry.$($handler.Name)")
        } elseif ($kind -eq 'Inject' -and $selected.Count -gt 1) {
            $script:unresolved.Add("Inject handler signature spans multiple target methods and needs runtime review: $entry.$($handler.Name)")
        }
    }
    }
}
foreach ($kind in @('Accessor','Invoker')) {
    foreach ($entry in $configured) {
        $relative=$entry.Replace('.','/')+'.java'; $sourcePath=Join-Path $project ('src/main/java/'+$mixinsJson.package.Replace('.','/')+'/'+$relative); $source=Get-Content -Raw $sourcePath
        $constantMap=Get-StringConstants $source; $imports=@([regex]::Matches($source,'import\s+([\w.$*]+);')|%{$_.Groups[1].Value}); $mixin=@(Read-Annotations $source 'Mixin'|Select-Object -First 1)
        if (!$mixin) {continue}
        $mixProps=Get-Properties $mixin[0].Body; $ownerClasses=@()
        foreach($cm in [regex]::Matches($mixin[0].Body,'([\w.$]+)\.class')) {
            $short=$cm.Groups[1].Value; $target=$imports|Where-Object{$_ -eq $short -or $_.EndsWith('.'+$short)}|Select-Object -First 1
            if (!$target) {foreach($wildcard in ($imports|Where-Object{$_.EndsWith('.*')})){$candidate=$wildcard.Substring(0,$wildcard.Length-1)+$short;if($classes.ContainsKey($candidate)){$target=$candidate;break}}}
            if ($target) {$ownerClasses+=$target}
        }
        if ($mixProps.ContainsKey('targets')) {$ownerClasses+=@(Get-JavaStrings $mixProps['targets'] $constantMap)}
        $ownerClasses=@($ownerClasses|Select-Object -Unique); $mixinClass=$mixinsJson.package+'.'+$entry
        foreach ($ann in (Read-Annotations $source $kind)) {
            $props=Get-Properties $ann.Body; $name=''
            $nameExpression=''; if ($props.ContainsKey('value')) {$nameExpression=$props['value']} elseif($props.ContainsKey('__positional')) {$nameExpression=$props['__positional']}
            if ($nameExpression) {$values=@(Get-JavaStrings $nameExpression $constantMap);if($values.Count){$name=$values[0]}}
            $after=$source.Substring($ann.End); $handler=Get-HandlerDescriptor $mixinClass $after
            if (!$name -and $handler) {
                $derived=$handler.Name -replace '^cmi\$',''
                if ($kind -eq 'Accessor' -and $derived -match '^(get|set|is)(.+)$') {$tail=$Matches[2];$name=$tail.Substring(0,1).ToLowerInvariant()+$tail.Substring(1)}
                elseif ($kind -eq 'Invoker' -and $derived -match '^(invoke|call)(.+)$') {$name=$Matches[2]}
                else {$name=$derived}
            }
            if (!$name) {$script:unresolved.Add("$kind target name unresolved: $entry");continue}
            if (!$ownerClasses.Count) {$script:unresolved.Add("$kind owner unresolved: $entry");continue}
            if (!$handler) {$script:unresolved.Add("$kind handler descriptor unresolved: $entry");continue}
            $handlerParts=Split-Descriptor $handler.Descriptor
            foreach($target in $ownerClasses) {
                $listing=Read-Javap $target
                if ($kind -eq 'Invoker') {
                    $members=@((Get-MethodRecords $listing)|Where-Object{$_.Name -eq $name -and $_.Descriptor -eq $handler.Descriptor})
                    if (!$members.Count) {$script:failures.Add("Invoker descriptor not declared: $entry -> $target.$name$($handler.Descriptor)");continue}
                } else {
                    $fields=@((Get-FieldRecords $listing)|Where-Object{$_.Name -eq $name})
                    if (!$fields.Count) {$script:failures.Add("Accessor field not declared: $entry -> $target.$name");continue}
                    $fieldDesc=$fields[0].Descriptor
                    $getter=($handlerParts.Args.Count -eq 0 -and $handlerParts.Return -eq $fieldDesc)
                    $setter=($handlerParts.Args.Count -eq 1 -and $handlerParts.Args[0] -eq $fieldDesc -and $handlerParts.Return -eq 'V')
                    if (!$getter -and !$setter) {$script:failures.Add("Accessor handler descriptor mismatch: $entry.$($handler.Name) -> ${target}.${name}:$fieldDesc");continue}
                }
                $checkedSelectors++
            }
        }
    }
}
"PASS: Radars 5.1.3 hash and FireController native write contract; mandatory-callsite aggregation regression self-test; $checkedSelectors selector/member checks; $checkedCallsites INVOKE/FIELD callsite/ordinal checks; $checkedHandlers statically matched handler signatures."
if ($script:failures.Count) {
    "STATIC CONTRACT FAILURES: $($script:failures.Count) probable mandatory-injection mismatches:"
    $script:failures | Sort-Object -Unique | ForEach-Object { "- $_" }
}
if ($script:unresolved.Count) {
    "STATICALLY UNRESOLVED: $($script:unresolved.Count) selector/handler cases require review or runtime weaving:"
    $script:unresolved | Sort-Object -Unique | ForEach-Object { "- $_" }
}
"Scope: supplementary static validation only; it does not prove Mixin application order or runtime weaving."
if ($script:failures.Count) {exit 1}
