package net.rasanovum.rockandstone.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.rasanovum.rockandstone.*;
import net.rasanovum.rockandstone.client.CoreSampleClient;
import net.rasanovum.rosetta.loaders.Platform;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class CoreItems {
    private abstract static class TooltipItem extends Item {
        TooltipItem(Properties props) { super(props); }
        abstract void addTooltip(ItemStack stack, List<Component> tooltip);
        //? if <1.21 {
        /*@Override public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> t, TooltipFlag f) { super.appendHoverText(s, l, t, f); addTooltip(s, t); }
        *///?} else {
        @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> t, TooltipFlag f) { super.appendHoverText(s, c, t, f); addTooltip(s, t); }
        //?}
    }

    public static final class Drill extends TooltipItem {
        public Drill(Properties props) { super(props); }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack held = player.getItemInHand(hand);
            if (!level.isClientSide && level instanceof ServerLevel sl) {
                BlockPos pos = player.blockPosition();
                //? if neoforge {
                if (Platform.INSTANCE.isModLoaded("sable")) {
                    pos = net.rasanovum.rockandstone.compat.sable.SableCompat.projectOut(sl, player.position());
                }
                //?}
                ItemStack sample = CoreSampleData.createSampleStack(sl, pos, pos,
                        RockAndStoneConfig.coreDrillMinYield, RockAndStoneConfig.coreDrillMaxYield);
                if (!player.getInventory().add(sample)) player.drop(sample, false);
                sl.playSound(null, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.8f, 1.05f);
                player.getCooldowns().addCooldown(this, 20);
            }
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
        }

        @Override void addTooltip(ItemStack s, List<Component> t) {
            t.add(Component.translatable("tooltip.rockandstone.core_drill.use").withStyle(ChatFormatting.GRAY));
        }
    }

    public static final class Sample extends TooltipItem {
        public Sample(Properties props) { super(props); }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            CoreSampleData data = CoreSampleData.read(stack);
            if (data == null) return InteractionResultHolder.pass(stack);
            if (level.isClientSide) CoreSampleClient.openBook(data);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override void addTooltip(ItemStack s, List<Component> t) {
            CoreSampleData d = CoreSampleData.read(s);
            if (d == null) { t.add(Component.translatable("tooltip.rockandstone.core_sample.empty").withStyle(ChatFormatting.DARK_GRAY)); return; }
            t.add(CoreSampleClient.formatLocation(d).copy().withStyle(ChatFormatting.GRAY));
            t.add(Component.translatable("tooltip.rockandstone.core_sample.biome", CoreSampleClient.formatId("biome", d.biomeId())).withStyle(ChatFormatting.DARK_AQUA));
            t.add(Component.translatable("tooltip.rockandstone.core_sample.yield", d.sampleYield()).withStyle(ChatFormatting.AQUA));
            t.add(Component.translatable("tooltip.rockandstone.core_sample.inspect").withStyle(ChatFormatting.GOLD));
        }
    }
}
