package net.rasanovum.rockandstone.compat.create;

import com.simibubi.create.content.logistics.item.filter.attribute.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.item.CoreSampleData;
import net.rasanovum.rockandstone.util.OreNameNormalizer;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.*;
//? if <1.21 {
/*import net.minecraft.nbt.CompoundTag;
*///?} else {
import com.mojang.serialization.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
//?}

public final class CoreSampleItemAttributes {
    private static final int[] YIELD_TIERS = {25, 50, 70, 85, 95};
    private static final Set<String> KNOWN_MINERALS = Set.of(
            "coal", "diamond", "emerald", "lapis_lazuli", "lapis", "redstone", "quartz", "ancient_debris", "netherite_scrap", "amethyst_shard");
    private static final String[] PRE = {"crushed_raw_", "crushed_", "deepslate_", "nether_", "end_", "raw_", "ore_"};
    private static final String[] SUF = {"_ore", "_ingot", "_gem", "_dust", "_nugget", "_shard", "_crystal", "_scrap"};
    private static final String[] TAGS = {"ores", "raw_materials", "ingots", "gems", "dusts"};

    static String normalizeOre(String id) {
        int c = id.indexOf(':');
        String p = (c >= 0 ? id.substring(c + 1) : id).toLowerCase(Locale.ROOT);
        for (String s : PRE) if (p.startsWith(s)) p = p.substring(s.length());
        for (String s : SUF) if (p.endsWith(s) && p.length() > s.length()) { p = p.substring(0, p.length() - s.length()); break; }
        p = OreNameNormalizer.normalizePath(p);
        return switch (p) { case "lapis_lazuli" -> "lapis"; case "netherite", "ancient_debris" -> "ancient_debris"; default -> p; };
    }

    static Map<String, Integer> groupedCounts(CoreSampleData d) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (CoreSampleData.OreEntry e : d.ores()) m.merge(normalizeOre(e.blockId()), e.count(), Integer::sum);
        return m;
    }

    static String dominantOre(CoreSampleData d) {
        return groupedCounts(d).entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    static String refOre(ItemStack s) {
        if (s.isEmpty() || s.is(RockAndStone.CORE_SAMPLE.get())) return null;
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().toLowerCase(Locale.ROOT);
        if (path.equals("charcoal") || (path.endsWith("_block") && !path.contains("ore"))) return null;
        boolean ok = KNOWN_MINERALS.contains(path)
                || (s.getItem() instanceof BlockItem && (path.endsWith("_ore") || path.startsWith("ore_") || path.equals("ancient_debris")))
                || s.getTags().anyMatch(t -> { String tp = t.location().getPath(); for (String g : TAGS) if (tp.equals(g) || tp.startsWith(g + "/")) return true; return false; });
        String n = ok ? normalizeOre(path) : "";
        return n.isEmpty() ? null : n;
    }

    private abstract static class Attr implements ItemAttribute {
        @Override public MutableComponent format(boolean inv) {
            return Component.translatable("item_attributes.rockandstone." + getTranslationKey() + (inv ? ".inverted" : ""), getTranslationParameters());
        }
    }

    public static final class OreAttr extends Attr {
        final boolean dominant;
        String ore;
        OreAttr(boolean dominant, String ore) { this.dominant = dominant; this.ore = ore == null ? "" : ore; }

        @Override public boolean appliesTo(ItemStack s, Level l) {
            if (!s.is(RockAndStone.CORE_SAMPLE.get()) || ore.isEmpty()) return false;
            CoreSampleData d = CoreSampleData.read(s);
            return d != null && (dominant ? ore.equals(dominantOre(d)) : groupedCounts(d).containsKey(ore));
        }
        @Override public ItemAttributeType getType() { return (dominant ? CreateCompat.ATTR_DOMINANT_ORE : CreateCompat.ATTR_CONTAINS_ORE).get(); }
        @Override public String getTranslationKey() { return dominant ? "dominant_ore" : "contains_ore"; }
        @Override public Object[] getTranslationParameters() { return new Object[]{OreNameNormalizer.titleCase(ore)}; }
        @Override public boolean equals(Object o) { return o instanceof OreAttr a && dominant == a.dominant && ore.equals(a.ore); }
        @Override public int hashCode() { return Objects.hash(dominant, ore); }
        //? if <1.21 {
        /*@Override public void save(CompoundTag nbt) { nbt.putString("ore", ore); }
        @Override public void load(CompoundTag nbt) { ore = nbt.getString("ore"); }
        *///?}

        public static ItemAttributeType type(boolean dominant) {
            return new TypeImpl<>(
                    () -> new OreAttr(dominant, ""),
                    //? if >=1.21 {
                    Codec.STRING.fieldOf("ore").xmap(s -> new OreAttr(dominant, s), a -> a.ore),
                    ByteBufCodecs.STRING_UTF8.map(s -> new OreAttr(dominant, s), a -> a.ore).cast(),
                    //?}
                    s -> {
                        if (s.is(RockAndStone.CORE_SAMPLE.get())) {
                            CoreSampleData d = CoreSampleData.read(s);
                            if (d == null) return List.of();
                            if (dominant) { String dom = dominantOre(d); return dom != null ? List.of(new OreAttr(true, dom)) : List.of(); }
                            return groupedCounts(d).entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                                    .<ItemAttribute>map(e -> new OreAttr(false, e.getKey())).toList();
                        }
                        String ref = refOre(s);
                        return ref != null ? List.of(new OreAttr(dominant, ref)) : List.of();
                    });
        }
    }

    public static final class YieldTier extends Attr {
        int minYield;
        YieldTier(int minYield) { this.minYield = minYield; }

        @Override public boolean appliesTo(ItemStack s, Level l) {
            if (!s.is(RockAndStone.CORE_SAMPLE.get())) return false;
            CoreSampleData d = CoreSampleData.read(s);
            return d != null && d.sampleYield() >= minYield;
        }
        @Override public ItemAttributeType getType() { return CreateCompat.ATTR_YIELD_TIER.get(); }
        @Override public String getTranslationKey() { return "yield_tier"; }
        @Override public Object[] getTranslationParameters() { return new Object[]{minYield}; }
        @Override public boolean equals(Object o) { return o instanceof YieldTier y && minYield == y.minYield; }
        @Override public int hashCode() { return Integer.hashCode(minYield); }
        //? if <1.21 {
        /*@Override public void save(CompoundTag nbt) { nbt.putInt("minYield", minYield); }
        @Override public void load(CompoundTag nbt) { minYield = nbt.getInt("minYield"); }
        *///?}

        public static ItemAttributeType type() {
            return new TypeImpl<>(
                    () -> new YieldTier(50),
                    //? if >=1.21 {
                    Codec.INT.fieldOf("minYield").xmap(YieldTier::new, a -> a.minYield),
                    ByteBufCodecs.VAR_INT.map(YieldTier::new, a -> a.minYield).cast(),
                    //?}
                    s -> {
                        if (!s.is(RockAndStone.CORE_SAMPLE.get())) return List.of();
                        CoreSampleData d = CoreSampleData.read(s);
                        if (d == null) return List.of();
                        List<ItemAttribute> out = new ArrayList<>();
                        for (int t : YIELD_TIERS) if (d.sampleYield() >= t) out.add(new YieldTier(t));
                        return out;
                    });
        }
    }

    private static final class TypeImpl<T extends ItemAttribute> implements ItemAttributeType {
        private final Supplier<T> empty;
        private final Function<ItemStack, List<ItemAttribute>> collect;
        //? if >=1.21 {
        private final MapCodec<T> codec;
        private final StreamCodec<RegistryFriendlyByteBuf, T> stream;
        TypeImpl(Supplier<T> e, MapCodec<T> c, StreamCodec<RegistryFriendlyByteBuf, T> sc, Function<ItemStack, List<ItemAttribute>> fn) {
            empty = e; codec = c; stream = sc; collect = fn;
        }
        @Override public MapCodec<? extends ItemAttribute> codec() { return codec; }
        @Override public StreamCodec<? super RegistryFriendlyByteBuf, ? extends ItemAttribute> streamCodec() { return stream; }
        //?} else {
        /*TypeImpl(Supplier<T> e, Function<ItemStack, List<ItemAttribute>> fn) { empty = e; collect = fn; }
        *///?}
        @Override public @NotNull ItemAttribute createAttribute() { return empty.get(); }
        @Override public List<ItemAttribute> getAllAttributes(ItemStack s, Level l) { return collect.apply(s); }
    }
}
