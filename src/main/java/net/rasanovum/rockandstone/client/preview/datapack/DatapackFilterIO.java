package net.rasanovum.rockandstone.client.preview.datapack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.preview.model.EditableOreFilter;
import net.rasanovum.rockandstone.util.DynamicOreRequirements.NoiseBounds;
import net.rasanovum.rockandstone.worldgen.NoiseFilterPlacementModifier;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class DatapackFilterIO {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String FEATURE_REL_PREFIX = "data/rockandstone/worldgen/placed_feature/";

    private DatapackFilterIO() {}

    public record DatapackEntry(String id, String displayName, Path path, boolean isZip) {}

    public record LoadedFilter(NoiseBounds bounds, JsonObject rawJson) {}

    public static int currentDataPackFormat() {
        return SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
    }

    public static List<DatapackEntry> listWritableDatapacks(Path tempDataPackDir) {
        List<DatapackEntry> entries = new ArrayList<>();
        if (tempDataPackDir == null || !Files.isDirectory(tempDataPackDir)) {
            return entries;
        }
        try (var stream = Files.list(tempDataPackDir)) {
            stream.sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .forEach(path -> {
                        String fileName = path.getFileName().toString();
                        if (Files.isDirectory(path) && Files.isRegularFile(path.resolve("pack.mcmeta"))) {
                            entries.add(new DatapackEntry("file/" + fileName, fileName, path, false));
                        } else if (Files.isRegularFile(path) && fileName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                            entries.add(new DatapackEntry("file/" + fileName, fileName, path, true));
                        }
                    });
        } catch (IOException e) {
            RockAndStone.LOGGER.warn("Failed to list datapacks in {}", tempDataPackDir, e);
        }
        return entries;
    }

    public static Map<String, LoadedFilter> loadFromDatapack(Path packPath) throws IOException {
        Map<String, LoadedFilter> loaded = new LinkedHashMap<>();
        if (Files.isDirectory(packPath)) {
            Path featureDir = packPath.resolve(FEATURE_REL_PREFIX);
            if (!Files.isDirectory(featureDir)) {
                return loaded;
            }
            try (var stream = Files.list(featureDir)) {
                List<Path> files = stream
                        .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".json"))
                        .sorted()
                        .toList();
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    String featurePath = name.substring(0, name.length() - ".json".length());
                    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        parsePlacedFeatureFilter(reader).ifPresent(f -> loaded.put(featurePath, f));
                    }
                }
            }
        } else if (Files.isRegularFile(packPath) && packPath.toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(packPath.toFile(), StandardCharsets.UTF_8)) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    String entryName = entry.getName().replace('\\', '/');
                    if (!entryName.startsWith(FEATURE_REL_PREFIX) || !entryName.endsWith(".json")) continue;
                    String rel = entryName.substring(FEATURE_REL_PREFIX.length());
                    if (rel.contains("/")) continue;
                    String featurePath = rel.substring(0, rel.length() - ".json".length());
                    try (Reader reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                        parsePlacedFeatureFilter(reader).ifPresent(f -> loaded.put(featurePath, f));
                    }
                }
            }
        }
        return loaded;
    }

    public static Path saveAsNewDatapack(
            Path targetDir,
            String rawPackName,
            String description,
            List<EditableOreFilter> filters,
            RegistryAccess registryAccess
    ) throws IOException {
        String safeName = sanitizePackName(rawPackName);
        Path packRoot = targetDir.resolve(safeName);
        int suffix = 2;
        while (Files.exists(packRoot)) {
            packRoot = targetDir.resolve(safeName + "_" + suffix++);
        }
        Files.createDirectories(packRoot);
        writePackMcmeta(packRoot, description);
        writeFiltersToDirectory(packRoot, filters, registryAccess, true);
        return packRoot;
    }

    public static void overwriteDatapack(
            Path packPath,
            List<EditableOreFilter> filters,
            RegistryAccess registryAccess
    ) throws IOException {
        if (Files.isDirectory(packPath)) {
            if (!Files.isRegularFile(packPath.resolve("pack.mcmeta"))) {
                writePackMcmeta(packPath, "Rock and Stone custom ore distribution");
            }
            writeFiltersToDirectory(packPath, filters, registryAccess, false);
        } else if (Files.isRegularFile(packPath) && packPath.toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            overwriteZipDatapack(packPath, filters, registryAccess);
        } else {
            throw new IOException("Target datapack is not writable: " + packPath);
        }
    }

    private static void writePackMcmeta(Path packRoot, String description) throws IOException {
        JsonObject root = new JsonObject();
        JsonObject pack = new JsonObject();
        pack.addProperty("pack_format", currentDataPackFormat());
        pack.addProperty("description", (description == null || description.isBlank())
                ? "Rock and Stone custom ore distribution"
                : description.trim());
        root.add("pack", pack);
        Files.writeString(packRoot.resolve("pack.mcmeta"), GSON.toJson(root), StandardCharsets.UTF_8);
    }

    private static void writeFiltersToDirectory(
            Path packRoot,
            List<EditableOreFilter> filters,
            RegistryAccess registryAccess,
            boolean writeAllEnabled
    ) throws IOException {
        Path featureDir = packRoot.resolve(FEATURE_REL_PREFIX);
        Files.createDirectories(featureDir);

        for (EditableOreFilter filter : filters) {
            if (!filter.isFilterEnabled()) continue;
            if (!writeAllEnabled && !filter.isDirty() && !Files.exists(featureDir.resolve(filter.featurePath() + ".json"))) {
                continue;
            }
            JsonObject json = buildPlacedFeatureJson(filter, registryAccess);
            if (json != null) {
                Files.writeString(
                        featureDir.resolve(filter.featurePath() + ".json"),
                        GSON.toJson(json),
                        StandardCharsets.UTF_8
                );
            }
        }
    }

    private static void overwriteZipDatapack(
            Path zipPath,
            List<EditableOreFilter> filters,
            RegistryAccess registryAccess
    ) throws IOException {
        Map<String, String> replacements = new LinkedHashMap<>();
        for (EditableOreFilter filter : filters) {
            if (!filter.isFilterEnabled()) continue;
            JsonObject json = buildPlacedFeatureJson(filter, registryAccess);
            if (json != null) {
                replacements.put(FEATURE_REL_PREFIX + filter.featurePath() + ".json", GSON.toJson(json));
            }
        }

        Path tempZip = Files.createTempFile(zipPath.getParent(), "rockandstone-pack-", ".zip");
        try {
            try (ZipFile source = new ZipFile(zipPath.toFile(), StandardCharsets.UTF_8);
                 ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(tempZip), StandardCharsets.UTF_8)) {
                Enumeration<? extends ZipEntry> entries = source.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String normalized = entry.getName().replace('\\', '/');
                    if (replacements.containsKey(normalized)) {
                        continue;
                    }
                    out.putNextEntry(new ZipEntry(entry.getName()));
                    if (!entry.isDirectory()) {
                        source.getInputStream(entry).transferTo(out);
                    }
                    out.closeEntry();
                }
                for (Map.Entry<String, String> entry : replacements.entrySet()) {
                    out.putNextEntry(new ZipEntry(entry.getKey()));
                    out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                    out.closeEntry();
                }
            }
            Files.move(tempZip, zipPath, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tempZip);
        }
    }

    public static JsonObject buildPlacedFeatureJson(EditableOreFilter filter, RegistryAccess registryAccess) {
        JsonObject root = filter.originalJson();
        if (root == null) {
            var ops = RegistryOps.create(JsonOps.INSTANCE, registryAccess);
            Optional<JsonElement> encoded = PlacedFeature.DIRECT_CODEC
                    .encodeStart(ops, filter.placedFeature())
                    .resultOrPartial(err -> RockAndStone.LOGGER.warn("Could not encode {}: {}", filter.featurePath(), err));
            if (encoded.isEmpty() || !encoded.get().isJsonObject()) {
                return null;
            }
            root = encoded.get().getAsJsonObject();
        }

        JsonArray placement = root.has("placement") && root.get("placement").isJsonArray()
                ? root.getAsJsonArray("placement")
                : new JsonArray();
        root.add("placement", placement);

        JsonObject filterObj = buildNoiseFilterJson(filter);
        int existingIndex = -1;
        int biomeIndex = -1;
        for (int i = 0; i < placement.size(); i++) {
            JsonElement el = placement.get(i);
            if (!el.isJsonObject()) continue;
            JsonElement typeEl = el.getAsJsonObject().get("type");
            if (typeEl == null || !typeEl.isJsonPrimitive()) continue;
            String type = typeEl.getAsString();
            if ("rockandstone:noise_filter".equals(type)) {
                existingIndex = i;
            } else if ("minecraft:biome".equals(type)) {
                biomeIndex = i;
            }
        }

        if (existingIndex >= 0) {
            placement.set(existingIndex, filterObj);
        } else if (biomeIndex >= 0) {
            JsonArray rebuilt = new JsonArray();
            for (int i = 0; i < placement.size(); i++) {
                if (i == biomeIndex) {
                    rebuilt.add(filterObj);
                }
                rebuilt.add(placement.get(i));
            }
            root.add("placement", rebuilt);
        } else {
            placement.add(filterObj);
        }
        return root;
    }

    private static JsonObject buildNoiseFilterJson(EditableOreFilter filter) {
        JsonObject obj = new JsonObject();
        obj.addProperty("type", "rockandstone:noise_filter");
        obj.addProperty("min_temp", round4(filter.minTemp()));
        obj.addProperty("max_temp", round4(filter.maxTemp()));
        obj.addProperty("min_humidity", round4(filter.minHum()));
        obj.addProperty("max_humidity", round4(filter.maxHum()));
        obj.addProperty("min_erosion", round4(filter.minEro()));
        obj.addProperty("max_erosion", round4(filter.maxEro()));
        obj.addProperty("min_continentalness", round4(filter.minCon()));
        obj.addProperty("max_continentalness", round4(filter.maxCon()));
        obj.addProperty("min_ridges", round4(filter.minRid()));
        obj.addProperty("max_ridges", round4(filter.maxRid()));
        return obj;
    }

    private static Optional<LoadedFilter> parsePlacedFeatureFilter(Reader reader) {
        try {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) return Optional.empty();
            JsonObject obj = parsed.getAsJsonObject();
            if (!obj.has("placement") || !obj.get("placement").isJsonArray()) return Optional.empty();

            for (JsonElement el : obj.getAsJsonArray("placement")) {
                if (!el.isJsonObject()) continue;
                JsonElement type = el.getAsJsonObject().get("type");
                if (type == null || !type.isJsonPrimitive() || !"rockandstone:noise_filter".equals(type.getAsString())) {
                    continue;
                }
                Optional<NoiseFilterPlacementModifier> decoded = NoiseFilterPlacementModifier.CODEC
                        .parse(JsonOps.INSTANCE, el)
                        .result();
                if (decoded.isPresent()) {
                    NoiseFilterPlacementModifier m = decoded.get();
                    NoiseBounds bounds = new NoiseBounds(
                            m.getMinTemp(), m.getMaxTemp(),
                            m.getMinHumidity(), m.getMaxHumidity(),
                            m.getMinErosion(), m.getMaxErosion(),
                            m.getMinRidges(), m.getMaxRidges(),
                            m.getMinContinentalness(), m.getMaxContinentalness()
                    );
                    return Optional.of(new LoadedFilter(bounds, obj));
                }
            }
        } catch (RuntimeException e) {
            RockAndStone.LOGGER.warn("Failed to parse placed feature JSON", e);
        }
        return Optional.empty();
    }

    public static String sanitizePackName(String raw) {
        String base = (raw == null ? "" : raw.trim()).replaceAll("[^a-zA-Z0-9._ -]", "_").replace(' ', '_');
        if (base.isEmpty()) {
            base = "rockandstone_custom_ores";
        }
        return base;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
