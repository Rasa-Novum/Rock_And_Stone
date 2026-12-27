package net.rasanovum.rockandstone.mixin.client;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.nio.file.Path;
import java.util.function.Consumer;

@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenAccessor {
    @Invoker("getTempDataPackDir")
    Path rockandstone$getTempDataPackDir();

    @Invoker("getDataPackSelectionSettings")
    Pair<Path, PackRepository> rockandstone$getDataPackSelectionSettings(WorldDataConfiguration dataConfiguration);

    @Invoker("tryApplyNewDataPacks")
    void rockandstone$tryApplyNewDataPacks(
            PackRepository packRepository,
            boolean shouldConfirmExperimentalWarning,
            Consumer<WorldDataConfiguration> onCancel
    );
}
