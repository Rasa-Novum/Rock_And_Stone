package net.rasanovum.rockandstone.client.preview.ui;

import com.mojang.datafixers.util.Pair;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.preview.datapack.DatapackFilterIO;
import net.rasanovum.rockandstone.client.preview.datapack.OreFeatureDiscovery;
import net.rasanovum.rockandstone.client.preview.model.ChunkOreSample;
import net.rasanovum.rockandstone.client.preview.model.EditableOreFilter;
import net.rasanovum.rockandstone.client.preview.sim.BiomeChunkFinder;
import net.rasanovum.rockandstone.client.preview.sim.ChunkOreSimulator;
import net.rasanovum.rockandstone.mixin.client.CreateWorldScreenAccessor;
import net.rasanovum.rosetta.client.gui.CompatScreen;
import net.rasanovum.rosetta.client.gui.GuiCompat;
import net.rasanovum.rosetta.client.gui.KeyInput;
import net.rasanovum.rosetta.client.gui.MouseInput;
import net.rasanovum.rosetta.util.RegistryCompat;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

public final class OrePreviewScreen extends CompatScreen {
    private static final int OUTER_PAD = 8;
    private static final int INNER_PAD = 6;
    private static final int GAP = 6;
    private static final int HEADER_H = 30;
    private static final int FOOTER_H = 32;
    private static final int ACCORDION_HEADER_H = 22;
    private static final int ACCORDION_BODY_H = 128;
    private static final int DROPDOWN_ROW_H = 16;

    private enum ModalMode { NONE, SAVE_NEW, LOAD_PACK }

    private final CreateWorldScreen parent;
    private final OrePreviewTheme theme;
    private final ChunkViewportRenderer viewport = new ChunkViewportRenderer();
    private final AtomicInteger searchGeneration = new AtomicInteger();
    private final Object simulatorLock = new Object();

    private RegistryAccess registryAccess;
    private ChunkOreSimulator simulator;
    private BiomeChunkFinder biomeFinder;
    private final List<ResourceKey<Biome>> overworldBiomes = new ArrayList<>();
    private final List<EditableOreFilter> filters = new ArrayList<>();

    private int selectedBiomeIndex = 0;
    private int chunkAttemptOffset = 0;
    private volatile boolean loadingChunk = false;
    private @Nullable ChunkOreSimulator.CachedTerrain cachedPrimaryTerrain;
    private List<ChunkOreSimulator.CachedTerrain> cachedSampleTerrains = List.of();
    private @Nullable ChunkOreSample currentSample;

    private int expandedFilterIndex = -1;
    private int highlightedFilterIndex = -1;
    private int oreListScroll = 0;
    private String oreSearchQuery = "";

    private boolean biomeDropdownOpen = false;
    private int biomeDropdownScroll = 0;
    private int dropX, dropY, dropW, dropH;

    private int viewX, viewY, viewW, viewH;
    private int rightX, rightY, rightW, rightH;
    private int listTopY, listBottomY;
    private int resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private boolean draggingViewport = false;
    private boolean panningViewport = false;
    private final PreviewScrollbar biomeScrollbar = new PreviewScrollbar(14);
    private final PreviewScrollbar oreScrollbar = new PreviewScrollbar(16);

    private @Nullable DatapackFilterIO.DatapackEntry activeDatapack;
    private @Nullable String statusMessage;
    private int statusColor = 0xFFA5E8A0;
    private long statusExpiresAtMs = 0L;

    private EditBox searchBox;
    private Button overwriteButton;
    private Button biomeLabelButton;
    private Button resetViewButton;

    private final EditBox[] boundBoxes = new EditBox[10];
    private Button expandedToggleFilterBtn;
    private Button expandedSoloBtn;
    private Button expandedResetBtn;

    private ModalMode modalMode = ModalMode.NONE;
    private EditBox modalPackNameBox;
    private EditBox modalPackDescBox;
    private List<DatapackFilterIO.DatapackEntry> availablePacks = List.of();

    public OrePreviewScreen(CreateWorldScreen parent) {
        super(buildTitle(parent));
        this.parent = parent;
        this.theme = OrePreviewTheme.load(Minecraft.getInstance().getResourceManager());
        loadWorldCreationData();
    }

    private static Component buildTitle(CreateWorldScreen parent) {
        String worldName = parent.getUiState().getName();
        if (worldName == null || worldName.isBlank()) {
            worldName = "New World";
        }
        return Component.literal(worldName.trim() + " Ore Distribution Preview");
    }

    private void loadWorldCreationData() {
        WorldCreationContext ctx = parent.getUiState().getSettings();
        this.registryAccess = ctx.worldgenLoadContext();
        ChunkGenerator overworldGen = ctx.selectedDimensions().overworld();
        long seed = ctx.options().seed();

        this.simulator = new ChunkOreSimulator(registryAccess, overworldGen, seed);
        this.biomeFinder = new BiomeChunkFinder(overworldGen.getBiomeSource(), simulator.randomState());

        this.overworldBiomes.clear();
        Registry<Biome> biomeReg = registryAccess.registryOrThrow(Registries.BIOME);
        for (Holder.Reference<Biome> holder : biomeReg.holders().toList()) {
            if (holder.is(BiomeTags.IS_OVERWORLD)) {
                this.overworldBiomes.add(holder.key());
            }
        }
        this.overworldBiomes.sort(Comparator.comparing(
                key -> formatBiomeDropdownLabel(key).toLowerCase(Locale.ROOT)
        ));

        this.selectedBiomeIndex = 0;
        for (int i = 0; i < overworldBiomes.size(); i++) {
            if ("minecraft:plains".equals(RegistryCompat.keyLocation(overworldBiomes.get(i)).toString())) {
                this.selectedBiomeIndex = i;
                break;
            }
        }

        this.filters.clear();
        var resourceManager = Minecraft.getInstance().getResourceManager();
        this.filters.addAll(OreFeatureDiscovery.discover(registryAccess, resourceManager));

        Path tempDir = ((CreateWorldScreenAccessor) parent).rockandstone$getTempDataPackDir();
        List<DatapackFilterIO.DatapackEntry> packs = DatapackFilterIO.listWritableDatapacks(tempDir);
        for (DatapackFilterIO.DatapackEntry pack : packs) {
            try {
                Map<String, DatapackFilterIO.LoadedFilter> loaded = DatapackFilterIO.loadFromDatapack(pack.path());
                if (!loaded.isEmpty()) {
                    applyLoadedDatapack(pack, loaded);
                    break;
                }
            } catch (IOException ignored) {
            }
        }
    }

    private void applyLoadedDatapack(DatapackFilterIO.DatapackEntry pack, Map<String, DatapackFilterIO.LoadedFilter> loaded) {
        this.activeDatapack = pack;
        for (EditableOreFilter filter : filters) {
            DatapackFilterIO.LoadedFilter lf = loaded.get(filter.featurePath());
            if (lf != null) {
                filter.applyBounds(lf.bounds());
                filter.setFilterEnabled(true);
            }
        }
        rebuildExpandedInputs();
        resimulateOresOnly();
        setStatus("Loaded datapack: " + pack.displayName(), 0xFFA5E8A0);
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
        buildWidgets();
        if (cachedPrimaryTerrain == null && !overworldBiomes.isEmpty()) {
            triggerBiomeChunkSearch();
        }
    }

    private void computeLayout() {
        int contentTop = HEADER_H + GAP;
        int contentBottom = this.height - FOOTER_H - GAP;
        int contentH = Math.max(120, contentBottom - contentTop);

        this.rightW = Mth.clamp((int) (this.width * 0.36f), 196, 288);
        this.rightX = this.width - rightW - OUTER_PAD;
        this.rightY = contentTop;
        this.rightH = contentH;

        this.viewX = OUTER_PAD;
        this.viewY = contentTop;
        this.viewW = Math.max(160, rightX - OUTER_PAD - GAP);
        this.viewH = contentH;

        this.listTopY = rightY + INNER_PAD + 18 + GAP;
        this.listBottomY = rightY + rightH - INNER_PAD;

        this.resetBtnW = 68;
        this.resetBtnH = 16;
        this.resetBtnX = viewX + viewW - INNER_PAD - resetBtnW;
        this.resetBtnY = viewY + INNER_PAD;
    }

    private void buildWidgets() {
        this.clearWidgets();

        if (modalMode != ModalMode.NONE) {
            biomeDropdownOpen = false;
            buildModalWidgets();
            return;
        }

        this.resetViewButton = addRenderableWidget(new FlatButton(
                resetBtnX, resetBtnY, resetBtnW, resetBtnH,
                Component.literal("Reset View"),
                btn -> viewport.resetCamera(),
                theme
        ));

        int barH = ChunkViewportRenderer.bottomBarHeight(viewW);
        int barTop = viewY + viewH - barH;
        int ctrlY = barTop + 4;
        int ctrlH = 18;
        int regenW = 68;
        int arrowW = 18;
        int ctrlGap = 3;
        int biomeW = (barH >= 40)
                ? Math.max(96, viewW - INNER_PAD * 2 - regenW - arrowW * 2 - ctrlGap * 3)
                : Mth.clamp(viewW - 224 - regenW - arrowW * 2 - ctrlGap * 3, 104, 186);

        int regenX = viewX + viewW - INNER_PAD - regenW;
        int nextX = regenX - ctrlGap - arrowW;
        int biomeX = nextX - ctrlGap - biomeW;
        int prevX = biomeX - ctrlGap - arrowW;

        addRenderableWidget(new FlatButton(prevX, ctrlY, arrowW, ctrlH, Component.literal("<"), btn -> {
            biomeDropdownOpen = false;
            stepBiome(-1);
        }, theme));

        this.biomeLabelButton = addRenderableWidget(new FlatButton(
                biomeX, ctrlY, biomeW, ctrlH,
                Component.literal(currentBiomeButtonLabel()),
                btn -> toggleBiomeDropdown(),
                theme
        ));

        addRenderableWidget(new FlatButton(nextX, ctrlY, arrowW, ctrlH, Component.literal(">"), btn -> {
            biomeDropdownOpen = false;
            stepBiome(1);
        }, theme));

        addRenderableWidget(new FlatButton(regenX, ctrlY, regenW, ctrlH, Component.literal("Regenerate"), btn -> {
            biomeDropdownOpen = false;
            chunkAttemptOffset++;
            triggerBiomeChunkSearch();
        }, theme));

        this.dropW = Math.max(biomeW + arrowW * 2 + ctrlGap * 2, 180);
        this.dropX = Mth.clamp(prevX, viewX + INNER_PAD, viewX + viewW - INNER_PAD - dropW);
        int maxDropH = Math.max(80, Math.min(210, viewH - barH - INNER_PAD * 2 - 20));
        int desiredH = Math.min(maxDropH, Math.max(DROPDOWN_ROW_H + 6, overworldBiomes.size() * DROPDOWN_ROW_H + 6));
        this.dropH = desiredH;
        this.dropY = barTop - dropH - 3;

        this.searchBox = new EditBox(this.font, rightX + INNER_PAD, rightY + INNER_PAD, rightW - INNER_PAD * 2, 18, Component.literal("Search ores"));
        this.searchBox.setHint(Component.literal("Filter ores..."));
        this.searchBox.setValue(oreSearchQuery);
        this.searchBox.setResponder(val -> {
            oreSearchQuery = val;
            oreListScroll = 0;
            rebuildExpandedInputs();
        });
        addRenderableWidget(this.searchBox);

        int footerY = this.height - FOOTER_H + 6;
        int loadW = 104;
        int saveW = 96;
        int overW = 74;
        addRenderableWidget(new FlatButton(OUTER_PAD, footerY, loadW, 20, Component.literal("Load Datapack..."), btn -> openLoadModal(), theme));
        addRenderableWidget(new FlatButton(OUTER_PAD + loadW + GAP, footerY, saveW, 20, Component.literal("Save as New..."), btn -> openSaveNewModal(), theme));

        this.overwriteButton = addRenderableWidget(new FlatButton(
                OUTER_PAD + loadW + GAP + saveW + GAP, footerY, overW, 20,
                Component.literal("Overwrite"),
                btn -> overwriteActiveDatapack(),
                theme
        ));
        this.overwriteButton.active = activeDatapack != null;

        addRenderableWidget(new FlatButton(this.width - OUTER_PAD - 72, footerY, 72, 20, Component.translatable("gui.done"), btn -> onClose(), theme, true));

        rebuildExpandedInputs();
        buildModalWidgets();
    }

    private void toggleBiomeDropdown() {
        biomeDropdownOpen = !biomeDropdownOpen;
        if (biomeDropdownOpen) {
            int visibleH = Math.max(1, dropH - 6);
            int maxScroll = Math.max(0, overworldBiomes.size() * DROPDOWN_ROW_H - visibleH);
            int targetScroll = selectedBiomeIndex * DROPDOWN_ROW_H - visibleH / 2 + DROPDOWN_ROW_H / 2;
            biomeDropdownScroll = Mth.clamp(targetScroll, 0, maxScroll);
        }
        if (biomeLabelButton != null) {
            biomeLabelButton.setMessage(Component.literal(currentBiomeButtonLabel()));
        }
    }

    private void rebuildExpandedInputs() {
        for (int i = 0; i < boundBoxes.length; i++) {
            if (boundBoxes[i] != null) {
                removeWidget(boundBoxes[i]);
                boundBoxes[i] = null;
            }
        }
        if (expandedToggleFilterBtn != null) { removeWidget(expandedToggleFilterBtn); expandedToggleFilterBtn = null; }
        if (expandedSoloBtn != null) { removeWidget(expandedSoloBtn); expandedSoloBtn = null; }
        if (expandedResetBtn != null) { removeWidget(expandedResetBtn); expandedResetBtn = null; }

        if (modalMode != ModalMode.NONE) {
            return;
        }
        if (expandedFilterIndex < 0 || expandedFilterIndex >= filters.size()) {
            return;
        }
        EditableOreFilter filter = filters.get(expandedFilterIndex);
        if (!filter.matchesSearch(oreSearchQuery)) {
            return;
        }

        int bodyTop = computeExpandedBodyTopY();
        if (bodyTop < listTopY - ACCORDION_BODY_H || bodyTop > listBottomY) {
            return;
        }

        int innerX = rightX + INNER_PAD * 2;
        int innerW = oreListRowWidth() - INNER_PAD * 2;

        int btnY = bodyTop + 5;
        int btnGap = 4;
        int b1W = Math.min(68, (innerW - btnGap * 2) / 3);
        int b3W = Math.min(46, (innerW - btnGap * 2) / 4 + 8);
        int b2W = Math.max(58, innerW - b1W - b3W - btnGap * 2);

        expandedToggleFilterBtn = addRenderableWidget(new FlatButton(
                innerX, btnY, b1W, 16,
                Component.literal(filter.isFilterEnabled() ? "Filter: ON" : "Filter: OFF"),
                btn -> {
                    filter.setFilterEnabled(!filter.isFilterEnabled());
                    btn.setMessage(Component.literal(filter.isFilterEnabled() ? "Filter: ON" : "Filter: OFF"));
                    resimulateOresOnly();
                }, theme));

        boolean isHighlighted = highlightedFilterIndex == expandedFilterIndex;
        expandedSoloBtn = addRenderableWidget(new FlatButton(
                innerX + b1W + btnGap, btnY, b2W, 16,
                Component.literal(isHighlighted ? "Highlight: ON" : "Highlight"),
                btn -> {
                    highlightedFilterIndex = (highlightedFilterIndex == expandedFilterIndex) ? -1 : expandedFilterIndex;
                    btn.setMessage(Component.literal(highlightedFilterIndex == expandedFilterIndex ? "Highlight: ON" : "Highlight"));
                }, theme));

        expandedResetBtn = addRenderableWidget(new FlatButton(
                innerX + b1W + b2W + btnGap * 2, btnY, b3W, 16,
                Component.literal("Reset"),
                btn -> {
                    filter.reset();
                    rebuildExpandedInputs();
                    resimulateOresOnly();
                }, theme));

        double[] values = {
                filter.minTemp(), filter.maxTemp(),
                filter.minHum(), filter.maxHum(),
                filter.minEro(), filter.maxEro(),
                filter.minCon(), filter.maxCon(),
                filter.minRid(), filter.maxRid()
        };
        DoubleConsumer[] setters = {
                filter::setMinTemp, filter::setMaxTemp,
                filter::setMinHum, filter::setMaxHum,
                filter::setMinEro, filter::setMaxEro,
                filter::setMinCon, filter::setMaxCon,
                filter::setMinRid, filter::setMaxRid
        };

        int labelW = 44;
        int boxW = Math.max(40, (innerW - labelW - 14) / 2);
        int minBoxX = innerX + labelW;
        int maxBoxX = minBoxX + boxW + 14;

        for (int row = 0; row < 5; row++) {
            int rowY = bodyTop + 27 + row * 19;
            int minIdx = row * 2;
            int maxIdx = row * 2 + 1;

            boundBoxes[minIdx] = createFloatBox(minBoxX, rowY, boxW, values[minIdx], setters[minIdx]);
            boundBoxes[maxIdx] = createFloatBox(maxBoxX, rowY, boxW, values[maxIdx], setters[maxIdx]);
        }
        updateExpandedWidgetVisibility();
    }

    private EditBox createFloatBox(int x, int y, int width, double initialValue, DoubleConsumer setter) {
        EditBox box = new EditBox(this.font, x, y, width, 16, Component.empty());
        box.setMaxLength(10);
        box.setValue(formatFloat(initialValue));
        final double[] last = { initialValue };
        box.setResponder(text -> {
            try {
                double parsed = Double.parseDouble(text.trim());
                if (Double.isFinite(parsed) && Math.abs(parsed - last[0]) >= 1e-4) {
                    last[0] = parsed;
                    setter.accept(parsed);
                    if (expandedToggleFilterBtn != null) {
                        expandedToggleFilterBtn.setMessage(Component.literal("Filter: ON"));
                    }
                    resimulateOresOnly();
                }
            } catch (NumberFormatException ignored) {
            }
        });
        return addRenderableWidget(box);
    }

    private void updateExpandedWidgetVisibility() {
        int bodyTop = computeExpandedBodyTopY();
        boolean hasExpanded = expandedFilterIndex >= 0 && modalMode == ModalMode.NONE;

        if (expandedToggleFilterBtn != null) {
            int y = bodyTop + 5;
            expandedToggleFilterBtn.setY(y);
            expandedToggleFilterBtn.visible = hasExpanded && y >= listTopY && y + 16 <= listBottomY;
        }
        if (expandedSoloBtn != null) {
            int y = bodyTop + 5;
            expandedSoloBtn.setY(y);
            expandedSoloBtn.visible = hasExpanded && y >= listTopY && y + 16 <= listBottomY;
        }
        if (expandedResetBtn != null) {
            int y = bodyTop + 5;
            expandedResetBtn.setY(y);
            expandedResetBtn.visible = hasExpanded && y >= listTopY && y + 16 <= listBottomY;
        }
        for (int row = 0; row < 5; row++) {
            int rowY = bodyTop + 27 + row * 19;
            boolean vis = hasExpanded && rowY >= listTopY && rowY + 16 <= listBottomY;
            for (int c = 0; c < 2; c++) {
                EditBox box = boundBoxes[row * 2 + c];
                if (box != null) {
                    box.setY(rowY);
                    box.visible = vis;
                }
            }
        }
    }

    private int computeExpandedBodyTopY() {
        int curY = listTopY - oreListScroll;
        for (int i = 0; i < filters.size(); i++) {
            EditableOreFilter f = filters.get(i);
            if (!f.matchesSearch(oreSearchQuery)) continue;
            if (i == expandedFilterIndex) {
                return curY + ACCORDION_HEADER_H;
            }
            curY += ACCORDION_HEADER_H + 3;
        }
        return -1000;
    }

    private void buildModalWidgets() {
        if (modalPackNameBox != null) { removeWidget(modalPackNameBox); modalPackNameBox = null; }
        if (modalPackDescBox != null) { removeWidget(modalPackDescBox); modalPackDescBox = null; }

        if (modalMode == ModalMode.NONE) {
            return;
        }
        int modalW = Math.min(300, this.width - 40);
        int modalH = modalMode == ModalMode.SAVE_NEW ? 140 : 175;
        int mx = (this.width - modalW) / 2;
        int my = (this.height - modalH) / 2;

        if (modalMode == ModalMode.SAVE_NEW) {
            modalPackNameBox = new EditBox(this.font, mx + 12, my + 38, modalW - 24, 18, Component.literal("Datapack Name"));
            modalPackNameBox.setValue("rockandstone_custom");
            addRenderableWidget(modalPackNameBox);

            modalPackDescBox = new EditBox(this.font, mx + 12, my + 76, modalW - 24, 18, Component.literal("Description"));
            modalPackDescBox.setValue("Custom Rock and Stone ore distribution");
            addRenderableWidget(modalPackDescBox);

            addRenderableWidget(new FlatButton(mx + 12, my + modalH - 28, 100, 20, Component.literal("Save & Apply"), btn -> confirmSaveNewDatapack(), theme, true));
            addRenderableWidget(new FlatButton(mx + modalW - 84, my + modalH - 28, 72, 20, Component.translatable("gui.cancel"), btn -> closeModal(), theme));
        } else if (modalMode == ModalMode.LOAD_PACK) {
            int rowY = my + 28;
            int maxRows = Math.min(availablePacks.size(), 5);
            for (int i = 0; i < maxRows; i++) {
                DatapackFilterIO.DatapackEntry entry = availablePacks.get(i);
                addRenderableWidget(new FlatButton(mx + 12, rowY + i * 22, modalW - 24, 18, Component.literal(entry.displayName()), btn -> {
                    try {
                        Map<String, DatapackFilterIO.LoadedFilter> loaded = DatapackFilterIO.loadFromDatapack(entry.path());
                        applyLoadedDatapack(entry, loaded);
                        closeModal();
                    } catch (IOException e) {
                        setStatus("Failed to load: " + e.getMessage(), 0xFFFF8888);
                    }
                }, theme));
            }
            addRenderableWidget(new FlatButton(mx + 12, my + modalH - 28, 92, 20, Component.literal("Open Folder"), btn -> {
                Path dir = ((CreateWorldScreenAccessor) parent).rockandstone$getTempDataPackDir();
                if (dir != null) {
                    Util.getPlatform().openFile(dir.toFile());
                }
            }, theme));
            addRenderableWidget(new FlatButton(mx + modalW - 84, my + modalH - 28, 72, 20, Component.translatable("gui.cancel"), btn -> closeModal(), theme));
        }
    }

    private void openSaveNewModal() {
        biomeDropdownOpen = false;
        modalMode = ModalMode.SAVE_NEW;
        buildWidgets();
    }

    private void openLoadModal() {
        biomeDropdownOpen = false;
        Path tempDir = ((CreateWorldScreenAccessor) parent).rockandstone$getTempDataPackDir();
        availablePacks = DatapackFilterIO.listWritableDatapacks(tempDir);
        modalMode = ModalMode.LOAD_PACK;
        buildWidgets();
    }

    private void closeModal() {
        modalMode = ModalMode.NONE;
        buildWidgets();
    }

    private void confirmSaveNewDatapack() {
        Path tempDir = ((CreateWorldScreenAccessor) parent).rockandstone$getTempDataPackDir();
        if (tempDir == null) {
            setStatus("Temp datapack folder unavailable", 0xFFFF8888);
            return;
        }
        String name = modalPackNameBox != null ? modalPackNameBox.getValue() : "rockandstone_custom";
        String desc = modalPackDescBox != null ? modalPackDescBox.getValue() : "";
        try {
            Path created = DatapackFilterIO.saveAsNewDatapack(tempDir, name, desc, filters, registryAccess);
            String fileName = created.getFileName().toString();
            this.activeDatapack = new DatapackFilterIO.DatapackEntry("file/" + fileName, fileName, created, false);
            applyDatapackToCreateWorldScreen(activeDatapack.id());
            closeModal();
            setStatus("Saved & enabled datapack: " + fileName, 0xFFA5E8A0);
        } catch (IOException e) {
            RockAndStone.LOGGER.error("Failed to save new datapack", e);
            setStatus("Save failed: " + e.getMessage(), 0xFFFF8888);
        }
    }

    private void overwriteActiveDatapack() {
        if (activeDatapack == null) {
            setStatus("No writable datapack loaded - use Save as New", 0xFFFFCC80);
            return;
        }
        try {
            DatapackFilterIO.overwriteDatapack(activeDatapack.path(), filters, registryAccess);
            applyDatapackToCreateWorldScreen(activeDatapack.id());
            setStatus("Overwrote datapack: " + activeDatapack.displayName(), 0xFFA5E8A0);
        } catch (IOException e) {
            RockAndStone.LOGGER.error("Failed to overwrite datapack", e);
            setStatus("Overwrite failed: " + e.getMessage(), 0xFFFF8888);
        }
    }

    private void applyDatapackToCreateWorldScreen(String packIdToEnable) {
        CreateWorldScreenAccessor accessor = (CreateWorldScreenAccessor) parent;
        WorldDataConfiguration dataConfig = parent.getUiState().getSettings().dataConfiguration();
        Pair<Path, PackRepository> pair = accessor.rockandstone$getDataPackSelectionSettings(dataConfig);
        if (pair == null || pair.getSecond() == null) {
            return;
        }
        PackRepository repo = pair.getSecond();
        repo.reload();
        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        if (!selected.contains(packIdToEnable) && repo.getPack(packIdToEnable) != null) {
            selected.add(packIdToEnable);
        }
        repo.setSelected(selected);
        accessor.rockandstone$tryApplyNewDataPacks(repo, false, ignored -> {});
    }

    private void stepBiome(int delta) {
        if (overworldBiomes.isEmpty()) return;
        int next = (selectedBiomeIndex + delta + overworldBiomes.size()) % overworldBiomes.size();
        selectBiome(next);
    }

    private void selectBiome(int index) {
        if (index < 0 || index >= overworldBiomes.size()) return;
        this.selectedBiomeIndex = index;
        this.chunkAttemptOffset = 0;
        this.biomeDropdownOpen = false;
        if (biomeLabelButton != null) {
            biomeLabelButton.setMessage(Component.literal(currentBiomeButtonLabel()));
        }
        triggerBiomeChunkSearch();
    }

    private void triggerBiomeChunkSearch() {
        if (overworldBiomes.isEmpty() || simulator == null) return;
        int gen = searchGeneration.incrementAndGet();
        ResourceKey<Biome> targetBiome = overworldBiomes.get(selectedBiomeIndex);
        int attempt = this.chunkAttemptOffset;
        this.loadingChunk = true;

        CompletableFuture.supplyAsync(() -> sampleBiomeSync(targetBiome, attempt, gen), Util.backgroundExecutor()).thenAcceptAsync(result -> {
            if (result == null || searchGeneration.get() != gen) {
                return;
            }
            this.cachedPrimaryTerrain = result.getFirst();
            this.cachedSampleTerrains = result.getSecond();
            this.loadingChunk = false;
            resimulateOresOnly();
        }, Minecraft.getInstance());
    }

    private @Nullable Pair<ChunkOreSimulator.CachedTerrain, List<ChunkOreSimulator.CachedTerrain>> sampleBiomeSync(
            ResourceKey<Biome> targetBiome, int attempt, int gen
    ) {
        synchronized (simulatorLock) {
            if (searchGeneration.get() != gen) return null;
            BiomeChunkFinder.SearchResult search = biomeFinder.findRepresentativeChunks(targetBiome, attempt, () -> searchGeneration.get() != gen);
            if (searchGeneration.get() != gen) return null;
            ChunkOreSimulator.CachedTerrain primary = simulator.buildBaseTerrain(search.representativeChunk(), search.syntheticFallback(), true);
            List<ChunkOreSimulator.CachedTerrain> all = new ArrayList<>();
            all.add(primary);
            for (ChunkPos cp : search.sampleChunks()) {
                if (searchGeneration.get() != gen) return null;
                if (!cp.equals(search.representativeChunk()) && all.size() < 5) {
                    all.add(simulator.buildBaseTerrain(cp, search.syntheticFallback(), false));
                }
            }
            return new Pair<>(primary, all);
        }
    }

    private void resimulateOresOnly() {
        if (simulator == null || cachedPrimaryTerrain == null) {
            return;
        }
        synchronized (simulatorLock) {
            this.currentSample = simulator.simulate(cachedPrimaryTerrain, cachedSampleTerrains, filters);
        }
    }

    //? if >=1.21 {
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }
    //?} else {
    /*@Override
    public void renderBackground(GuiGraphics graphics) {
    }
    *///?}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        GuiCompat.fillGradient(graphics, 0, 0, this.width, this.height, theme.backdropTop, theme.backdropBottom);

        GuiCompat.fill(graphics, 0, 0, this.width, HEADER_H, theme.barBackground);
        GuiCompat.hLine(graphics, 0, this.width, HEADER_H - 1, theme.barBorder);
        GuiCompat.drawString(graphics, this.font, this.title, OUTER_PAD, 5, theme.textPrimary, true);

        String packBadge = activeDatapack != null ? ("Pack: " + activeDatapack.displayName()) : "Pack: Built-in Defaults";
        GuiCompat.drawString(graphics, this.font, packBadge, OUTER_PAD, 17, theme.textMuted, false);

        List<Component> viewportTooltip = viewport.render(
                graphics, this.font, theme,
                viewX, viewY, viewW, viewH,
                biomeDropdownOpen ? -1 : mouseX, biomeDropdownOpen ? -1 : mouseY,
                currentSample,
                filters,
                highlightedFilterIndex,
                loadingChunk
        );

        GuiCompat.fill(graphics, rightX, rightY, rightX + rightW, rightY + rightH, theme.panelBackground);
        GuiCompat.renderOutline(graphics, rightX, rightY, rightW, rightH, theme.panelBorder);
        List<Component> accordionTooltip = renderOreAccordionList(graphics, mouseX, mouseY);

        int footerTop = this.height - FOOTER_H;
        GuiCompat.fill(graphics, 0, footerTop, this.width, this.height, theme.barBackground);
        GuiCompat.hLine(graphics, 0, this.width, footerTop, theme.barBorder);

        if (statusMessage != null && System.currentTimeMillis() < statusExpiresAtMs) {
            int statusX = OUTER_PAD + 104 + GAP + 96 + GAP + 74 + GAP + 4;
            GuiCompat.drawString(graphics, this.font, statusMessage, statusX, footerTop + (FOOTER_H - 8) / 2, statusColor, false);
        }

        if (modalMode != ModalMode.NONE) {
            renderModalFrame(graphics);
        }

        super.render(graphics, mouseX, mouseY, partialTick);

        if (biomeDropdownOpen && modalMode == ModalMode.NONE) {
            GuiCompat.flush(graphics);
            graphics.pose().pushPose();
            graphics.pose().translate(0.0f, 0.0f, 200.0f);
            renderBiomeDropdown(graphics, mouseX, mouseY);
            GuiCompat.flush(graphics);
            graphics.pose().popPose();
        }

        List<Component> activeTooltip = (viewportTooltip != null && !viewportTooltip.isEmpty())
                ? viewportTooltip
                : accordionTooltip;
        if (!biomeDropdownOpen && modalMode == ModalMode.NONE && activeTooltip != null && !activeTooltip.isEmpty()) {
            GuiCompat.renderComponentTooltip(graphics, this.font, activeTooltip, mouseX, mouseY);
        }
    }

    private void renderBiomeDropdown(GuiGraphics graphics, int mouseX, int mouseY) {
        GuiCompat.fill(graphics, dropX, dropY, dropX + dropW, dropY + dropH, theme.dropdownBackground);
        GuiCompat.renderOutline(graphics, dropX, dropY, dropW, dropH, theme.dropdownBorder);

        int innerTop = dropY + 3;
        int innerBottom = dropY + dropH - 3;
        PreviewScrollbar.Metrics sb = computeBiomeScrollbar();
        int rowX = dropX + 3;
        int rowW = dropW - 6 - (sb != null ? PreviewScrollbar.WIDTH + PreviewScrollbar.GAP : 0);

        GuiCompat.enableScissor(graphics, dropX + 1, innerTop, dropX + dropW - 1, innerBottom);

        for (int i = 0; i < overworldBiomes.size(); i++) {
            int ry = innerTop + i * DROPDOWN_ROW_H - biomeDropdownScroll;
            if (ry + DROPDOWN_ROW_H < innerTop || ry > innerBottom) continue;

            boolean selected = (i == selectedBiomeIndex);
            boolean hovered = !biomeScrollbar.isDragging() && mouseX >= rowX && mouseX < rowX + rowW
                    && mouseY >= Math.max(ry, innerTop) && mouseY < Math.min(ry + DROPDOWN_ROW_H, innerBottom);

            if (selected) {
                GuiCompat.fill(graphics, rowX, ry, rowX + rowW, ry + DROPDOWN_ROW_H, theme.dropdownSelected);
            } else if (hovered) {
                GuiCompat.fill(graphics, rowX, ry, rowX + rowW, ry + DROPDOWN_ROW_H, theme.dropdownHover);
            }

            String label = formatBiomeDropdownLabel(overworldBiomes.get(i));
            int maxTextW = Math.max(20, rowW - 8);
            if (this.font.width(label) > maxTextW) {
                label = this.font.plainSubstrByWidth(label, maxTextW - 5) + "..";
            }
            int textColor = selected ? 0xFFFFFFFF : (hovered ? theme.textPrimary : theme.textSecondary);
            GuiCompat.drawString(graphics, this.font, label, rowX + 4, ry + 4, textColor, false);
        }

        GuiCompat.disableScissor(graphics);
        biomeScrollbar.render(graphics, theme, sb, mouseX, mouseY);
    }

    private @Nullable List<Component> renderOreAccordionList(GuiGraphics graphics, int mouseX, int mouseY) {
        clampOreListScroll();
        GuiCompat.enableScissor(graphics, rightX + 1, listTopY, rightX + rightW - 1, listBottomY);

        int curY = listTopY - oreListScroll;
        int rowX = rightX + INNER_PAD;
        int rowW = oreListRowWidth();
        List<Component> hoveredParamTip = null;

        for (int i = 0; i < filters.size(); i++) {
            EditableOreFilter filter = filters.get(i);
            if (!filter.matchesSearch(oreSearchQuery)) continue;

            boolean isExpanded = (i == expandedFilterIndex);
            boolean hovered = modalMode == ModalMode.NONE && !biomeDropdownOpen
                    && mouseX >= rowX && mouseX < rowX + rowW
                    && mouseY >= Math.max(curY, listTopY) && mouseY < Math.min(curY + ACCORDION_HEADER_H, listBottomY);

            int bg = isExpanded ? theme.accordionHeaderExpanded : (hovered ? theme.accordionHeaderHover : theme.accordionHeader);
            GuiCompat.fill(graphics, rowX, curY, rowX + rowW, curY + ACCORDION_HEADER_H, bg);
            GuiCompat.renderOutline(graphics, rowX, curY, rowW, ACCORDION_HEADER_H, isExpanded ? theme.accordionBorderExpanded : theme.subPanelBorder);

            drawChevron(graphics, rowX + 9, curY + ACCORDION_HEADER_H / 2, isExpanded, theme.textMuted);
            GuiCompat.fill(graphics, rowX + 16, curY + 6, rowX + 26, curY + 16, filter.colorArgb());
            GuiCompat.renderOutline(graphics, rowX + 16, curY + 6, 10, 10, 0xAA000000);

            String title = filter.displayName() + (filter.isDirty() ? "*" : "");
            int maxTitleW = Math.max(40, rowW - 88);
            if (this.font.width(title) > maxTitleW) {
                title = this.font.plainSubstrByWidth(title, maxTitleW - 6) + "...";
            }
            GuiCompat.drawString(graphics, this.font, title, rowX + 30, curY + 7, theme.textPrimary, false);

            ChunkOreSample.OreStats st = currentSample != null ? currentSample.stats().get(filter.featurePath()) : null;
            String badge;
            int badgeColor;
            if (!filter.isFilterEnabled()) {
                badge = "Vanilla";
                badgeColor = theme.statusVanilla;
            } else if (st != null && st.climateMatches()) {
                badge = "Spawns";
                badgeColor = theme.statusSpawns;
            } else {
                badge = "Excluded";
                badgeColor = theme.statusExcluded;
            }
            int badgeW = this.font.width(badge);
            GuiCompat.drawString(graphics, this.font, badge, rowX + rowW - badgeW - 6, curY + 7, badgeColor, false);

            curY += ACCORDION_HEADER_H;

            if (isExpanded) {
                GuiCompat.fill(graphics, rowX, curY, rowX + rowW, curY + ACCORDION_BODY_H, theme.accordionBody);
                GuiCompat.fill(graphics, rowX, curY, rowX + 1, curY + ACCORDION_BODY_H, theme.accordionBodyBorder);
                GuiCompat.fill(graphics, rowX + rowW - 1, curY, rowX + rowW, curY + ACCORDION_BODY_H, theme.accordionBodyBorder);
                GuiCompat.fill(graphics, rowX + 1, curY + ACCORDION_BODY_H - 1, rowX + rowW - 1, curY + ACCORDION_BODY_H, theme.accordionBodyBorder);

                String[] labels = {"Temp", "Humid", "Ero", "Cont", "PV"};
                String[] fullNames = {
                        "Temperature",
                        "Humidity (Vegetation)",
                        "Erosion",
                        "Continentalness",
                        "Peaks & Valleys"
                };
                double[] chunkVals = currentSample != null
                        ? new double[]{currentSample.temp(), currentSample.humid(), currentSample.erosion(), currentSample.continentalness(), currentSample.pv()}
                        : new double[]{0, 0, 0, 0, 0};
                double[] mins = {filter.minTemp(), filter.minHum(), filter.minEro(), filter.minCon(), filter.minRid()};
                double[] maxs = {filter.maxTemp(), filter.maxHum(), filter.maxEro(), filter.maxCon(), filter.maxRid()};

                int innerX = rightX + INNER_PAD * 2;
                int labelW = 44;
                int boxW = Math.max(40, (rowW - INNER_PAD * 2 - labelW - 14) / 2);
                int toX = innerX + labelW + boxW + 4;

                for (int r = 0; r < 5; r++) {
                    int ry = curY + 27 + r * 19;
                    boolean inRange = !filter.isFilterEnabled() || (chunkVals[r] >= mins[r] && chunkVals[r] <= maxs[r]);
                    boolean labelHovered = modalMode == ModalMode.NONE && !biomeDropdownOpen
                            && mouseX >= innerX && mouseX < innerX + labelW
                            && mouseY >= Math.max(ry, listTopY) && mouseY < Math.min(ry + 16, listBottomY);
                    int labelColor = labelHovered ? 0xFFFFFFFF : (inRange ? theme.statusSpawns : theme.statusExcluded);
                    GuiCompat.drawString(graphics, this.font, labels[r], innerX, ry + 4, labelColor, false);
                    GuiCompat.drawString(graphics, this.font, "..", toX, ry + 4, theme.textMuted, false);
                    if (labelHovered) {
                        hoveredParamTip = List.of(
                                Component.literal(fullNames[r]).withStyle(s -> s.withColor(theme.textHighlight & 0xFFFFFF)),
                                Component.literal(String.format(Locale.ROOT, "Chunk value: %.3f", chunkVals[r]))
                                        .withStyle(s -> s.withColor((inRange ? theme.statusSpawns : theme.statusExcluded) & 0xFFFFFF))
                        );
                    }
                }

                curY += ACCORDION_BODY_H;
            }
            curY += 3;
        }

        GuiCompat.disableScissor(graphics);
        boolean active = modalMode == ModalMode.NONE && !biomeDropdownOpen;
        oreScrollbar.render(graphics, theme, computeOreScrollbar(), active ? mouseX : -1, active ? mouseY : -1);
        return hoveredParamTip;
    }

    private void renderModalFrame(GuiGraphics graphics) {
        GuiCompat.fill(graphics, 0, 0, this.width, this.height, theme.modalScrim);
        int modalW = Math.min(300, this.width - 40);
        int modalH = modalMode == ModalMode.SAVE_NEW ? 140 : 175;
        int mx = (this.width - modalW) / 2;
        int my = (this.height - modalH) / 2;

        GuiCompat.fill(graphics, mx, my, mx + modalW, my + modalH, theme.modalBackground);
        GuiCompat.renderOutline(graphics, mx, my, modalW, modalH, theme.modalBorder);

        if (modalMode == ModalMode.SAVE_NEW) {
            GuiCompat.drawString(graphics, this.font, "Save as New Datapack", mx + 12, my + 10, theme.textPrimary, true);
            GuiCompat.drawString(graphics, this.font, "Pack Folder Name:", mx + 12, my + 26, theme.textMuted, false);
            GuiCompat.drawString(graphics, this.font, "Description:", mx + 12, my + 64, theme.textMuted, false);
        } else if (modalMode == ModalMode.LOAD_PACK) {
            GuiCompat.drawString(graphics, this.font, "Load Datapack", mx + 12, my + 10, theme.textPrimary, true);
            if (availablePacks.isEmpty()) {
                GuiCompat.drawCenteredString(graphics, this.font, "No custom datapacks found in temp folder.",
                        mx + modalW / 2, my + 74, theme.textMuted);
            }
        }
    }

    @Override
    protected boolean onMouseClick(MouseInput input, BooleanSupplier next) {
        if (modalMode != ModalMode.NONE) {
            return next.getAsBoolean();
        }
        double mx = input.x();
        double my = input.y();

        if (biomeDropdownOpen) {
            if (input.button() == 0 && mx >= dropX && mx < dropX + dropW && my >= dropY && my < dropY + dropH) {
                PreviewScrollbar.Metrics sb = computeBiomeScrollbar();
                if (biomeScrollbar.handleClick(mx, my, sb, s -> biomeDropdownScroll = s)) return true;
                int innerTop = dropY + 3, innerBottom = dropY + dropH - 3;
                int rowX = dropX + 3, rowW = dropW - 6 - (sb != null ? PreviewScrollbar.WIDTH + PreviewScrollbar.GAP : 0);
                if (mx >= rowX && mx < rowX + rowW && my >= innerTop && my < innerBottom) {
                    int idx = (int) ((my - innerTop + biomeDropdownScroll) / DROPDOWN_ROW_H);
                    if (idx >= 0 && idx < overworldBiomes.size()) {
                        selectBiome(idx);
                        return true;
                    }
                }
                return true;
            }

            if (biomeLabelButton != null && biomeLabelButton.isMouseOver(mx, my)) {
                return next.getAsBoolean();
            }

            biomeDropdownOpen = false;
            if (biomeLabelButton != null) {
                biomeLabelButton.setMessage(Component.literal(currentBiomeButtonLabel()));
            }
            return true;
        }

        if (input.button() == 0 && mx >= viewX && mx < viewX + viewW && my >= viewY && my < viewY + viewH) {
            if (resetViewButton != null && resetViewButton.isMouseOver(mx, my)) {
                return next.getAsBoolean();
            }
            if (viewport.isOverBottomBar(my, viewY, viewW, viewH)) {
                return next.getAsBoolean();
            }
            if (viewport.handleClick(mx, my, filters)) {
                return true;
            }
            if (!viewport.isOverLeftPanel(mx, my, viewX, viewY, viewW, viewH)) {
                draggingViewport = true;
            }
            return true;
        }

        if (input.button() == 1 && mx >= viewX && mx < viewX + viewW && my >= viewY && my < viewY + viewH
                && !viewport.isOverBottomBar(my, viewY, viewW, viewH) && !viewport.isOverLeftPanel(mx, my, viewX, viewY, viewW, viewH)
                && (resetViewButton == null || !resetViewButton.isMouseOver(mx, my))) {
            panningViewport = true;
            return true;
        }

        if (input.button() == 0 && mx >= rightX && mx < rightX + rightW && my >= listTopY && my < listBottomY
                && oreScrollbar.handleClick(mx, my, computeOreScrollbar(), s -> { oreListScroll = s; updateExpandedWidgetVisibility(); })) {
            return true;
        }

        if (input.button() == 0 && mx >= rightX + INNER_PAD && mx < rightX + INNER_PAD + oreListRowWidth() && my >= listTopY && my < listBottomY) {
            int curY = listTopY - oreListScroll;
            for (int i = 0; i < filters.size(); i++) {
                EditableOreFilter filter = filters.get(i);
                if (!filter.matchesSearch(oreSearchQuery)) continue;

                if (my >= curY && my < curY + ACCORDION_HEADER_H) {
                    expandedFilterIndex = (expandedFilterIndex == i) ? -1 : i;
                    clampOreListScroll();
                    rebuildExpandedInputs();
                    return true;
                }
                curY += ACCORDION_HEADER_H;
                if (i == expandedFilterIndex) {
                    curY += ACCORDION_BODY_H;
                }
                curY += 3;
            }
        }

        return next.getAsBoolean();
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingViewport = false;
        panningViewport = false;
        biomeScrollbar.release();
        oreScrollbar.release();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean onMouseDrag(MouseInput input, double dragX, double dragY, BooleanSupplier next) {
        if (modalMode == ModalMode.NONE) {
            if (biomeDropdownOpen && biomeScrollbar.handleDrag(input.y(), computeBiomeScrollbar(), s -> biomeDropdownScroll = s)) return true;
            if (!biomeDropdownOpen && oreScrollbar.handleDrag(input.y(), computeOreScrollbar(), s -> { oreListScroll = s; updateExpandedWidgetVisibility(); })) return true;
            if (panningViewport && !biomeDropdownOpen) { viewport.onPanY(dragY); return true; }
            if (draggingViewport && !biomeDropdownOpen) { viewport.onDrag(dragX, dragY); return true; }
        }
        return next.getAsBoolean();
    }

    @Override
    protected boolean onMouseScroll(double x, double y, double scrollX, double scrollY, BooleanSupplier next) {
        if (modalMode != ModalMode.NONE) {
            return false;
        }
        if (biomeDropdownOpen && x >= dropX && x < dropX + dropW && y >= dropY && y < dropY + dropH) {
            int visibleH = Math.max(1, dropH - 6);
            int maxScroll = Math.max(0, overworldBiomes.size() * DROPDOWN_ROW_H - visibleH);
            biomeDropdownScroll = Mth.clamp(biomeDropdownScroll - (int) Math.round(scrollY * DROPDOWN_ROW_H * 2.0), 0, maxScroll);
            return true;
        }
        if (x >= viewX && x < viewX + viewW && y >= viewY && y < viewY + viewH) {
            if (!viewport.isOverLeftPanel(x, y, viewX, viewY, viewW, viewH) && !viewport.isOverBottomBar(y, viewY, viewW, viewH)) {
                viewport.onScroll(scrollY);
            }
            return true;
        }
        if (x >= rightX && x < rightX + rightW && y >= listTopY && y < listBottomY) {
            int maxScroll = Math.max(0, computeTotalAccordionHeight() - (listBottomY - listTopY));
            oreListScroll = Mth.clamp(oreListScroll - (int) Math.round(scrollY * 18.0), 0, maxScroll);
            updateExpandedWidgetVisibility();
            return true;
        }
        return next.getAsBoolean();
    }

    @Override
    protected boolean onKeyPress(KeyInput input, BooleanSupplier next) {
        if ((input.key() == 257 || input.key() == 335) && searchBox != null && searchBox.isFocused()) {
            String normalized = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
            if ("we're rich!".equals(normalized) || "we're rich".equals(normalized)
                    || "were rich!".equals(normalized) || "were rich".equals(normalized)) {
                viewport.triggerGoldRain();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.15f));
                setStatus("We're rich!", 0xFFFCEE4B);
                searchBox.setValue("");
                return true;
            }
        }
        if (input.key() == 256) {
            if (biomeDropdownOpen) {
                biomeDropdownOpen = false;
                if (biomeLabelButton != null) {
                    biomeLabelButton.setMessage(Component.literal(currentBiomeButtonLabel()));
                }
                return true;
            }
            if (modalMode != ModalMode.NONE) {
                closeModal();
                return true;
            }
        }
        return next.getAsBoolean();
    }

    @Override
    public void onClose() {
        searchGeneration.incrementAndGet();
        Minecraft.getInstance().setScreen(parent);
    }

    private int computeTotalAccordionHeight() {
        int total = 0;
        for (int i = 0; i < filters.size(); i++) {
            if (!filters.get(i).matchesSearch(oreSearchQuery)) continue;
            total += ACCORDION_HEADER_H + 3;
            if (i == expandedFilterIndex) {
                total += ACCORDION_BODY_H;
            }
        }
        return total;
    }

    private int oreListRowWidth() {
        return rightW - INNER_PAD * 2 - (computeOreScrollbar() != null ? PreviewScrollbar.WIDTH + PreviewScrollbar.GAP : 0);
    }

    private void clampOreListScroll() {
        oreListScroll = Mth.clamp(oreListScroll, 0, Math.max(0, computeTotalAccordionHeight() - Math.max(1, listBottomY - listTopY)));
    }

    private @Nullable PreviewScrollbar.Metrics computeBiomeScrollbar() {
        return biomeScrollbar.compute(dropX + dropW - 3 - PreviewScrollbar.WIDTH, dropY + 3, dropY + dropH - 3, overworldBiomes.size() * DROPDOWN_ROW_H, biomeDropdownScroll);
    }

    private @Nullable PreviewScrollbar.Metrics computeOreScrollbar() {
        return oreScrollbar.compute(rightX + rightW - INNER_PAD - PreviewScrollbar.WIDTH, listTopY, listBottomY, computeTotalAccordionHeight(), oreListScroll);
    }

    private static void drawChevron(GuiGraphics g, int cx, int cy, boolean expanded, int color) {
        int[] xs = expanded ? new int[]{-2, -1, 0, 1, 2} : new int[]{-1, 0, 1, 0, -1};
        int[] ys = expanded ? new int[]{-1, 0, 1, 0, -1} : new int[]{-2, -1, 0, 1, 2};
        for (int i = 0; i < 5; i++) {
            GuiCompat.fill(g, cx + xs[i], cy + ys[i], cx + xs[i] + 1, cy + ys[i] + 1, color);
        }
    }

    private String currentBiomeButtonLabel() {
        if (overworldBiomes.isEmpty()) return "No Biomes";
        return formatBiomeDropdownLabel(overworldBiomes.get(selectedBiomeIndex));
    }

    private static String formatBiomeDropdownLabel(ResourceKey<Biome> key) {
        ResourceLocation id = RegistryCompat.keyLocation(key);
        String shortName = formatBiomeShortName(key);
        if ("minecraft".equals(id.getNamespace())) {
            return shortName;
        }
        return shortName + " (" + id.getNamespace() + ")";
    }

    private static String formatBiomeShortName(ResourceKey<Biome> key) {
        String path = RegistryCompat.keyLocation(key).getPath();
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static String formatFloat(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-4) {
            return String.format(Locale.ROOT, "%.1f", v);
        }
        return String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "").replaceAll("\\.$", ".0");
    }

    private void setStatus(String message, int color) {
        this.statusMessage = message;
        this.statusColor = color;
        this.statusExpiresAtMs = System.currentTimeMillis() + 6000L;
    }
}
