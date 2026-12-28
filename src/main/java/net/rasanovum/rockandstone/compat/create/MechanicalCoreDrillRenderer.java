package net.rasanovum.rockandstone.compat.create;

import com.mojang.blaze3d.vertex.*;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.rasanovum.rockandstone.client.CoreSampleClient;
import net.rasanovum.rockandstone.item.CoreSampleData;

public class MechanicalCoreDrillRenderer extends KineticBlockEntityRenderer<MechanicalCoreDrillBlockEntity> {
    public MechanicalCoreDrillRenderer(BlockEntityRendererProvider.Context ctx) { super(ctx); }
    @Override public boolean shouldRenderOffScreen(MechanicalCoreDrillBlockEntity be) { return true; }

    @Override
    protected void renderSafe(MechanicalCoreDrillBlockEntity be, float pt, PoseStack ms, MultiBufferSource buf, int light, int overlay) {
        BlockState state = be.getBlockState();
        VertexConsumer vb = buf.getBuffer(RenderType.solid());
        standardKineticRotationTransform(CachedBuffers.partial(AllPartialModels.SHAFTLESS_COGWHEEL, state), be, light).renderInto(ms, vb);

        float angle = be.getSpinAngleRadians(pt), depth = be.getDrillDepth(pt);
        if (CreateCompatClient.DRILL_COLLAR != null)
            CachedBuffers.partial(CreateCompatClient.DRILL_COLLAR, state).rotateCentered(angle, Direction.UP).light(light).renderInto(ms, vb);
        if (CreateCompatClient.DRILL_HEAD != null)
            CachedBuffers.partial(CreateCompatClient.DRILL_HEAD, state).rotateCentered(angle, Direction.UP).translate(0, -depth, 0).light(light).renderInto(ms, buf.getBuffer(RenderType.cutout()));

        float rise = be.getSampleRise(pt);
        ItemStack sample = be.getHeldSample();
        if (rise > 0.001f && !sample.isEmpty()) {
            int sLight = be.getLevel() != null ? LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above()) : light;
            ms.pushPose();
            ms.translate(0.5, 0.35 + rise * 0.65, 0.5);
            CoreSampleClient.renderCorePrism(ms, buf, CoreSampleData.readVisual(sample), sLight, overlay);
            ms.popPose();
        }
    }
}
