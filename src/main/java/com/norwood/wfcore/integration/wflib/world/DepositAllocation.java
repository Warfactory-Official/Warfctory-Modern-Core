package com.norwood.wfcore.integration.wflib.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.wf.wflib.world.api.AllocationExtension;
import com.wf.wflib.world.api.GoFmt;

import com.norwood.wfcore.common.deposit.DepositNode;
import com.norwood.wfcore.common.deposit.DepositRegion;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/** {@code deposit_nodes} / {@code deposit_regions} in resource allocation files. */
public final class DepositAllocation {

    /** Forced cluster; {@code size}/{@code yield} absent => rolled from the deposit type. */
    record NodeSpec(ResourceLocation type, int x, int z, Optional<Integer> size, Optional<Integer> yield) {

        static final Codec<NodeSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("type").forGetter(NodeSpec::type),
                Codec.INT.fieldOf("x").forGetter(NodeSpec::x),
                Codec.INT.fieldOf("z").forGetter(NodeSpec::z),
                Codec.INT.optionalFieldOf("size").forGetter(NodeSpec::size),
                Codec.INT.optionalFieldOf("yield").forGetter(NodeSpec::yield))
                .apply(i, NodeSpec::new));
    }

    /** Exactly {@code count} clusters spread over the rectangle. */
    record RegionSpec(ResourceLocation type, int minX, int minZ, int maxX, int maxZ, int count,
            Optional<Integer> minSize, Optional<Integer> maxSize, Optional<Integer> yield) {

        static final Codec<RegionSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("type").forGetter(RegionSpec::type),
                Codec.INT.fieldOf("min_x").forGetter(RegionSpec::minX),
                Codec.INT.fieldOf("min_z").forGetter(RegionSpec::minZ),
                Codec.INT.fieldOf("max_x").forGetter(RegionSpec::maxX),
                Codec.INT.fieldOf("max_z").forGetter(RegionSpec::maxZ),
                Codec.INT.fieldOf("count").forGetter(RegionSpec::count),
                Codec.INT.optionalFieldOf("min_size").forGetter(RegionSpec::minSize),
                Codec.INT.optionalFieldOf("max_size").forGetter(RegionSpec::maxSize),
                Codec.INT.optionalFieldOf("yield").forGetter(RegionSpec::yield))
                .apply(i, RegionSpec::new));
    }

    public static final AllocationExtension<DepositNode> NODES = new Extension<>("deposit_nodes", "[{type,x,z}]",
            0xFFFFD400, List.of("type", "x", "z"), NodeSpec.CODEC, NodeSpec::type, (spec, dim) -> {
                DepositNode.Builder node = DepositNode.builder(spec.type(), spec.x(), spec.z()).dimension(dim);
                spec.size().ifPresent(node::size);
                spec.yield().ifPresent(node::yield);
                return node.build();
            });

    public static final AllocationExtension<DepositRegion> REGIONS = new Extension<>("deposit_regions",
            "[{type,min_x,..,count}]", 0, List.of("type", "min_x", "min_z", "max_x", "max_z", "count"),
            RegionSpec.CODEC, RegionSpec::type, (spec, dim) -> {
                DepositRegion.Builder region = DepositRegion.builder(spec.type()).dimension(dim)
                        .from(spec.minX(), spec.minZ()).to(spec.maxX(), spec.maxZ()).count(spec.count());
                if (spec.minSize().isPresent() || spec.maxSize().isPresent()) {
                    region.size(spec.minSize().orElse(spec.maxSize().orElseThrow()),
                            spec.maxSize().orElse(spec.minSize().orElseThrow()));
                }
                spec.yield().ifPresent(region::yield);
                return region.build();
            });

    private DepositAllocation() {}

    private interface Build<S, T> {
        T build(S spec, String dimension);
    }

    private record Extension<S, T>(String key, String hint, int markerArgb, List<String> required, Codec<S> codec,
            Function<S, ResourceLocation> type, Build<S, T> build) implements AllocationExtension<T> {

        @Override
        public List<T> compile(String source, List<JsonElement> entries, ResourceKey<Level> dimension,
                RegistryAccess access, boolean strict) {
            List<T> out = new ArrayList<>();
            for (JsonElement e : entries) {
                S spec = codec.parse(JsonOps.INSTANCE, e)
                        .getOrThrow(m -> new IllegalStateException(source + ": " + key + ": " + m));
                String t = type.apply(spec).toString();
                if (!GtAllocationSystems.DEPOSIT.knows(access, t) && strict) {
                    throw new IllegalStateException(source + ": unknown " + GtAllocationSystems.DEPOSIT.id()
                            + " target " + t);
                }
                out.add(build.build(spec, dimension.location().toString()));
            }
            return out;
        }

        @Override
        public void validate(List<JsonObject> entries, @Nullable Map<String, ? extends Set<String>> catalog,
                Consumer<String> problems) {
            String what = key.equals("deposit_nodes") ? "deposit node" : "deposit region";
            for (int i = 0; i < entries.size(); i++) {
                for (String k : required) {
                    if (!entries.get(i).has(k)) {
                        problems.accept(String.format("%s %d: missing %s", what, i, GoFmt.q(k)));
                    }
                }
            }
            Set<String> deposits = catalog == null ? null : catalog.get(GtAllocationSystems.DEPOSIT.id());
            if (deposits != null && !deposits.isEmpty()) {
                for (JsonObject spec : entries) {
                    if (!deposits.contains(GoFmt.sprint(spec.get("type")))) {
                        problems.accept(String.format("deposit %s is not a known deposit type",
                                GoFmt.q(GoFmt.sprint(spec.get("type")))));
                    }
                }
            }
        }
    }
}
