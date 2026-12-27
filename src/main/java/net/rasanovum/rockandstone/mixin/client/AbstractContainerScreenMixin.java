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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin extends Screen {
    @Shadow @Nullable protected Slot hoveredSlot;
    protected AbstractContainerScreenMixin(Component title) { super(title); }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void rockandstone$inspectCoreSampleOnF(int key, int scan, int mods, CallbackInfoReturnable<Boolean> cir) {
        if (key != GLFW.GLFW_KEY_F || this.getFocused() instanceof EditBox || hoveredSlot == null || !hoveredSlot.hasItem()) return;
        if (!(hoveredSlot.getItem().getItem() instanceof CoreItems.Sample)) return;
        CoreSampleData data = CoreSampleData.read(hoveredSlot.getItem());
        if (data != null) { Minecraft.getInstance().setScreen(new CoreSampleBookScreen(this, data)); cir.setReturnValue(true); }
    }
}
