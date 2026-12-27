package net.rasanovum.rockandstone.client.preview.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rosetta.util.RegistryCompat;

import java.io.IOException;
import java.util.Optional;

public final class OrePreviewTheme {
    private static final ResourceLocation THEME_LOCATION =
            RegistryCompat.getLocation(RockAndStone.MOD_ID, "ore_preview_theme.json");

    public final int backdropTop;
    public final int backdropBottom;
    public final int barBackground;
    public final int barBorder;
    public final int panelBackground;
    public final int panelBorder;
    public final int subPanelBackground;
    public final int subPanelBorder;
    public final int subPanelHover;
    public final int climateBarBackground;
    public final int climateBarBorder;
    public final int buttonFill;
    public final int buttonHoverFill;
    public final int buttonDisabledFill;
    public final int buttonBorder;
    public final int buttonHoverBorder;
    public final int buttonDisabledBorder;
    public final int accentFill;
    public final int accentHoverFill;
    public final int accentBorder;
    public final int accentHoverBorder;
    public final int textPrimary;
    public final int textSecondary;
    public final int textMuted;
    public final int textDisabled;
    public final int textHighlight;
    public final int statusSpawns;
    public final int statusExcluded;
    public final int statusVanilla;
    public final int accordionHeader;
    public final int accordionHeaderHover;
    public final int accordionHeaderExpanded;
    public final int accordionBorderExpanded;
    public final int accordionBody;
    public final int accordionBodyBorder;
    public final int dropdownBackground;
    public final int dropdownBorder;
    public final int dropdownSelected;
    public final int dropdownHover;
    public final int scrollbarTrack;
    public final int scrollbarThumb;
    public final int modalScrim;
    public final int modalBackground;
    public final int modalBorder;
    public final int wireframeFront;
    public final int wireframeBack;
    public final int wireframeY0Front;
    public final int wireframeY0Back;
    public final int wireframeSeaFront;
    public final int wireframeSeaBack;
    public final int markerMinY;
    public final int markerY0;
    public final int markerSea;

    private OrePreviewTheme(JsonObject json) {
        this.backdropTop = color(json, "backdropTop", 0xFF161514);
        this.backdropBottom = color(json, "backdropBottom", 0xFF0F0E0D);
        this.barBackground = color(json, "barBackground", 0xFF1D1B19);
        this.barBorder = color(json, "barBorder", 0xFF3D3935);
        this.panelBackground = color(json, "panelBackground", 0xFF171615);
        this.panelBorder = color(json, "panelBorder", 0xFF4A4641);
        this.subPanelBackground = color(json, "subPanelBackground", 0xFF1D1B19);
        this.subPanelBorder = color(json, "subPanelBorder", 0xFF3A3632);
        this.subPanelHover = color(json, "subPanelHover", 0xFF2C2621);
        this.climateBarBackground = color(json, "climateBarBackground", 0xFF211E1C);
        this.climateBarBorder = color(json, "climateBarBorder", 0xFF3E3934);
        this.buttonFill = color(json, "buttonFill", 0xFF282522);
        this.buttonHoverFill = color(json, "buttonHoverFill", 0xFF3D3228);
        this.buttonDisabledFill = color(json, "buttonDisabledFill", 0xFF1A1817);
        this.buttonBorder = color(json, "buttonBorder", 0xFF524B44);
        this.buttonHoverBorder = color(json, "buttonHoverBorder", 0xFF966C4A);
        this.buttonDisabledBorder = color(json, "buttonDisabledBorder", 0xFF302D2A);
        this.accentFill = color(json, "accentFill", 0xFF2E4C20);
        this.accentHoverFill = color(json, "accentHoverFill", 0xFF3F682B);
        this.accentBorder = color(json, "accentBorder", 0xFF66A63C);
        this.accentHoverBorder = color(json, "accentHoverBorder", 0xFF93C263);
        this.textPrimary = color(json, "textPrimary", 0xFFF2EFEA);
        this.textSecondary = color(json, "textSecondary", 0xFFDDD6CE);
        this.textMuted = color(json, "textMuted", 0xFFAC9C91);
        this.textDisabled = color(json, "textDisabled", 0xFF6B655F);
        this.textHighlight = color(json, "textHighlight", 0xFF85B2A9);
        this.statusSpawns = color(json, "statusSpawns", 0xFF93C263);
        this.statusExcluded = color(json, "statusExcluded", 0xFFE06C65);
        this.statusVanilla = color(json, "statusVanilla", 0xFFAC9C91);
        this.accordionHeader = color(json, "accordionHeader", 0xFF1F1D1B);
        this.accordionHeaderHover = color(json, "accordionHeaderHover", 0xFF2E2722);
        this.accordionHeaderExpanded = color(json, "accordionHeaderExpanded", 0xFF2D3836);
        this.accordionBorderExpanded = color(json, "accordionBorderExpanded", 0xFF599FA1);
        this.accordionBody = color(json, "accordionBody", 0xFF191716);
        this.accordionBodyBorder = color(json, "accordionBodyBorder", 0xFF486B6C);
        this.dropdownBackground = color(json, "dropdownBackground", 0xF81B1917);
        this.dropdownBorder = color(json, "dropdownBorder", 0xFF599FA1);
        this.dropdownSelected = color(json, "dropdownSelected", 0xFF2D433F);
        this.dropdownHover = color(json, "dropdownHover", 0xFF322A24);
        this.scrollbarTrack = color(json, "scrollbarTrack", 0xFF141312);
        this.scrollbarThumb = color(json, "scrollbarThumb", 0xFF6B4B33);
        this.modalScrim = color(json, "modalScrim", 0xAA000000);
        this.modalBackground = color(json, "modalBackground", 0xF51E1C1A);
        this.modalBorder = color(json, "modalBorder", 0xFF966C4A);
        this.wireframeFront = color(json, "wireframeFront", 0x78998F86);
        this.wireframeBack = color(json, "wireframeBack", 0x447A736C);
        this.wireframeY0Front = color(json, "wireframeY0Front", 0x99599FA1);
        this.wireframeY0Back = color(json, "wireframeY0Back", 0x55599FA1);
        this.wireframeSeaFront = color(json, "wireframeSeaFront", 0x77B6D2FF);
        this.wireframeSeaBack = color(json, "wireframeSeaBack", 0x44B6D2FF);
        this.markerMinY = color(json, "markerMinY", 0xFFAC9C91);
        this.markerY0 = color(json, "markerY0", 0xFF85B2A9);
        this.markerSea = color(json, "markerSea", 0xFFB6D2FF);
    }

    public static OrePreviewTheme load(ResourceManager resourceManager) {
        if (resourceManager != null) {
            Optional<Resource> resource = resourceManager.getResource(THEME_LOCATION);
            if (resource.isPresent()) {
                try (var reader = resource.get().openAsReader()) {
                    JsonElement parsed = JsonParser.parseReader(reader);
                    if (parsed.isJsonObject()) {
                        return new OrePreviewTheme(parsed.getAsJsonObject());
                    }
                } catch (IOException | RuntimeException e) {
                    RockAndStone.LOGGER.warn("Failed to load {}, using defaults", THEME_LOCATION, e);
                }
            }
        }
        return new OrePreviewTheme(new JsonObject());
    }

    public static OrePreviewTheme parchmentBook() {
        return new OrePreviewTheme(JsonParser.parseString(
                "{\"wireframeFront\":\"#C86B5847\",\"wireframeBack\":\"#558B7865\",\"wireframeY0Front\":\"#D85A4837\",\"wireframeY0Back\":\"#667D6B5A\","
                        + "\"wireframeSeaFront\":\"#C84B6B82\",\"wireframeSeaBack\":\"#556A879C\",\"markerMinY\":\"#FF3E3228\",\"markerY0\":\"#FF3E3228\","
                        + "\"markerSea\":\"#FF3E3228\",\"scrollbarTrack\":\"#336B5847\",\"scrollbarThumb\":\"#AA6B503B\"}").getAsJsonObject());
    }

    private static int color(JsonObject json, String key, int fallback) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive()) {
            return fallback;
        }
        String raw = json.get(key).getAsString().trim();
        if (raw.startsWith("#")) {
            raw = raw.substring(1);
        } else if (raw.startsWith("0x") || raw.startsWith("0X")) {
            raw = raw.substring(2);
        }
        try {
            if (raw.length() == 6) {
                return 0xFF000000 | Integer.parseUnsignedInt(raw, 16);
            }
            if (raw.length() == 8) {
                return Integer.parseUnsignedInt(raw, 16);
            }
        } catch (NumberFormatException ignored) {
        }
        return fallback;
    }
}
