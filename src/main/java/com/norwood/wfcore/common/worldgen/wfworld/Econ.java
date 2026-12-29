package com.norwood.wfcore.common.worldgen.wfworld;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import com.wf.wflib.world.api.Dj;
import com.wf.wflib.world.api.GoFmt;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Go econ.go: GT economy demand -> resource allocation candidates. Input = derived snapshot (ages, demand, veins,
 * yields) of gt-economy, {@code assets/wfcore/wfworld/econ.json}. Go sums over map order => not bit-stable there
 * either; maps sorted here.
 */
public final class Econ {

    private static final String OVERWORLD = "minecraft:overworld";
    private static final Set<String> NO_ORE_SRC = Set.of("world", "direct", "free");

    final List<String> ages = new ArrayList<>();
    /** age -> material -> demand. */
    final Map<String, TreeMap<String, Double>> demand = new TreeMap<>();
    /** age -> material -> yield src. */
    final Map<String, Map<String, String>> yieldSrc = new TreeMap<>();
    /** age -> vein -> material -> units per vein ore block. */
    final Map<String, TreeMap<String, TreeMap<String, Double>>> yields = new TreeMap<>();
    /** age -> material -> demand, ore-sourced only. */
    final Map<String, TreeMap<String, Double>> oreDemand = new TreeMap<>();
    public final JsonObject defaultParams;

    public Econ(JsonObject snap) {
        snap.getAsJsonArray("ages").forEach(a -> ages.add(a.getAsString()));
        JsonObject dem = snap.getAsJsonObject("demand");
        for (String age : dem.keySet()) {
            JsonObject d = dem.getAsJsonObject(age);
            TreeMap<String, Double> m = new TreeMap<>();
            if (d.get("demand") instanceof JsonObject o) {
                o.entrySet().forEach(e -> m.put(e.getKey(), e.getValue().getAsDouble()));
            }
            demand.put(age, m);
            Map<String, String> src = new TreeMap<>();
            if (d.get("yield") instanceof JsonObject o) {
                o.entrySet().forEach(e -> src.put(e.getKey(), e.getValue().getAsJsonObject().get("src")
                        .getAsString()));
            }
            yieldSrc.put(age, src);
        }
        JsonObject y = snap.getAsJsonObject("yields");
        for (String age : y.keySet()) {
            TreeMap<String, TreeMap<String, Double>> per = new TreeMap<>();
            for (var v : y.getAsJsonObject(age).entrySet()) {
                TreeMap<String, Double> mats = new TreeMap<>();
                v.getValue().getAsJsonObject().entrySet().forEach(e -> mats.put(e.getKey(), e.getValue()
                        .getAsDouble()));
                per.put(v.getKey(), mats);
            }
            yields.put(age, per);
        }
        defaultParams = snap.getAsJsonObject("params");
        for (String a : ages) {
            oreDemand.put(a, oreDemand(a));
        }
    }

    private TreeMap<String, TreeMap<String, Double>> y(String age) {
        return yields.getOrDefault(age, new TreeMap<>());
    }

    private TreeMap<String, Double> oreDemand(String age) {
        TreeMap<String, Double> out = new TreeMap<>();
        Map<String, String> src = yieldSrc.getOrDefault(age, Map.of());
        for (var e : demand.getOrDefault(age, new TreeMap<>()).entrySet()) {
            String mat = e.getKey();
            if (e.getValue() <= 0) {
                continue;
            }
            String s = src.get(mat);
            if (s != null && NO_ORE_SRC.contains(s)) {
                continue;
            }
            boolean found = y(age).values().stream().anyMatch(v -> v.containsKey(mat));
            if (found) {
                out.put(mat, e.getValue());
            }
        }
        return out;
    }

    private double share(String age, String mat) {
        var d = oreDemand.getOrDefault(age, new TreeMap<>());
        if (d.isEmpty()) {
            return 0;
        }
        double tot = 0;
        for (double x : d.values()) {
            tot += x;
        }
        return tot == 0 ? 0 : d.getOrDefault(mat, 0.0) / tot;
    }

    private String materialTier(String mat, double theta) {
        for (String a : ages) {
            if (share(a, mat) >= theta) {
                return a;
            }
        }
        return "";
    }

    private static double at(Map<String, TreeMap<String, Double>> y, String v, String mat) {
        var m = y.get(v);
        return m == null ? 0 : m.getOrDefault(mat, 0.0);
    }

    /** Materials vein v is a real source of at age: yield >= rho * best vein's. */
    private List<String> served(String age, String v, double rho) {
        var y = y(age);
        List<String> out = new ArrayList<>();
        for (String mat : oreDemand.getOrDefault(age, new TreeMap<>()).keySet()) {
            double mine = at(y, v, mat);
            if (mine <= 0) {
                continue;
            }
            double best = 0;
            for (var yv : y.values()) {
                best = Math.max(best, yv.getOrDefault(mat, 0.0));
            }
            if (mine >= rho * best) {
                out.add(mat);
            }
        }
        out.sort(null);
        return out;
    }

    private List<String> servedUnion(String v, double rho) {
        TreeSet<String> set = new TreeSet<>();
        for (String a : ages) {
            set.addAll(served(a, v, rho));
        }
        return new ArrayList<>(set);
    }

    /** First age its served materials reach theta of demand, or it is the best `pool` source of one. */
    private String veinTier(String v, double theta, double rho, List<String> pool) {
        for (String a : ages) {
            var y = y(a);
            List<String> sv = served(a, v, rho);
            double sum = 0;
            for (String mat : sv) {
                sum += share(a, mat);
            }
            if (sum >= theta) {
                return a;
            }
            for (String mat : sv) {
                double best = 0;
                for (String u : pool) {
                    best = Math.max(best, at(y, u, mat));
                }
                if (at(y, v, mat) >= best) {
                    return a;
                }
            }
        }
        return "";
    }

    record VeinClass(String tier, double scatter, double weight, List<String> serves) {}

    private Map<String, VeinClass> classify(JsonObject p, TreeMap<String, Double> overworld) {
        double theta = num(p.get("theta"), 0), rho = num(p.get("rho"), 0);
        JsonObject scatterP = obj(p.get("scatter"));
        TreeMap<String, VeinClass> out = new TreeMap<>();
        List<String> pool = new ArrayList<>(overworld.keySet());
        for (String v : overworld.keySet()) {
            String tier = veinTier(v, theta, rho, pool);
            double sc = tier.isEmpty() ? 1.0 : num(scatterP.get(tier), 0);
            out.put(v, new VeinClass(tier, sc, num(p.get("unused_weight"), 0), servedUnion(v, rho)));
        }
        // pressure: sum over scatter-era ages of demand / overworld capacity, per material the vein serves
        TreeMap<String, Double> pressure = new TreeMap<>();
        for (String v : overworld.keySet()) {
            VeinClass c = out.get(v);
            if (c.tier.isEmpty()) {
                continue;
            }
            double pr = 0;
            for (String a : ages) {
                double sc = num(scatterP.get(a), 0);
                if (sc <= 0 && c.scatter > 0) {
                    continue;
                }
                var y = y(a);
                for (String mat : served(a, v, rho)) {
                    double cap = 0;
                    for (var u : overworld.entrySet()) {
                        cap += u.getValue() * at(y, u.getKey(), mat);
                    }
                    if (cap > 0) {
                        pr += oreDemand.get(a).getOrDefault(mat, 0.0) / cap;
                    }
                }
            }
            pressure.put(v, pr);
        }
        List<Double> used = new ArrayList<>();
        pressure.values().forEach(x -> {
            if (x > 0) {
                used.add(x);
            }
        });
        used.sort(null);
        double mid = used.isEmpty() ? 1.0 : used.get(used.size() / 2);
        JsonArray wc = arr(p.get("weight_clamp"));
        double lo = num(getAt(wc, 0), 0), hi = num(getAt(wc, 1), 1);
        double alpha = num(p.get("alpha"), 1);
        for (var e : pressure.entrySet()) {
            VeinClass c = out.get(e.getKey());
            double w;
            if (e.getValue() > 0) {
                double r = e.getValue() / mid;
                w = Math.min(Math.max(alpha == 0.5 ? Math.sqrt(r) : Math.pow(r, alpha), lo), hi);
            } else {
                w = num(p.get("unused_weight"), 0);
            }
            out.put(e.getKey(), new VeinClass(c.tier, c.scatter, w, c.serves));
        }
        return out;
    }

    record GroupClass(String tier, double demand, double share) {}

    private Map<String, GroupClass> group(JsonObject p, TreeMap<String, List<String>> mapping,
            Function<String, List<String>> window) {
        double theta = num(p.get("theta"), 0);
        TreeMap<String, GroupClass> out = new TreeMap<>();
        for (var e : mapping.entrySet()) {
            String tier = "";
            int best = ages.size();
            for (String mat : e.getValue()) {
                String t = materialTier(mat, theta);
                int idx = ages.indexOf(t);
                if (!t.isEmpty() && idx >= 0 && idx < best) {
                    best = idx;
                    tier = t;
                }
            }
            double d = 0;
            for (String a : window.apply(tier)) {
                var ad = demand.getOrDefault(a, new TreeMap<>());
                for (String mat : e.getValue()) {
                    d += ad.getOrDefault(mat, 0.0);
                }
            }
            out.put(e.getKey(), new GroupClass(tier, d, 0));
        }
        double tot = 0;
        for (GroupClass g : out.values()) {
            tot += g.demand;
        }
        if (tot == 0) {
            tot = 1;
        }
        double minShare = num(p.get("min_share"), 0);
        JsonObject floors = obj(p.get("share_floor"));
        double s = 0;
        for (var e : out.entrySet()) {
            GroupClass g = e.getValue();
            double sh = Math.max(g.demand / tot, num(floors.get(e.getKey()), minShare));
            e.setValue(new GroupClass(g.tier, g.demand, sh));
            s += sh;
        }
        if (s == 0) {
            s = 1;
        }
        for (var e : out.entrySet()) {
            GroupClass g = e.getValue();
            e.setValue(new GroupClass(g.tier, g.demand, g.share / s));
        }
        return out;
    }

    // ---------- zones + rules ----------

    private static JsonObject zones(JsonObject p, String suf) {
        JsonObject z = new JsonObject();
        obj(p.get("base_zones")).entrySet().forEach(e -> z.add(e.getKey(), e.getValue().deepCopy()));
        JsonObject districts = obj(p.get("districts"));
        double dSize = num(districts.get("size"), 0), dJitter = num(districts.get("jitter"), 1);
        double dFalloff = num(districts.get("falloff"), 0);
        String dSeed = str(districts.get("seed"));
        JsonObject spots = obj(p.get("spots"));
        for (String f : List.of("low", "high")) {
            JsonArray rng = arr(districts.get(f));
            z.add("district_" + f, Dj.obj("type", "cells", "size", dSize, "jitter", dJitter, "seed", dSeed + suf,
                    "min", num(getAt(rng, 0), 0), "max", num(getAt(rng, 1), 1), "falloff", dFalloff));
            JsonObject sp = obj(spots.get(f));
            double spSize = num(sp.get("size"), 0), spJitter = num(sp.get("jitter"), 1);
            double spShare = num(sp.get("share"), 0), spFalloff = num(sp.get("falloff"), 0);
            String spSeed = "wf2_spot_" + f + suf;
            z.add("spot_" + f, Dj.obj("type", "cells", "size", spSize, "jitter", spJitter, "seed", spSeed, "min", 0,
                    "max", spShare, "falloff", spFalloff));
            z.add("spot_" + f + "_value", Dj.obj("type", "cells", "size", spSize, "jitter", spJitter, "seed", spSeed));
            z.add("pick_" + f, Dj.obj("type", "remap", "zone", "spot_" + f + "_value", "low", 0, "high", spShare));
            JsonArray parts = new JsonArray();
            parts.add("district_" + f);
            parts.add("spot_" + f);
            parts.add("inland");
            z.add("hot_" + f, Dj.obj("type", "multiply", "zones", parts));
        }
        JsonObject cc = obj(p.get("claim_clumps"));
        JsonObject cells = Dj.obj("type", "cells", "size", num(cc.get("size"), 0), "jitter", num(cc.get("jitter"), 1),
                "seed", "wf2_claim" + suf);
        z.add("claim_value", cells);
        JsonObject clumps = cells.deepCopy();
        clumps.addProperty("min", 0);
        clumps.addProperty("max", num(cc.get("share"), 0));
        clumps.addProperty("falloff", num(cc.get("falloff"), 0));
        z.add("claim_cells", clumps);
        z.add("claim_core", Dj.obj("type", "remap", "zone", "claim_cells", "low", 0.5, "high", 0.51));
        z.add("claim_select", Dj.obj("type", "remap", "zone", "claim_value", "low", 0, "high",
                num(cc.get("share"), 0)));
        z.add("claim_shape", claimWarp(cc, "claim_core", suf));
        z.add("pick_claim", claimWarp(cc, "claim_select", suf));
        z.add("claim_district", Dj.obj("type", "remap", "zone", "district_low", "low", 0.5, "high", 0.51));
        z.add("claim_clumps", Dj.obj("type", "multiply", "zones",
                strs(List.of("claim_district", "claim_shape", "inland"))));
        JsonArray sub = new JsonArray();
        sub.add("hot_low");
        z.add("scatter_area", Dj.obj("type", "subtract", "zone", "inland", "subtract", sub));
        z.add("yield", Dj.obj("type", "noise", "noise", p.get("yield_noise") == null ? JsonNull.INSTANCE :
                p.get("yield_noise").deepCopy(), "seed", "wf2_yield" + suf));
        return z;
    }

    private static JsonObject claimWarp(JsonObject cc, String zone, String suf) {
        return Dj.obj("type", "warp", "zone", zone, "noise", obj(cc.get("noise")).deepCopy(), "amplitude",
                num(cc.get("warp"), 0), "seed", "wf2_claim_warp" + suf);
    }

    private static double smoothT(double t) {
        return t * t * (3 - 2 * t);
    }

    /** Shares whose cumulative edges are smooth(Q), matching a `remap` select zone. */
    private static double[] selectShares(List<String> keys, Map<String, Double> weights) {
        double tot = 0;
        for (String k : keys) {
            tot += weights.get(k);
        }
        if (tot == 0) {
            tot = 1;
        }
        double[] out = new double[keys.size()];
        double acc = 0, prev = 0;
        for (int i = 0; i < keys.size(); i++) {
            acc += weights.get(keys.get(i)) / tot;
            double edge = smoothT(Math.min(acc, 1));
            out[i] = edge - prev;
            prev = edge;
        }
        return out;
    }

    private static JsonArray mix(TreeMap<String, Double> weights) {
        List<String> keys = new ArrayList<>(weights.keySet());
        double[] shares = selectShares(keys, weights);
        JsonArray out = new JsonArray();
        for (int i = 0; i < keys.size(); i++) {
            out.add(Dj.obj("target", keys.get(i), "share", round(shares[i], 6)));
        }
        return out;
    }

    private static JsonObject poorLayer(double[] loHi, double weight) {
        return Dj.obj("zone", "yield", "weight", weight, "richness", loHi.length > 1 ? loHi[1] : 1.0);
    }

    private static JsonArray list(JsonElement... items) {
        JsonArray a = new JsonArray();
        for (JsonElement e : items) {
            a.add(e);
        }
        return a;
    }

    private static JsonArray strs(List<String> v) {
        JsonArray a = new JsonArray();
        v.forEach(a::add);
        return a;
    }

    private static JsonObject layer(String zone, double weight) {
        return Dj.obj("zone", zone, "weight", weight);
    }

    private static double[] floats(JsonArray a, double[] def) {
        if (a == null || a.size() < 2) {
            return def;
        }
        double[] out = new double[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = num(a.get(i), 0);
        }
        return out;
    }

    private static JsonArray rules(JsonObject p, Map<String, VeinClass> veins, Map<String, GroupClass> claims,
            Map<String, GroupClass> deposits, JsonObject catalog) {
        JsonArray r = new JsonArray();
        JsonObject ov = obj(p.get("ore_vein"));
        double ovKeep = num(ov.get("keep"), 0);
        double[] ovPoor = floats(arr(ov.get("poor")), new double[] { 0.5, 1 });
        double ovHotDom = num(ov.get("hot_dominant"), 0), ovHotRich = num(ov.get("hot_richness"), 1);
        double ovHotBoost = num(ov.get("hot_high_boost"), 1);
        TreeMap<String, Double> low = new TreeMap<>();
        veins.forEach((v, c) -> {
            if (c.scatter > 0) {
                low.put(v, c.weight * c.scatter);
            }
        });
        JsonObject a = Dj.obj("name", "ore hotspot dominant vein", "system", "ore_vein", "mode", "assign", "base", 0,
                "richness", ovHotRich, "select", "pick_low", "mix", mix(low), "layers", list(layer("hot_low",
                        ovHotDom)));
        r.add(a);
        r.add(Dj.obj("name", "ore scatter thinning", "system", "ore_vein", "mode", "assign", "targets",
                strs(List.of("")), "base", round(1 - ovKeep, 6), "layers", list(layer("hot_low", 0))));
        r.add(Dj.obj("name", "ore inland only", "system", "ore_vein", "targets", strs(List.of("*")), "base", 0,
                "layers", list(layer("inland", 1))));
        for (String v : new TreeSet<>(veins.keySet())) {
            VeinClass c = veins.get(v);
            double w = round(c.weight, 4);
            String shortName = v.contains(":") ? v.substring(v.indexOf(':') + 1) : v;
            String tierLabel = c.tier.isEmpty() ? "unused" : c.tier;
            if (c.scatter > 0) {
                double ws = round(c.weight * c.scatter, 4);
                JsonObject hot = layer("hot_low", w);
                hot.addProperty("richness", ovHotRich);
                r.add(Dj.obj("name", "ore " + shortName + " (" + tierLabel + ")", "system", "ore_vein", "targets",
                        strs(List.of(v)), "base", ws, "richness", ovPoor[0], "layers", list(poorLayer(ovPoor, ws),
                                hot)));
            } else {
                JsonObject hot = layer("hot_high", round(w * ovHotBoost, 4));
                hot.addProperty("richness", ovHotRich);
                r.add(Dj.obj("name", "ore " + shortName + " (" + tierLabel + ", hotspot only)", "system", "ore_vein",
                        "targets", strs(List.of(v)), "base", 0, "layers", list(hot)));
            }
        }
        new TreeMap<>(obj(p.get("hot_veins")).asMap()).forEach((v, w) -> {
            for (JsonElement e : arr(catalog.get("gtceu:ore_vein"))) {
                if (e.getAsJsonObject().get("id").getAsString().equals(v)) {
                    r.add(Dj.obj("name", "ore " + v.substring(v.indexOf(':') + 1) + " (hot climate)", "system",
                            "ore_vein", "targets", strs(List.of(v)), "base", 0, "layers",
                            list(layer("hot_climate", num(w, 0)))));
                }
            }
        });

        TreeMap<String, Double> claimShares = new TreeMap<>();
        claims.forEach((k, g) -> claimShares.put(k, g.share));
        r.add(Dj.obj("name", "claim vein clumps", "system", "warforge", "mode", "assign", "base", 0,
                "select", "pick_claim", "mix", mix(claimShares), "layers", list(layer("claim_clumps", 1))));
        r.add(Dj.obj("name", "stock claim veins off", "system", "warforge", "targets", strs(List.of("*")), "base",
                0));
        for (var quota : List.of(Map.entry("uranium", "rich uranium"), Map.entry("lithium", "lithium"))) {
            JsonObject q = obj(p.get(quota.getKey()));
            String target = str(q.get("target"));
            for (JsonElement e : arr(catalog.get("wfcore:deposit"))) {
                if (e.getAsJsonObject().get("id").getAsString().equals(target)) {
                    r.add(Dj.obj("name", quota.getValue(), "system", "deposit", "mode", "assign", "base", 0, "known",
                            num(p.get("known"), 0), "count", num(q.get("count"), 0), "spacing",
                            num(q.get("spacing"), 0), "targets", strs(List.of(target)), "layers",
                            list(layer("inland", 1))));
                }
            }
        }
        JsonObject sites = obj(p.get("sites"));
        for (var site : new TreeMap<>(obj(sites.get("types")).asMap()).entrySet()) {
            String target = site.getKey();
            JsonArray row = site.getValue().getAsJsonArray();
            for (JsonElement e : arr(catalog.get("wfcore:deposit"))) {
                if (e.getAsJsonObject().get("id").getAsString().equals(target)) {
                    r.add(Dj.obj("name", target.substring(target.indexOf(':') + 1) + " sites", "system", "deposit",
                            "mode", "assign", "base", 0, "known", num(p.get("known"), 0), "count",
                            row.get(0).getAsDouble(), "spacing", num(sites.get("spacing"), 0), "richness",
                            row.get(1).getAsDouble(), "targets", strs(List.of(target)), "layers",
                            list(layer("inland", 1))));
                }
            }
        }
        JsonObject dp = obj(p.get("deposit"));
        double[] dpPoor = floats(arr(dp.get("poor")), new double[] { 0.5, 1 });
        JsonObject scatterP = obj(p.get("scatter"));
        TreeMap<String, Double> sc = new TreeMap<>();
        deposits.forEach((k, g) -> {
            double s = g.share * num(scatterP.get(g.tier), 0);
            if (s > 0) {
                sc.put(k, s);
            }
        });
        if (!sc.isEmpty()) {
            r.add(Dj.obj("name", "EV deposits scattered", "system", "deposit", "mode", "assign", "base", 0,
                    "richness", dpPoor[0], "mix", mix(sc), "layers", list(poorLayer(dpPoor, 0), layer("scatter_area",
                            num(dp.get("scatter"), 0)))));
        }
        r.add(Dj.obj("name", "stock deposits off", "system", "deposit", "targets", strs(List.of("*")), "base", 0));
        JsonObject oil = obj(p.get("oil")), gas = obj(p.get("gas")), salt = obj(p.get("salt_water"));
        TreeMap<String, JsonObject> known = new TreeMap<>();
        if (catalog.get("gtceu:bedrock_fluid") instanceof JsonArray fl) {
            fl.forEach(e -> known.put(e.getAsJsonObject().get("id").getAsString(), e.getAsJsonObject()));
        }
        TreeMap<String, Double> types = new TreeMap<>();
        for (JsonElement t : arr(oil.get("types"))) {
            JsonObject e = known.get(t.getAsString());
            if (e != null) {
                types.put(t.getAsString(), num(e.get("weight"), 1));
            }
        }
        double[] oilPoor = floats(arr(oil.get("poor")), new double[] { 0.4, 0.9 });
        double[] gasPoor = floats(arr(gas.get("poor")), new double[] { 0.5, 1 });
        String gasTarget = str(gas.get("target"));
        JsonObject fields = obj(p.get("fields"));
        for (var field : new TreeMap<>(obj(fields.get("types")).asMap()).entrySet()) {
            String target = field.getKey();
            if (known.containsKey(target)) {
                String name = target.substring(target.indexOf(':') + 1).replaceFirst("_deposit$", "");
                r.add(Dj.obj("name", name + " fields", "system", "bedrock_fluid", "mode", "assign", "base", 0, "known",
                        num(p.get("known"), 0), "count", field.getValue().getAsDouble(), "spacing",
                        num(fields.get("spacing"), 0), "richness", num(fields.get("richness"), 1), "targets",
                        strs(List.of(target)), "layers", list(layer("inland", 1))));
            }
        }
        r.add(Dj.obj("name", "oil scattered", "system", "bedrock_fluid", "mode", "assign", "base", 0, "richness",
                oilPoor[0], "mix", mix(types), "layers", list(poorLayer(oilPoor, 0), layer("scatter_area",
                        num(oil.get("scatter"), 0)))));
        r.add(Dj.obj("name", "gas scattered", "system", "bedrock_fluid", "mode", "assign", "base", 0, "richness",
                gasPoor[0], "targets", strs(List.of(gasTarget)), "layers", list(poorLayer(gasPoor, 0),
                        layer("scatter_area", num(gas.get("scatter"), 0)))));
        r.add(Dj.obj("name", "salt water fields", "system", "bedrock_fluid", "mode", "assign", "base", 0, "known",
                num(p.get("known"), 0), "count", num(salt.get("count"), 0), "spacing", num(salt.get("spacing"), 0),
                "targets", strs(List.of(str(salt.get("target")))), "layers", list(layer("open_sea", 1))));
        List<String> stockOff = new ArrayList<>();
        known.forEach((id, e) -> {
            if (dimsHas(e, OVERWORLD)) {
                stockOff.add(id);
            }
        });
        r.add(Dj.obj("name", "stock bedrock fluids off", "system", "bedrock_fluid", "base", 0, "targets",
                strs(stockOff)));
        return r;
    }

    public record Attempt(String seed, JsonObject resources) {}

    public record Result(List<Attempt> attempts, String report) {}

    /** One classification (seed-independent), one candidate per seed suffix (zone noise/cell seeds vary). */
    public Result generate(JsonObject p, JsonObject catalog, List<String> seeds) {
        TreeMap<String, Double> overworldShort = new TreeMap<>();
        if (catalog.get("gtceu:ore_vein") instanceof JsonArray veins) {
            for (JsonElement el : veins) {
                JsonObject e = el.getAsJsonObject();
                if (!dimsHas(e, OVERWORLD)) {
                    continue;
                }
                String id = e.get("id").getAsString();
                if (obj(p.get("hot_veins")).has(id)) {
                    continue;
                }
                overworldShort.put(id.contains(":") ? id.substring(id.indexOf(':') + 1) : id, num(e.get("weight"), 0));
            }
        }
        if (overworldShort.isEmpty()) {
            throw new IllegalArgumentException("no gtceu:ore_vein overworld entries in the resource catalog");
        }
        TreeMap<String, VeinClass> veins = new TreeMap<>();
        classify(p, overworldShort).forEach((v, c) -> veins.put("gtceu:" + v, c));
        obj(p.get("weight_floor")).entrySet().forEach(e -> {
            VeinClass c = veins.get(e.getKey());
            double w = num(e.getValue(), 0);
            if (c != null && c.weight < w) {
                veins.put(e.getKey(), new VeinClass(c.tier, c.scatter, w, c.serves));
            }
        });
        obj(p.get("vein_override")).entrySet().forEach(e -> {
            VeinClass c = veins.get(e.getKey());
            if (c != null) {
                JsonObject o = e.getValue().getAsJsonObject();
                String tier = str(o.get("tier"));
                veins.put(e.getKey(), new VeinClass(tier, num(obj(p.get("scatter")).get(tier), 0),
                        num(o.get("weight"), 0), c.serves));
            }
        });
        if (ages.isEmpty()) {
            throw new IllegalArgumentException("economy data has no ages");
        }
        String last = ages.getLast();
        JsonObject scatterP = obj(p.get("scatter"));
        List<String> scatterAges = new ArrayList<>();
        for (String a : ages) {
            if (num(scatterP.get(a), 0) > 0) {
                scatterAges.add(a);
            }
        }
        Map<String, GroupClass> claims = group(p, strListMap(p.get("claims")), t -> scatterAges.stream()
                .filter(a -> !a.equals("EV")).toList());
        Map<String, GroupClass> deposits = group(p, strListMap(p.get("deposits")), tier -> {
            int idx = ages.indexOf(tier);
            if (idx < 0) {
                idx = ages.indexOf(last);
            }
            if (idx < 0) {
                idx = 0;
            }
            return ages.subList(idx, ages.size());
        });
        JsonArray rules = rules(p, veins, claims, deposits, catalog);
        List<Attempt> attempts = new ArrayList<>();
        for (String s : seeds) {
            JsonObject res = new JsonObject();
            res.add("zones", zones(p, s));
            res.add("rules", rules.deepCopy());
            attempts.add(new Attempt(s, res));
        }
        return new Result(attempts, report(veins, claims, deposits));
    }

    private String report(Map<String, VeinClass> veins, Map<String, GroupClass> claims,
            Map<String, GroupClass> deposits) {
        StringBuilder b = new StringBuilder();
        b.append(String.format(java.util.Locale.ROOT, "%-28s %-6s %7s %7s  serves%n", "GT vein (overworld)", "tier",
                "scatter", "weight"));
        List<String> order = new ArrayList<>(veins.keySet());
        order.sort((x, y) -> {
            int ix = tierIndex(veins.get(x).tier), iy = tierIndex(veins.get(y).tier);
            return ix != iy ? Integer.compare(ix, iy) : x.compareTo(y);
        });
        for (String v : order) {
            VeinClass c = veins.get(v);
            List<String> serves = c.serves.size() > 6 ? c.serves.subList(0, 6) : c.serves;
            b.append(String.format(java.util.Locale.ROOT, "%-28s %-6s %7s %7s  %s%n", v, c.tier.isEmpty() ? "-" :
                    c.tier, GoFmt.f(c.scatter, 2), GoFmt.f(c.weight, 2), String.join(", ", serves)));
        }
        for (var g : List.of(Map.entry("claim vein (low hotspots)", claims), Map.entry("deposit (EV+ hotspots)",
                deposits))) {
            b.append(String.format(java.util.Locale.ROOT, "%n%-32s %-6s %6s%n", g.getKey(), "tier", "share"));
            List<String> keys = new ArrayList<>(new TreeSet<>(g.getValue().keySet()));
            keys.sort((x, y) -> Double.compare(g.getValue().get(y).share, g.getValue().get(x).share));
            for (String k : keys) {
                GroupClass x = g.getValue().get(k);
                b.append(String.format(java.util.Locale.ROOT, "%-32s %-6s %5s%%%n", k, x.tier.isEmpty() ? "-" : x.tier,
                        GoFmt.f(100 * x.share, 1)));
            }
        }
        return b.toString();
    }

    private int tierIndex(String tier) {
        int i = tier.isEmpty() ? -1 : ages.indexOf(tier);
        return i >= 0 ? i : ages.size();
    }

    // ---------- JSON helpers (Go econ num/m/lst/str) ----------

    static double num(@Nullable JsonElement v, double def) {
        return v instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : def;
    }

    static JsonObject obj(@Nullable JsonElement v) {
        return v instanceof JsonObject o ? o : new JsonObject();
    }

    static JsonArray arr(@Nullable JsonElement v) {
        return v instanceof JsonArray a ? a : new JsonArray();
    }

    static String str(@Nullable JsonElement v) {
        return v instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
    }

    @Nullable
    static JsonElement getAt(JsonArray a, int i) {
        return i >= 0 && i < a.size() ? a.get(i) : null;
    }

    private static TreeMap<String, List<String>> strListMap(@Nullable JsonElement v) {
        TreeMap<String, List<String>> out = new TreeMap<>();
        obj(v).entrySet().forEach(e -> {
            List<String> l = new ArrayList<>();
            arr(e.getValue()).forEach(x -> l.add(GoFmt.sprint(x)));
            if (!l.isEmpty()) {
                out.put(e.getKey(), l);
            }
        });
        return out;
    }

    private static boolean dimsHas(JsonObject e, String dim) {
        for (JsonElement d : arr(e.get("dimensions"))) {
            if (GoFmt.sprint(d).equals(dim)) {
                return true;
            }
        }
        return false;
    }

    /** Go math.Round(v*10^p)/10^p: half away from zero on the bits. */
    static double round(double v, int places) {
        double p = Math.pow(10, places);
        return goRound(v * p) / p;
    }

    static double goRound(double x) {
        long bits = Double.doubleToRawLongBits(x);
        int e = (int) ((bits >>> 52) & 0x7FF);
        if (e < 1023) {
            bits &= 1L << 63;
            if (e == 1022) {
                bits |= 0x3FF0000000000000L;
            }
        } else if (e < 1023 + 52) {
            long half = 1L << 51;
            e -= 1023;
            bits += half >>> e;
            bits &= ~((1L << 52) - 1 >>> e);
        }
        return Double.longBitsToDouble(bits);
    }

    static Set<String> keys(JsonObject o) {
        return new HashSet<>(o.keySet());
    }
}
