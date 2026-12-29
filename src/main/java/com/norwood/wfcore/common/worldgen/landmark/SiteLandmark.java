package com.norwood.wfcore.common.worldgen.landmark;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.norwood.wfcore.WFCore;

import java.util.List;
import java.util.Optional;

/**
 * Surface tell of a resource site, {@code data/<ns>/wfcore/site_landmark/<id>.json}. Distances {@code e} are relative
 * to a patch: 0 centre, 1 ragged rim. Block names may hold <code>{material}</code> (default: the deposit's prospector
 * material) and <code>{name}</code> (target path without {@code _deposit}); a repeated name weighs more.
 *
 * @param perCell chunks of one allocation cell that get the look (bedrock fluids: 64 chunks a cell)
 */
public record SiteLandmark(List<String> targets, Optional<String> material, int perCell, Patches patches,
                           List<Ring> rings, Optional<Cracks> cracks, Optional<Pool> pool, Optional<Rocks> rocks,
                           Optional<DeadTrees> deadTrees, Optional<Vents> vents) {

    public static final ResourceKey<Registry<SiteLandmark>> KEY =
            ResourceKey.createRegistryKey(WFCore.id("site_landmark"));

    public record Range(double min, double max) {

        static final Codec<Range> CODEC = Codec.DOUBLE.listOf(2, 2)
                .xmap(l -> new Range(l.get(0), l.get(1)), r -> List.of(r.min, r.max));

        double roll(RandomSource random) {
            return min + (max - min) * random.nextDouble();
        }

        int count(RandomSource random) {
            return (int) min + random.nextInt((int) max - (int) min + 1);
        }
    }

    /** First patch on the site, the rest within {@code spread} blocks. */
    public record Patches(Range count, Range radius, double spread) {

        static final Codec<Patches> CODEC = RecordCodecBuilder.create(i -> i.group(
                Range.CODEC.fieldOf("count").forGetter(Patches::count),
                Range.CODEC.fieldOf("radius").forGetter(Patches::radius),
                Codec.DOUBLE.optionalFieldOf("spread", 0.0).forGetter(Patches::spread)).apply(i, Patches::new));
    }

    /** Columns with {@code e <= to} not taken by an earlier ring. */
    public record Ring(double to, double chance, int sink, List<String> ground, List<String> plants,
                       double plantChance) {

        static final Codec<Ring> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("to").forGetter(Ring::to),
                Codec.DOUBLE.optionalFieldOf("chance", 1.0).forGetter(Ring::chance),
                Codec.INT.optionalFieldOf("sink", 0).forGetter(Ring::sink),
                Codec.STRING.listOf(1, 64).fieldOf("ground").forGetter(Ring::ground),
                Codec.STRING.listOf().optionalFieldOf("plants", List.of()).forGetter(Ring::plants),
                Codec.DOUBLE.optionalFieldOf("plant_chance", 0.0).forGetter(Ring::plantChance)).apply(i, Ring::new));
    }

    /** Polygon joints, {@code size} blocks a plate. */
    public record Cracks(double to, int size, String block) {

        static final Codec<Cracks> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("to").forGetter(Cracks::to),
                Codec.INT.fieldOf("size").forGetter(Cracks::size),
                Codec.STRING.fieldOf("block").forGetter(Cracks::block)).apply(i, Cracks::new));
    }

    /** Level liquid in each patch up to {@code to}; a patch too steep or open to one side stays dry. */
    public record Pool(double to, String liquid, String bed) {

        static final Codec<Pool> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("to").forGetter(Pool::to),
                Codec.STRING.fieldOf("liquid").forGetter(Pool::liquid),
                Codec.STRING.fieldOf("bed").forGetter(Pool::bed)).apply(i, Pool::new));
    }

    public record Rocks(Range count, Range radius, List<String> blocks) {

        static final Codec<Rocks> CODEC = RecordCodecBuilder.create(i -> i.group(
                Range.CODEC.fieldOf("count").forGetter(Rocks::count),
                Range.CODEC.fieldOf("radius").forGetter(Rocks::radius),
                Codec.STRING.listOf(1, 64).fieldOf("blocks").forGetter(Rocks::blocks)).apply(i, Rocks::new));
    }

    public record DeadTrees(Range count, String log) {

        static final Codec<DeadTrees> CODEC = RecordCodecBuilder.create(i -> i.group(
                Range.CODEC.fieldOf("count").forGetter(DeadTrees::count),
                Codec.STRING.fieldOf("log").forGetter(DeadTrees::log)).apply(i, DeadTrees::new));
    }

    /** One per patch, the first {@code burning} on a mound and alight. */
    public record Vents(int burning, List<String> mound) {

        static final Codec<Vents> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("burning").forGetter(Vents::burning),
                Codec.STRING.listOf(1, 64).fieldOf("mound").forGetter(Vents::mound)).apply(i, Vents::new));
    }

    public static final Codec<SiteLandmark> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf(1, 256).fieldOf("targets").forGetter(SiteLandmark::targets),
            Codec.STRING.optionalFieldOf("material").forGetter(SiteLandmark::material),
            Codec.INT.optionalFieldOf("per_cell", 1).forGetter(SiteLandmark::perCell),
            Patches.CODEC.fieldOf("patches").forGetter(SiteLandmark::patches),
            Ring.CODEC.listOf().fieldOf("rings").forGetter(SiteLandmark::rings),
            Cracks.CODEC.optionalFieldOf("cracks").forGetter(SiteLandmark::cracks),
            Pool.CODEC.optionalFieldOf("pool").forGetter(SiteLandmark::pool),
            Rocks.CODEC.optionalFieldOf("rocks").forGetter(SiteLandmark::rocks),
            DeadTrees.CODEC.optionalFieldOf("dead_trees").forGetter(SiteLandmark::deadTrees),
            Vents.CODEC.optionalFieldOf("vents").forGetter(SiteLandmark::vents)).apply(i, SiteLandmark::new));
}
