package net.rasanovum.rockandstone.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.rasanovum.rockandstone.client.preview.ui.OrePreviewScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin extends Screen {
    @Unique
    private Button rockandstone$previewButton;

    protected CreateWorldScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void rockandstone$addOrePreviewButton(CallbackInfo ci) {
        CreateWorldScreen self = (CreateWorldScreen) (Object) this;
        int btnW = 92;
        int btnX = Math.max(4, this.width - btnW - 6);
        this.rockandstone$previewButton = Button.builder(
                        Component.translatable("screen.rockandstone.open_preview"),
                        button -> Minecraft.getInstance().setScreen(new OrePreviewScreen(self))
                )
                .bounds(btnX, 4, btnW, 20)
                .build();
        this.addRenderableWidget(this.rockandstone$previewButton);
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void rockandstone$repositionOrePreviewButton(CallbackInfo ci) {
        if (this.rockandstone$previewButton != null) {
            this.rockandstone$previewButton.setPosition(Math.max(4, this.width - this.rockandstone$previewButton.getWidth() - 6), 4);
        }
    }
}
