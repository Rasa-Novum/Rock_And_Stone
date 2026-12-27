package net.rasanovum.rockandstone.client.preview.model;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.rasanovum.rockandstone.util.DynamicOreRequirements.NoiseBounds;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public final class EditableOreFilter {
    public static final double DEFAULT_MIN = -2.0;
    public static final double DEFAULT_MAX = 2.0;

    private final String featurePath;
    private final ResourceLocation targetFeatureId;
    private final String displayName;
    private final Block representativeBlock;
    private final int colorArgb;
    private final PlacedFeature placedFeature;
    private final @Nullable JsonObject originalJson;
    private final boolean initiallyFiltered;
    private final NoiseBounds initialBounds;

    private boolean filterEnabled;
    private double minTemp, maxTemp;
    private double minHum, maxHum;
    private double minEro, maxEro;
    private double minCon, maxCon;
    private double minRid, maxRid;
    private boolean expanded;
    private boolean visible = true;

    public EditableOreFilter(
            String featurePath,
            ResourceLocation targetFeatureId,
            String displayName,
            Block representativeBlock,
            int colorArgb,
            PlacedFeature placedFeature,
            @Nullable JsonObject originalJson,
            boolean initiallyFiltered,
            NoiseBounds initialBounds
    ) {
        this.featurePath = featurePath;
        this.targetFeatureId = targetFeatureId;
        this.displayName = displayName;
        this.representativeBlock = representativeBlock;
        this.colorArgb = colorArgb;
        this.placedFeature = placedFeature;
        this.originalJson = originalJson != null ? originalJson.deepCopy() : null;
        this.initiallyFiltered = initiallyFiltered;
        this.initialBounds = initialBounds;
        this.filterEnabled = initiallyFiltered;
        applyBounds(initialBounds);
    }

    public String featurePath() { return featurePath; }
    public ResourceLocation targetFeatureId() { return targetFeatureId; }
    public String displayName() { return displayName; }
    public Block representativeBlock() { return representativeBlock; }
    public int colorArgb() { return colorArgb; }
    public PlacedFeature placedFeature() { return placedFeature; }
    public @Nullable JsonObject originalJson() { return originalJson != null ? originalJson.deepCopy() : null; }
    public boolean initiallyFiltered() { return initiallyFiltered; }
    public boolean isFilterEnabled() { return filterEnabled; }
    public void setFilterEnabled(boolean filterEnabled) { this.filterEnabled = filterEnabled; }

    public boolean isExpanded() { return expanded; }
    public void setExpanded(boolean expanded) { this.expanded = expanded; }
    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }

    public double minTemp() { return minTemp; }
    public double maxTemp() { return maxTemp; }
    public double minHum() { return minHum; }
    public double maxHum() { return maxHum; }
    public double minEro() { return minEro; }
    public double maxEro() { return maxEro; }
    public double minCon() { return minCon; }
    public double maxCon() { return maxCon; }
    public double minRid() { return minRid; }
    public double maxRid() { return maxRid; }

    public void setMinTemp(double v) { this.minTemp = v; this.filterEnabled = true; }
    public void setMaxTemp(double v) { this.maxTemp = v; this.filterEnabled = true; }
    public void setMinHum(double v) { this.minHum = v; this.filterEnabled = true; }
    public void setMaxHum(double v) { this.maxHum = v; this.filterEnabled = true; }
    public void setMinEro(double v) { this.minEro = v; this.filterEnabled = true; }
    public void setMaxEro(double v) { this.maxEro = v; this.filterEnabled = true; }
    public void setMinCon(double v) { this.minCon = v; this.filterEnabled = true; }
    public void setMaxCon(double v) { this.maxCon = v; this.filterEnabled = true; }
    public void setMinRid(double v) { this.minRid = v; this.filterEnabled = true; }
    public void setMaxRid(double v) { this.maxRid = v; this.filterEnabled = true; }

    public NoiseBounds currentBounds() {
        return new NoiseBounds(minTemp, maxTemp, minHum, maxHum, minEro, maxEro, minRid, maxRid, minCon, maxCon);
    }

    public void applyBounds(NoiseBounds bounds) {
        this.minTemp = bounds.minTemp();
        this.maxTemp = bounds.maxTemp();
        this.minHum = bounds.minHum();
        this.maxHum = bounds.maxHum();
        this.minEro = bounds.minEro();
        this.maxEro = bounds.maxEro();
        this.minCon = bounds.minCon();
        this.maxCon = bounds.maxCon();
        this.minRid = bounds.minRid();
        this.maxRid = bounds.maxRid();
    }

    public void reset() {
        this.filterEnabled = initiallyFiltered;
        applyBounds(initialBounds);
    }

    public boolean isDirty() {
        if (filterEnabled != initiallyFiltered) {
            return true;
        }
        return !approxEqual(minTemp, initialBounds.minTemp())
                || !approxEqual(maxTemp, initialBounds.maxTemp())
                || !approxEqual(minHum, initialBounds.minHum())
                || !approxEqual(maxHum, initialBounds.maxHum())
                || !approxEqual(minEro, initialBounds.minEro())
                || !approxEqual(maxEro, initialBounds.maxEro())
                || !approxEqual(minCon, initialBounds.minCon())
                || !approxEqual(maxCon, initialBounds.maxCon())
                || !approxEqual(minRid, initialBounds.minRid())
                || !approxEqual(maxRid, initialBounds.maxRid());
    }

    public boolean matchesClimate(double temp, double hum, double ero, double con, double pv) {
        if (!filterEnabled) {
            return true;
        }
        return temp >= minTemp && temp <= maxTemp
                && hum >= minHum && hum <= maxHum
                && ero >= minEro && ero <= maxEro
                && con >= minCon && con <= maxCon
                && pv >= minRid && pv <= maxRid;
    }

    public boolean matchesSearch(String query) {
        if (query == null || query.isBlank()) {
            return true;
        }
        String q = query.toLowerCase(Locale.ROOT).trim();
        return displayName.toLowerCase(Locale.ROOT).contains(q)
                || featurePath.toLowerCase(Locale.ROOT).contains(q)
                || targetFeatureId.toString().toLowerCase(Locale.ROOT).contains(q);
    }

    private static boolean approxEqual(double a, double b) {
        return Math.abs(a - b) < 1e-4;
    }
}
