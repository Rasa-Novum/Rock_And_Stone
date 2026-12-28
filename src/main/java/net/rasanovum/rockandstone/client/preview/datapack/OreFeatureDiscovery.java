package net.rasanovum.rockandstone.client.preview.datapack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.preview.model.EditableOreFilter;
import net.rasanovum.rockandstone.util.DynamicOreRequirements;
import net.rasanovum.rockandstone.util.DynamicOreRequirements.NoiseBounds;
import net.rasanovum.rockandstone.worldgen.NoiseFilterPlacementModifier;
import net.rasanovum.rosetta.util.RegistryCompat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class OreFeatureDiscovery {
    private static final String PLACED_FEATURE_DIR = "worldgen/placed_feature";
    private static final NoiseBounds UNCONSTRAINED = new NoiseBounds(-2.0, 2.0, -2.0, 2.0, -2.0, 2.0, -2.0, 2.0, -2.0, 2.0);

    private OreFeatureDiscovery() {}

    public static List<EditableOreFilter> discover(RegistryAccess registryAccess, ResourceManager resourceManager) {
        Registry<PlacedFeature> placedFeatures = registryAccess.registryOrThrow(Registries.PLACED_FEATURE);
        Registry<Biome> biomes = registryAccess.registryOrThrow(Registries.BIOME);

        Map<String, JsonObject> rawJsonByPath = readRawFilterJsons(resourceManager);
        OreColorExtractor colorExtractor = new OreColorExtractor(resourceManager);
        Map<String, EditableOreFilter> result = new LinkedHashMap<>();
        Set<ResourceLocation> coveredTargets = new HashSet<>();

        List<Map.Entry<ResourceKey<PlacedFeature>, PlacedFeature>> filteredEntries = new ArrayList<>();
        for (Map.Entry<ResourceKey<PlacedFeature>, PlacedFeature> entry : placedFeatures.entrySet()) {
            ResourceLocation id = RegistryCompat.keyLocation(entry.getKey());
            if (RockAndStone.MOD_ID.equals(id.getNamespace()) && id.getPath().startsWith("filtered_")) {
                filteredEntries.add(entry);
            }
        }
        filteredEntries.sort(Comparator.comparing(e -> RegistryCompat.keyLocation(e.getKey()).getPath()));

        for (Map.Entry<ResourceKey<PlacedFeature>, PlacedFeature> entry : filteredEntries) {
            String path = RegistryCompat.keyLocation(entry.getKey()).getPath();
            Optional<ResourceLocation> targetId = DynamicOreRequirements.targetFeatureId(path);
            if (targetId.isEmpty()) {
                continue;
            }
            PlacedFeature placed = entry.getValue();
            NoiseBounds bounds = extractBounds(placed).orElse(UNCONSTRAINED);
            Block repBlock = resolveRepresentativeBlock(placed);
            int color = colorExtractor.extractColor(repBlock, path);
            String label = formatDisplayName(targetId.get(), repBlock);
            JsonObject rawJson = rawJsonByPath.getOrDefault(path, readBundledFilterJson(path));

            result.put(path, new EditableOreFilter(
                    path,
                    targetId.get(),
                    label,
                    repBlock,
                    color,
                    placed,
                    rawJson,
                    true,
                    bounds
            ));
            coveredTargets.add(targetId.get());
        }

        Map<ResourceLocation, PlacedFeature> unfilteredOres = new LinkedHashMap<>();
        for (Holder.Reference<Biome> biomeHolder : biomes.holders().toList()) {
            if (!biomeHolder.is(BiomeTags.IS_OVERWORLD)) {
                continue;
            }
            var steps = biomeHolder.value().getGenerationSettings().features();
            int oreStep = GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();
            if (oreStep >= steps.size()) {
                continue;
            }
            for (Holder<PlacedFeature> holder : steps.get(oreStep)) {
                Optional<ResourceKey<PlacedFeature>> keyOpt = holder.unwrapKey();
                if (keyOpt.isEmpty()) {
                    continue;
                }
                ResourceLocation id = RegistryCompat.keyLocation(keyOpt.get());
                if (RockAndStone.MOD_ID.equals(id.getNamespace()) || coveredTargets.contains(id) || unfilteredOres.containsKey(id)) {
                    continue;
                }
                PlacedFeature placed = holder.value();
                if (isOrePlacedFeature(placed, id)) {
                    unfilteredOres.put(id, placed);
                }
            }
        }

        List<Map.Entry<ResourceLocation, PlacedFeature>> sortedUnfiltered = new ArrayList<>(unfilteredOres.entrySet());
        sortedUnfiltered.sort(Comparator.comparing(e -> e.getKey().toString()));

        for (Map.Entry<ResourceLocation, PlacedFeature> entry : sortedUnfiltered) {
            ResourceLocation targetId = entry.getKey();
            PlacedFeature placed = entry.getValue();
            String path = toFilteredPath(targetId);
            if (result.containsKey(path)) {
                continue;
            }
            Block repBlock = resolveRepresentativeBlock(placed);
            int color = colorExtractor.extractColor(repBlock, targetId.getPath());
            String label = formatDisplayName(targetId, repBlock);

            result.put(path, new EditableOreFilter(
                    path,
                    targetId,
                    label,
                    repBlock,
                    color,
                    placed,
                    null,
                    false,
                    UNCONSTRAINED
            ));
        }

        return new ArrayList<>(result.values());
    }

    public static String toFilteredPath(ResourceLocation targetId) {
        if ("minecraft".equals(targetId.getNamespace())) {
            return "filtered_" + targetId.getPath();
        }
        return "filtered_" + targetId.getNamespace() + "__" + targetId.getPath();
    }

    private static Optional<NoiseBounds> extractBounds(PlacedFeature placed) {
        for (PlacementModifier modifier : placed.placement()) {
            if (modifier instanceof NoiseFilterPlacementModifier filter) {
                return Optional.of(new NoiseBounds(
                        filter.getMinTemp(), filter.getMaxTemp(),
                        filter.getMinHumidity(), filter.getMaxHumidity(),
                        filter.getMinErosion(), filter.getMaxErosion(),
                        filter.getMinRidges(), filter.getMaxRidges(),
                        filter.getMinContinentalness(), filter.getMaxContinentalness()
                ));
            }
        }
        return Optional.empty();
    }

    private static boolean isOrePlacedFeature(PlacedFeature placed, ResourceLocation id) {
        ConfiguredFeature<?, ?> configured = placed.feature().value();
        if (configured.config() instanceof OreConfiguration oreConfig) {
            for (OreConfiguration.TargetBlockState target : oreConfig.targetStates) {
                String blockPath = BuiltInRegistries.BLOCK.getKey(target.state.getBlock()).getPath();
                if (blockPath.contains("_ore")
                        || blockPath.endsWith("_ore")
                        || blockPath.contains("ancient_debris")
                        || blockPath.endsWith("_debris")
                        || (blockPath.startsWith("raw_") && blockPath.endsWith("_block"))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static Block resolveRepresentativeBlock(PlacedFeature placed) {
        ConfiguredFeature<?, ?> configured = placed.feature().value();
        if (configured.config() instanceof OreConfiguration oreConfig && !oreConfig.targetStates.isEmpty()) {

            for (OreConfiguration.TargetBlockState target : oreConfig.targetStates) {
                String path = BuiltInRegistries.BLOCK.getKey(target.state.getBlock()).getPath();
                if (!path.startsWith("deepslate_")) {
                    return target.state.getBlock();
                }
            }
            return oreConfig.targetStates.get(0).state.getBlock();
        }
        return Blocks.IRON_ORE;
    }

    private static String formatDisplayName(ResourceLocation targetId, Block block) {
        String path = targetId.getPath();
        if (path.startsWith("ore_")) {
            path = path.substring(4);
        }
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        String name = sb.isEmpty() ? block.getName().getString() : sb.toString();
        if (!"minecraft".equals(targetId.getNamespace())) {
            name = targetId.getNamespace() + ": " + name;
        }
        return name;
    }

    public static int pickOreColor(Block block, String keyHint, ResourceManager resourceManager) {
        return new OreColorExtractor(resourceManager).extractColor(block, keyHint);
    }

    private static Map<String, JsonObject> readRawFilterJsons(ResourceManager resourceManager) {
        Map<String, JsonObject> map = new HashMap<>();
        if (resourceManager == null) {
            return map;
        }
        String prefix = PLACED_FEATURE_DIR + "/";
        Map<ResourceLocation, Resource> resources = resourceManager.listResources(
                PLACED_FEATURE_DIR,
                loc -> RockAndStone.MOD_ID.equals(loc.getNamespace()) && loc.getPath().endsWith(".json")
        );
        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            String path = entry.getKey().getPath();
            if (!path.startsWith(prefix)) continue;
            String featurePath = path.substring(prefix.length(), path.length() - ".json".length());
            if (featurePath.contains("/")) continue;
            try (var reader = entry.getValue().openAsReader()) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed.isJsonObject()) {
                    map.put(featurePath, parsed.getAsJsonObject());
                }
            } catch (IOException | RuntimeException e) {
                RockAndStone.LOGGER.warn("Could not read placed feature JSON {}", entry.getKey(), e);
            }
        }
        return map;
    }

    private static JsonObject readBundledFilterJson(String featurePath) {
        String resourcePath = "data/" + RockAndStone.MOD_ID + "/" + PLACED_FEATURE_DIR + "/" + featurePath + ".json";
        try (var stream = OreFeatureDiscovery.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (stream == null) return null;
            try (var reader = new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
