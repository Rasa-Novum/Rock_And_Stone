package net.rasanovum.rockandstone;

import eu.midnightdust.lib.config.MidnightConfig;

public class RockAndStoneConfig extends MidnightConfig {
    public enum PreviewRenderStyle {
        BILLBOARD,
        VOXEL
    }

    @Entry public static boolean doRockAndStoneDebug = false;
    @Entry public static boolean doOreReplacement = true;
    @Entry public static boolean doCreateRnsTerrainFiltering = false;
    @Entry public static boolean doLargeOreDepositsTerrainFiltering = false;
    @Entry public static boolean invertPreviewCamera = false;
    @Entry public static PreviewRenderStyle previewRenderStyle = PreviewRenderStyle.BILLBOARD;
    @Entry(min = 1, max = 100, isSlider = true) public static int coreDrillMinYield = 20;
    @Entry(min = 1, max = 100, isSlider = true) public static int coreDrillMaxYield = 40;
    //? if >=1.21 {
    @Condition(requiredModId = "create")
    //?}
    @Entry(min = 1, max = 100, isSlider = true) public static int mechanicalCoreDrillMinYield = 65;
    //? if >=1.21 {
    @Condition(requiredModId = "create")
    //?}
    @Entry(min = 1, max = 100, isSlider = true) public static int mechanicalCoreDrillMaxYield = 100;
    @Entry(min = 1, max = 100, isSlider = true) public static int coreSampleDetailYield = 70;
    //? if <1.21 {
    /*@Hidden
    *///?} else {
    @Condition(requiredModId = "surfacesamples")
    //?}
    @Entry(min = 0.0, max = 1.0, isSlider = true)
    public static double surfaceSampleFrequency = 0.05;
}
