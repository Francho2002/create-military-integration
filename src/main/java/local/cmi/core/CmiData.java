package local.cmi.core;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
/** Independent world data: no writes to third-party databases or mod configuration. */
public final class CmiData extends SavedData {
    // Historical position-keyed records are retained under the original NBT key, but are not active ownership.
    private final Map<Long, Actor> legacyClaims = new HashMap<>();
    // Legacy-only payload retained for lossless NBT preservation; never queried for active ownership.
    private final ListTag legacyShips = new ListTag();
    private final Set<UUID> hotShips = new HashSet<>();
    private final Set<String> enemies = new HashSet<>();
    public static CmiData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(CmiData::new, CmiData::load, null), "create_military_integration");
    }
    public Actor legacyClaim(BlockPos pos) { return legacyClaims.get(pos.asLong()); }
    public Map<Long, Actor> legacyClaims() { return Map.copyOf(legacyClaims); }
    /** Historical manual signature only; this is not current thermal evidence for a Sable sublevel. */
    @Deprecated(forRemoval = false)
    public boolean hot(UUID id) { return hotShips.contains(id); }
    /** Historical manual signature only; preserved for compatibility and never used as active evidence. */
    @Deprecated(forRemoval = false)
    public void hot(UUID id, boolean value) { if(value) hotShips.add(id); else hotShips.remove(id); setDirty(); }
    private static CompoundTag actor(Actor a) { var t=new CompoundTag(); if(a.owner()!=null)t.putUUID("owner",a.owner()); t.putString("iff",a.iff()==null?"":a.iff()); if(a.platform()!=null)t.putUUID("platform",a.platform()); return t; }
    private static Actor actor(CompoundTag t) { return new Actor(t.hasUUID("owner")?t.getUUID("owner"):null,t.getString("iff"),t.hasUUID("platform")?t.getUUID("platform"):null); }
    public static CmiData load(CompoundTag tag, HolderLookup.Provider provider) {
        var d=new CmiData(); for(var v:tag.getList("claims",10)){var t=(CompoundTag)v;d.legacyClaims.put(t.getLong("pos"),actor(t));}
        d.legacyShips.addAll((ListTag)tag.getList("ships",10).copy());
        for(var v:tag.getList("hot",8)) { try{d.hotShips.add(UUID.fromString(v.getAsString()));}catch(IllegalArgumentException ignored){} }
        for(var v:tag.getList("enemies",8))d.enemies.add(v.getAsString()); return d;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        var c=new ListTag(); legacyClaims.forEach((p,a)->{var t=actor(a);t.putLong("pos",p);c.add(t);});tag.put("claims",c);
        tag.put("ships",(ListTag)legacyShips.copy());
        var h=new ListTag();hotShips.forEach(id->h.add(StringTag.valueOf(id.toString())));tag.put("hot",h);
        var e=new ListTag();enemies.forEach(id->e.add(StringTag.valueOf(id)));tag.put("enemies",e);return tag;
    }
}
