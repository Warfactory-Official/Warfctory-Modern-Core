package com.norwood.wfcore.integration.wflib.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.gregtechceu.gtceu.api.data.worldgen.bedrockfluid.BedrockFluidVeinSavedData;
import com.gregtechceu.gtceu.api.data.worldgen.bedrockore.BedrockOreVeinSavedData;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.wf.wflib.world.api.AllocationSystem;

import com.norwood.wfcore.common.deposit.WFDeposits;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** GT ore veins, bedrock fluids/ores and wfcore deposits as allocation systems. */
public final class GtAllocationSystems {

    /** Ore vein pick per grid cell and layer; target = {@code gtceu:ore_vein} key. */
    public static final AllocationSystem ORE_VEIN = new AllocationSystem() {
        @Override
        public String id() {
            return "gtceu:ore_vein";
        }

        @Override
        public String alias() {
            return "ore_vein";
        }

        @Override
        public int grid() {
            return 3;
        }

        @Override
        public int liveGrid() {
            return ConfigHolder.INSTANCE.worldgen.oreVeins.oreVeinGridSize;
        }

        @Override
        public boolean knows(RegistryAccess access, String target) {
            ResourceLocation id = ResourceLocation.tryParse(target);
            return id != null && access.registryOrThrow(GTRegistries.Keys.ORE_VEIN).containsKey(id);
        }

        @Override
        public JsonArray catalog(RegistryAccess access, @Nullable MinecraftServer server) {
            return AllocationSystem.registry(access.registryOrThrow(GTRegistries.Keys.ORE_VEIN), d -> {
                JsonObject o = AllocationSystem.entry(null, d.weight(), d.dimensionFilter().stream()
                        .map(k -> k.location().toString()).toList());
                o.addProperty("layer", d.layer().getSerializedName());
                return o;
            });
        }
    };

    /** Bedrock fluid pick per vein cell; target = {@code gtceu:bedrock_fluid} key. */
    public static final AllocationSystem BEDROCK_FLUID = new AllocationSystem() {
        @Override
        public String id() {
            return "gtceu:bedrock_fluid";
        }

        @Override
        public String alias() {
            return "bedrock_fluid";
        }

        @Override
        public int grid() {
            return 8;
        }

        @Override
        public int liveGrid() {
            return BedrockFluidVeinSavedData.VEIN_CHUNK_SIZE;
        }

        @Override
        public boolean sampleCentre() {
            return true;
        }

        @Override
        public boolean knows(RegistryAccess access, String target) {
            ResourceLocation id = ResourceLocation.tryParse(target);
            return id != null && access.registryOrThrow(GTRegistries.Keys.BEDROCK_FLUID).containsKey(id);
        }

        @Override
        public JsonArray catalog(RegistryAccess access, @Nullable MinecraftServer server) {
            return AllocationSystem.registry(access.registryOrThrow(GTRegistries.Keys.BEDROCK_FLUID),
                    d -> AllocationSystem.entry(null, d.getWeight(), d.getDimensionFilter().stream()
                            .map(k -> k.location().toString()).toList()));
        }

        @Override
        public String rolled(ServerLevel level, int chunkX, int chunkZ) {
            return key(BedrockFluidVeinSavedData.getOrCreate(level).getFluidVeinWorldEntry(chunkX, chunkZ)
                    .getDefinition());
        }
    };

    /** Bedrock ore pick per vein origin cell; target = {@code gtceu:bedrock_ore} key. */
    public static final AllocationSystem BEDROCK_ORE = new AllocationSystem() {
        @Override
        public String id() {
            return "gtceu:bedrock_ore";
        }

        @Override
        public String alias() {
            return "bedrock_ore";
        }

        @Override
        public int grid() {
            return 16;
        }

        @Override
        public int liveGrid() {
            return ConfigHolder.INSTANCE.worldgen.oreVeins.bedrockOreDistance;
        }

        @Override
        public boolean knows(RegistryAccess access, String target) {
            ResourceLocation id = ResourceLocation.tryParse(target);
            return id != null && access.registryOrThrow(GTRegistries.Keys.BEDROCK_ORE).containsKey(id);
        }

        @Override
        public JsonArray catalog(RegistryAccess access, @Nullable MinecraftServer server) {
            return AllocationSystem.registry(access.registryOrThrow(GTRegistries.Keys.BEDROCK_ORE),
                    d -> AllocationSystem.entry(null, d.weight(), d.dimensionFilter().stream()
                            .map(k -> k.location().toString()).toList()));
        }

        @Override
        public String rolled(ServerLevel level, int chunkX, int chunkZ) {
            return key(BedrockOreVeinSavedData.getOrCreate(level).getOreVeinWorldEntry(chunkX, chunkZ)
                    .getDefinition());
        }
    };

    /** Ambient deposit scatter; target = deposit type id. */
    public static final AllocationSystem DEPOSIT = new AllocationSystem() {
        @Override
        public String id() {
            return "wfcore:deposit";
        }

        @Override
        public String alias() {
            return "deposit";
        }

        @Override
        public boolean knows(RegistryAccess access, String target) {
            ResourceLocation id = ResourceLocation.tryParse(target);
            return id != null && WFDeposits.get(id) != null;
        }

        @Override
        public JsonArray catalog(RegistryAccess access, @Nullable MinecraftServer server) {
            JsonArray out = new JsonArray();
            WFDeposits.all().forEach(t -> out.add(AllocationSystem.entry(t.id(), t.weight(),
                    t.dimensions().stream().map(ResourceLocation::toString).toList())));
            return out;
        }
    };

    private GtAllocationSystems() {}

    private static String key(@Nullable Holder<?> holder) {
        return holder == null ? "none" : holder.unwrapKey().map(k -> k.location().toString()).orElse("?");
    }
}
