package net.rasanovum.rockandstone.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.rasanovum.rockandstone.client.preview.ui.CoreSampleBookScreen;
import net.rasanovum.rockandstone.item.CoreItems;
import net.rasanovum.rockandstone.item.CoreSampleData;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin extends Screen {
    @Shadow @Nullable protected Slot hoveredSlot;
    @Unique private boolean rockandstone$suppressCloseOnInspect;

    protected AbstractContainerScreenMixin(Component title) { super(title); }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void rockandstone$inspectCoreSampleOnF(int key, int scan, int mods, CallbackInfoReturnable<Boolean> cir) {
        if (key != GLFW.GLFW_KEY_F || this.getFocused() instanceof EditBox || hoveredSlot == null || !hoveredSlot.hasItem()) return;
        if (!(hoveredSlot.getItem().getItem() instanceof CoreItems.Sample)) return;
        CoreSampleData data = CoreSampleData.read(hoveredSlot.getItem());
        if (data != null) {
            this.rockandstone$suppressCloseOnInspect = true;
            Minecraft.getInstance().setScreen(new CoreSampleBookScreen(this, data));
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "removed", at = @At("HEAD"), cancellable = true)
    private void rockandstone$keepContainerOpenOnInspect(CallbackInfo ci) {
        if (this.rockandstone$suppressCloseOnInspect) {
            this.rockandstone$suppressCloseOnInspect = false;
            ci.cancel();
        }
    }
}
