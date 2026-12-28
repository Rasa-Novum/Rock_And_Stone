package net.rasanovum.rockandstone.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rosetta.event.*;
import net.rasanovum.rosetta.util.*;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.*;
import java.util.function.Supplier;

public final class ChunkBorderOverlayRenderer {
    private static final float SIDE_H = 0.35f, ALPHA = 0.20f;
    private static final int[][] DIRS = {{-1,0, 0,0, 0,1}, {1,0, 1,1, 1,0}, {0,-1, 1,0, 0,0}, {0,1, 0,1, 1,1}};
    private static final List<Supplier<? extends Item>> TRIGGERS = new ArrayList<>();
    private static volatile @Nullable ShaderInstance shader;
    private static boolean initialized;

    public static void addTrigger(Supplier<? extends Item> item) { TRIGGERS.add(item); }

    public static void initialize() {
        if (initialized) return;
        initialized = true;
        addTrigger(RockAndStone.CORE_DRILL::get);
        ClientShaderHooks.register(r -> r.register(RegistryCompat.getLocation(RockAndStone.MOD_ID, "chunk_border_overlay"),
                DefaultVertexFormat.POSITION_TEX_COLOR, s -> shader = s));
        ClientRenderHooks.register(new ClientRenderHooks.Callbacks() {
            @Override public void renderWorld(PoseStack ps, ClientLevel lvl, Player p, float dt, Frustum f) { render(ps, lvl, p); }
        });
    }

    private static boolean isHoldingTrigger(Player p) {
        for (Supplier<? extends Item> s : TRIGGERS) {
            Item it = s.get();
            if (p.getMainHandItem().is(it) || p.getOffhandItem().is(it)) return true;
        }
        return false;
    }

    private static void render(PoseStack ps, ClientLevel level, Player player) {
        ShaderInstance sh = shader;
        if (sh == null || !isHoldingTrigger(player)) return;

        Vec3 cam = ClientCompat.cameraPosition(ClientCompat.mainCamera(Minecraft.getInstance()));
        int minX = SectionPos.blockToSectionCoord(player.getBlockX()) << 4, minZ = SectionPos.blockToSectionCoord(player.getBlockZ()) << 4;
        int topY = Math.min(WorldCompat.maxBuildHeight(level) - 1, player.getBlockY() + 10), botY = Math.max(WorldCompat.minBuildHeight(level), player.getBlockY() - 12);
        double[][] hs = new double[18][18];
        BlockPos.MutableBlockPos cur = new BlockPos.MutableBlockPos(), up = new BlockPos.MutableBlockPos();
        for (int gz = 0; gz < 18; gz++) for (int gx = 0; gx < 18; gx++)
            hs[gz][gx] = findSurfaceY(level, cur, up, minX + gx - 1, minZ + gz - 1, topY, botY, player.getY());

        Matrix4f mat = ps.last().pose();
        //? if >=1.21 {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        //?} else {
        /*Tesselator tess = Tesselator.getInstance(); BufferBuilder buf = tess.getBuilder(); buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        *///?}
        int emitted = 0;
        for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
            double h = hs[lz + 1][lx + 1];
            if (Double.isNaN(h)) continue;
            float x0 = (float) (minX + lx - cam.x), z0 = (float) (minZ + lz - cam.z), ry = (float) (h - cam.y);
            quad(buf, mat, x0, ry, z0, 0, x0, ry, z0 + 1, 0, x0 + 1, ry, z0 + 1, 0, x0 + 1, ry, z0, 0); emitted++;
            for (int[] d : DIRS) {
                double nh = hs[lz + 1 + d[1]][lx + 1 + d[0]];
                if (!Double.isNaN(nh) && h <= nh + 1e-3) continue;
                double drop = Double.isNaN(nh) ? SIDE_H : Math.min(SIDE_H, h - nh);
                if (drop <= 1e-4) continue;
                float u = (float) (drop / SIDE_H), rb = (float) (h - drop - cam.y);
                quad(buf, mat, x0 + d[2], ry, z0 + d[3], 0, x0 + d[2], rb, z0 + d[3], u, x0 + d[4], rb, z0 + d[5], u, x0 + d[4], ry, z0 + d[5], 0); emitted++;
            }
        }
        if (emitted == 0) {
            //? if >=1.21 {
            MeshData e = buf.build(); if (e != null) e.close();
            //?} else {
            /*buf.discard();
            *///?}
            return;
        }
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.enableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableCull(); RenderSystem.polygonOffset(-2f, -4f); RenderSystem.enablePolygonOffset(); RenderSystem.setShader(() -> sh);
        try {
            //? if >=1.21 {
            MeshData mesh = buf.build(); if (mesh != null) BufferUploader.drawWithShader(mesh);
            //?} else {
            /*tess.end();
            *///?}
        } finally {
            RenderSystem.disablePolygonOffset(); RenderSystem.polygonOffset(0f, 0f); RenderSystem.depthMask(true); RenderSystem.disableBlend();
        }
    }

    private static double findSurfaceY(ClientLevel lvl, BlockPos.MutableBlockPos cur, BlockPos.MutableBlockPos up, int wx, int wz, int topY, int botY, double py) {
        double bestY = Double.NaN, bestScore = Double.MAX_VALUE;
        for (int y = topY; y >= botY; y--) {
            BlockState st = lvl.getBlockState(cur.set(wx, y, wz));
            VoxelShape sh = st.isAir() ? Shapes.empty() : st.getCollisionShape(lvl, cur);
            if (sh.isEmpty()) continue;
            if (sh != Shapes.block()) { AABB b = sh.bounds(); if (b.maxX - b.minX < 0.5 || b.maxZ - b.minZ < 0.5) continue; }
            double my = sh == Shapes.block() ? 1.0 : sh.max(Direction.Axis.Y);
            if (my <= 0.0) continue;
            if (my > 0.999) {
                BlockState ab = lvl.getBlockState(up.set(wx, y + 1, wz));
                VoxelShape ash = ab.isAir() ? Shapes.empty() : ab.getCollisionShape(lvl, up);
                if (ash == Shapes.block() || (!ash.isEmpty() && ash.toAabbs().stream().anyMatch(b -> b.minY <= 0.001 && b.maxX - b.minX >= 0.85 && b.maxZ - b.minZ >= 0.85))) continue;
            }
            double top = y + my, sc = Math.abs(top - py) + (top > py + 3.0 ? 4.0 : 0.0);
            if (sc < bestScore) { bestScore = sc; bestY = top; }
        }
        return bestY;
    }

    private static void quad(BufferBuilder b, Matrix4f m, float x0, float y0, float z0, float u0, float x1, float y1, float z1, float u1,
                             float x2, float y2, float z2, float u2, float x3, float y3, float z3, float u3) {
        vtx(b, m, x0, y0, z0, u0); vtx(b, m, x1, y1, z1, u1); vtx(b, m, x2, y2, z2, u2); vtx(b, m, x3, y3, z3, u3);
    }

    private static void vtx(BufferBuilder b, Matrix4f m, float x, float y, float z, float u) {
        //? if >=1.21 {
        b.addVertex(m, x, y, z).setUv(u, 0f).setColor(1f, 1f, 1f, ALPHA);
        //?} else {
        /*b.vertex(m, x, y, z).uv(u, 0f).color(1f, 1f, 1f, ALPHA).endVertex();
        *///?}
    }
}
