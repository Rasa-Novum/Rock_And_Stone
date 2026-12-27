package net.rasanovum.rockandstone.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.rasanovum.rockandstone.client.preview.ui.OrePreviewScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab")
public abstract class CreateWorldTabMixin extends GridLayoutTab {
    protected CreateWorldTabMixin(Component title) {
        super(title);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void rockandstone$addOrePreviewButton(CreateWorldScreen screen, CallbackInfo ci) {
        Button previewButton = Button.builder(
                        Component.translatable("screen.rockandstone.open_preview"),
                        button -> Minecraft.getInstance().setScreen(new OrePreviewScreen(screen))
                )
                .width(310)
                .build();
        this.layout.addChild(previewButton, 3, 0, 1, 2);
    }
}
