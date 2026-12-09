package local.cmi.missiles;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Pure mode policy: ownership is intentionally not an input. */
public final class GuidanceMode {
    public static final String CONFIGURATION = "cmiGuidanceMode";
    public static final String NEOFORGE_DATA = "NeoForgeData";

    /** Persisted on the actual IR seeker; NATIVE is the conservative default. */
    public enum Configuration {
        NATIVE,
        MANAGED,
        INTERCEPTOR,
        INVALID;

        public boolean isManaged() {
            return this == MANAGED || this == INTERCEPTOR;
        }

        /** Invalid data is never silently converted into another mode. */
        public boolean ownsController() {
            return isManaged() || this == INVALID;
        }

        public Configuration next() {
            return switch (this) {
                case NATIVE -> MANAGED;
                case MANAGED -> INTERCEPTOR;
                case INTERCEPTOR -> NATIVE;
                case INVALID -> INVALID;
            };
        }
    }

    private GuidanceMode() {}

    /**
     * Resolve the setting from the actual seeker's data. The former mount boolean is deliberately
     * not consulted. A legacy true seeker flag remains an explicit interceptor opt-in; legacy false
     * and absence remain native, so old data cannot activate managed targeting during migration.
     */
    /** Read the direct value returned by BlockEntity.getPersistentData() or Entity.getPersistentData(). */
    public static Configuration fromPersistentData(CompoundTag seekerData) {
        if (seekerData == null) return Configuration.INVALID;
        if (seekerData.contains(CONFIGURATION)) {
            if (!seekerData.contains(CONFIGURATION, Tag.TAG_STRING) ||
                    (seekerData.contains(ManagedGuidanceData.INTERCEPTOR) &&
                            !seekerData.contains(ManagedGuidanceData.INTERCEPTOR, Tag.TAG_BYTE)))
                return Configuration.INVALID;
            Configuration configuration = switch (seekerData.getString(CONFIGURATION)) {
                case "NATIVE" -> Configuration.NATIVE;
                case "MANAGED" -> Configuration.MANAGED;
                case "INTERCEPTOR" -> Configuration.INTERCEPTOR;
                default -> Configuration.INVALID;
            };
            if (configuration == Configuration.INVALID) return configuration;
            if (seekerData.contains(ManagedGuidanceData.INTERCEPTOR, Tag.TAG_BYTE) &&
                    (configuration == Configuration.INTERCEPTOR) != seekerData.getBoolean(ManagedGuidanceData.INTERCEPTOR))
                return Configuration.INVALID;
            return configuration;
        }
        if (seekerData.contains(ManagedGuidanceData.INTERCEPTOR)) {
            if (!seekerData.contains(ManagedGuidanceData.INTERCEPTOR, Tag.TAG_BYTE)) return Configuration.INVALID;
            return seekerData.getBoolean(ManagedGuidanceData.INTERCEPTOR)
                    ? Configuration.INTERCEPTOR : Configuration.NATIVE;
        }
        return Configuration.NATIVE;
    }

    /**
     * Read a complete serialized BlockEntity tag such as StructureBlockInfo.nbt(). NeoForge stores
     * getPersistentData() in the nested NeoForgeData compound; sibling fields are deliberately ignored.
     * A null tag or missing NeoForgeData means no explicit CMI configuration and therefore native mode.
     */
    public static Configuration fromSerializedBlockEntity(CompoundTag serializedBlockEntity) {
        if (serializedBlockEntity == null) return Configuration.NATIVE;
        if (!serializedBlockEntity.contains(NEOFORGE_DATA)) return Configuration.NATIVE;
        if (!serializedBlockEntity.contains(NEOFORGE_DATA, Tag.TAG_COMPOUND)) return Configuration.INVALID;
        return fromPersistentData(serializedBlockEntity.getCompound(NEOFORGE_DATA));
    }

    /** Store only the declared modes, preserving all unrelated seeker data. */
    public static boolean storeConfiguration(CompoundTag seekerData, Configuration configuration) {
        if (seekerData == null || configuration == null || configuration == Configuration.INVALID) return false;
        seekerData.putString(CONFIGURATION, configuration.name());
        // Replace the old ambiguous boolean only after an explicit mode was selected.
        seekerData.remove(ManagedGuidanceData.INTERCEPTOR);
        return true;
    }

    public static boolean managed(boolean marker, boolean designated, boolean interceptor) {
        return marker || designated || interceptor;
    }

    /** Persist the opt-in before removing an obsolete designation or interceptor setting. */
    public static boolean latchOnLoss(boolean marker, boolean designated, boolean interceptor) {
        return managed(marker, designated, interceptor);
    }
}
