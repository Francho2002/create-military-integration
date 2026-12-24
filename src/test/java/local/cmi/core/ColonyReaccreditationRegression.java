package local.cmi.core;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

public final class ColonyReaccreditationRegression {
    public static void run() {
        UUID id = new UUID(1, 2), owner = new UUID(3, 4), changed = new UUID(5, 6);
        CompoundTag data = new CompoundTag();
        data.putString("native", "preserved");
        if (LegacyComponentReaccreditation.writeFresh(data, id, 7, owner, "minecraft:overworld", 42, false) ||
                LegacyComponentReaccreditation.read(data).isPresent()) throw new AssertionError("unauthorized write");
        if (!LegacyComponentReaccreditation.writeFresh(data, id, 7, owner, "minecraft:overworld", 42, true))
            throw new AssertionError("authorized write");
        var identity = LegacyComponentReaccreditation.read(data).orElseThrow();
        if (!LegacyComponentReaccreditation.matches(identity, 7, owner, "minecraft:overworld", 42) ||
                LegacyComponentReaccreditation.matches(identity, 7, changed, "minecraft:overworld", 42) ||
                LegacyComponentReaccreditation.matches(identity, 7, owner, "minecraft:the_nether", 42) ||
                LegacyComponentReaccreditation.matches(identity, 7, owner, "minecraft:overworld", 43) ||
                !"preserved".equals(data.getString("native"))) throw new AssertionError("identity binding");
        data.putString("cmiColonyAdministrativeId", "invalid");
        if (LegacyComponentReaccreditation.read(data).isPresent()) throw new AssertionError("malformed identity");
        if (LegacyComponentReaccreditation.eligible(true, true, true, true, false, true, true, true) ||
                LegacyComponentReaccreditation.eligible(true, true, true, true, true, true, false, true) ||
                LegacyComponentReaccreditation.eligible(true, false, true, true, true, true, true, true) ||
                !LegacyComponentReaccreditation.eligible(true, true, true, true, true, true, true, true))
            throw new AssertionError("native evidence required");
        if (!LegacyComponentReaccreditation.writeFresh(data, changed, 7, changed, "minecraft:overworld", 42, true) ||
                !LegacyComponentReaccreditation.read(data).orElseThrow().id().equals(changed) ||
                !"preserved".equals(data.getString("native"))) throw new AssertionError("renewal");
    }
}
