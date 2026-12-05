package com.industrialcrops.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * Shared Create-style world outline used by placement previews, target locks and
 * any future in-world selection boxes.
 */
public final class WorldVolumeOutlineRenderer {
    public static final int SKY_BLUE = 0x66CCFF;
    public static final int INVALID_RED = 0xFF4545;

    private static final double LINE_WIDTH = 1.0D / 16.0D;
    private static final double SURFACE_OFFSET = 1.0D / 128.0D;
    private static final float ALPHA = 0.88F;

    public enum Status {
        NORMAL(SKY_BLUE),
        INVALID(INVALID_RED);

        private final float red;
        private final float green;
        private final float blue;

        Status(int color) {
            this.red = ((color >> 16) & 0xFF) / 255.0F;
            this.green = ((color >> 8) & 0xFF) / 255.0F;
            this.blue = (color & 0xFF) / 255.0F;
        }
    }

    private WorldVolumeOutlineRenderer() {}

    public static RenderType renderType() {
        return RenderType.debugFilledBox();
    }

    public static void renderBlock(
            PoseStack poseStack,
            MultiBufferSource buffers,
            BlockPos pos,
            Status status
    ) {
        renderBox(poseStack, buffers,
                pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1.0D, pos.getY() + 1.0D, pos.getZ() + 1.0D,
                status);
    }

    public static void renderBox(
            PoseStack poseStack,
            MultiBufferSource buffers,
            AABB bounds,
            Status status
    ) {
        renderBox(poseStack, buffers,
                bounds.minX, bounds.minY, bounds.minZ,
                bounds.maxX, bounds.maxY, bounds.maxZ,
                status);
    }

    public static void renderBox(
            PoseStack poseStack,
            MultiBufferSource buffers,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ,
            Status status
    ) {
        VertexConsumer vertices = buffers.getBuffer(renderType());
        double x0 = minX - SURFACE_OFFSET;
        double y0 = minY - SURFACE_OFFSET;
        double z0 = minZ - SURFACE_OFFSET;
        double x1 = maxX + SURFACE_OFFSET;
        double y1 = maxY + SURFACE_OFFSET;
        double z1 = maxZ + SURFACE_OFFSET;
        float red = status.red;
        float green = status.green;
        float blue = status.blue;
        double halfWidth = LINE_WIDTH * 0.5D;

        for (int yi = 0; yi < 2; yi++) {
            double y = yi == 0 ? y0 : y1;
            for (int zi = 0; zi < 2; zi++) {
                double z = zi == 0 ? z0 : z1;
                addEdge(poseStack, vertices,
                        x0 - halfWidth, y - halfWidth, z - halfWidth,
                        x1 + halfWidth, y + halfWidth, z + halfWidth,
                        red, green, blue);
            }
        }
        for (int xi = 0; xi < 2; xi++) {
            double x = xi == 0 ? x0 : x1;
            for (int zi = 0; zi < 2; zi++) {
                double z = zi == 0 ? z0 : z1;
                addEdge(poseStack, vertices,
                        x - halfWidth, y0 - halfWidth, z - halfWidth,
                        x + halfWidth, y1 + halfWidth, z + halfWidth,
                        red, green, blue);
            }
        }
        for (int xi = 0; xi < 2; xi++) {
            double x = xi == 0 ? x0 : x1;
            for (int yi = 0; yi < 2; yi++) {
                double y = yi == 0 ? y0 : y1;
                addEdge(poseStack, vertices,
                        x - halfWidth, y - halfWidth, z0 - halfWidth,
                        x + halfWidth, y + halfWidth, z1 + halfWidth,
                        red, green, blue);
            }
        }
    }

    private static void addEdge(
            PoseStack poseStack,
            VertexConsumer vertices,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ,
            float red,
            float green,
            float blue
    ) {
        LevelRenderer.addChainedFilledBoxVertices(
                poseStack, vertices,
                minX, minY, minZ,
                maxX, maxY, maxZ,
                red, green, blue, ALPHA
        );
    }
}
