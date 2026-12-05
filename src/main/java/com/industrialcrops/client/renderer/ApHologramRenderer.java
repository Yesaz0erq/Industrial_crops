package com.industrialcrops.client.renderer;

import com.industrialcrops.block.entity.ApControllerBlockEntity;
import com.industrialcrops.machine.ApStructure;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Incremental preview for large structures. Never loads chunks or draws every part at once. */
public final class ApHologramRenderer<T extends ApControllerBlockEntity> implements BlockEntityRenderer<T> {
   private static final int FULL_BRIGHT = 15728880;
   private static final int MAX_GHOSTS = 256;
   private static final int CHECKS_PER_TICK = 256;
   private final BlockRenderDispatcher blocks;
   private final Map<T, Preview> previews = new WeakHashMap<>();
   private final ApStructure.Part[] frameParts = new ApStructure.Part[MAX_GHOSTS];
   private final boolean[] frameObstructed = new boolean[MAX_GHOSTS];

   public ApHologramRenderer(Context context) {
      this.blocks = context.getBlockRenderDispatcher();
   }

   @Override
   public void render(T controller, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
      Level level = controller.getLevel();
      if (level == null || !controller.projection()) {
         this.previews.remove(controller);
         return;
      }
      ApStructure.Layout layout = controller.layout();
      BlockPos origin = controller.getBlockPos();
      Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
      Preview preview = this.previews.get(controller);
      if (preview == null || preview.layout != layout) {
         preview = new Preview(layout, origin, camera);
         this.previews.put(controller, preview);
      }
      preview.update(level, camera);
      float pulse = 0.5F + 0.5F * Mth.sin((level.getGameTime() + partialTick) * 0.12F);
      int alpha = (int)(95.0F + 60.0F * pulse);

      // Selection is cached and bounded. Recheck only visible entries, so newly placed blocks disappear immediately.
      int drawn = 0;
      boolean hasGhostModels = false;
      for (int i = 0; i < preview.visibleCount && drawn < MAX_GHOSTS; i++) {
         ApStructure.Part part = preview.visible[i];
         BlockPos partPos = part.pos();
         if (!level.hasChunkAt(partPos)) continue;
         BlockState current = level.getBlockState(partPos);
         if (part.matchesState(level, current)) continue;
         boolean obstructed = part.category() == ApStructure.Category.CLEARANCE || (!current.isAir() && !current.canBeReplaced());
         this.frameParts[drawn] = part;
         this.frameObstructed[drawn] = obstructed;
         if (!obstructed && part.example().getRenderShape() == RenderShape.MODEL) {
            hasGhostModels = true;
         }
         drawn++;
      }

      int originX = origin.getX();
      int originY = origin.getY();
      int originZ = origin.getZ();

      // Pass 1: batch all translucent ghost blocks on a single VertexConsumer.
      if (hasGhostModels) {
         GhostConsumer ghostConsumer = new GhostConsumer(buffers.getBuffer(Sheets.translucentCullBlockSheet()), alpha);
         MultiBufferSource ghosts = ignored -> ghostConsumer;
         float scale = 0.86F + 0.04F * pulse;
         for (int i = 0; i < drawn; i++) {
            if (this.frameObstructed[i]) continue;
            ApStructure.Part part = this.frameParts[i];
            BlockState example = part.example();
            if (example.getRenderShape() != RenderShape.MODEL) continue;
            BlockPos partPos = part.pos();
            double x = partPos.getX() - originX;
            double y = partPos.getY() - originY;
            double z = partPos.getZ() - originZ;
            poses.pushPose();
            poses.translate(x + 0.5, y + 0.5, z + 0.5);
            poses.scale(scale, scale, scale);
            poses.translate(-0.5, -0.5, -0.5);
            this.blocks.renderSingleBlock(example, poses, ghosts, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poses.popPose();
         }
      }

      // Pass 2: batch all line boxes and the outer structure outline together.
      VertexConsumer lines = buffers.getBuffer(RenderType.lines());
      float lineAlpha = 0.55F + 0.35F * pulse;
      for (int i = 0; i < drawn; i++) {
         BlockPos partPos = this.frameParts[i].pos();
         double x = partPos.getX() - originX;
         double y = partPos.getY() - originY;
         double z = partPos.getZ() - originZ;
         boolean obstructed = this.frameObstructed[i];
         LevelRenderer.renderLineBox(poses, lines,
            x + 0.02, y + 0.02, z + 0.02, x + 0.98, y + 0.98, z + 0.98,
            obstructed ? 1.0F : 0.37F, obstructed ? 0.25F : 0.89F, obstructed ? 0.25F : 1.0F, lineAlpha);
      }
      if (drawn > 0) {
         Arrays.fill(this.frameParts, 0, drawn, null);
      }
      LevelRenderer.renderLineBox(poses, lines, preview.relativeBounds, 0.91F, 0.66F, 0.23F, 0.6F);
   }

   public AABB getRenderBoundingBox(T controller) {
      return controller.layout().bounds().inflate(0.5);
   }

   @Override
   public int getViewDistance() {
      return 128;
   }

   private static double distance(ApStructure.Part part, Vec3 camera) {
      return camera.distanceToSqr(part.pos().getX() + 0.5, part.pos().getY() + 0.5, part.pos().getZ() + 0.5);
   }

   private static final class Preview {
      final ApStructure.Layout layout;
      final AABB relativeBounds;
      final List<ApStructure.Part> parts;
      final Map<BlockPos, ApStructure.Part> missing = new HashMap<>();
      final ApStructure.Part[] visible = new ApStructure.Part[MAX_GHOSTS];
      final ApStructure.Part[] heapParts = new ApStructure.Part[MAX_GHOSTS];
      final double[] heapDist = new double[MAX_GHOSTS];
      int visibleCount;
      int cursor;
      long lastScan = Long.MIN_VALUE;
      long lastSelect = Long.MIN_VALUE;
      Vec3 selectionCamera;

      Preview(ApStructure.Layout layout, BlockPos origin, Vec3 camera) {
         this.layout = layout;
         this.relativeBounds = layout.bounds().move(-origin.getX(), -origin.getY(), -origin.getZ()).inflate(0.02);
         ArrayList<ApStructure.Part> sorted = new ArrayList<>(layout.parts());
         sorted.sort(Comparator.comparingDouble(part -> distance(part, camera)));
         this.parts = List.copyOf(sorted);
         this.selectionCamera = camera;
      }

      void update(Level level, Vec3 camera) {
         long now = level.getGameTime();
         if (this.lastScan != now) {
            this.lastScan = now;
            int total = this.parts.size();
            int steps = Math.min(CHECKS_PER_TICK, total);
            for (int n = 0; n < steps; n++) {
               ApStructure.Part part = this.parts.get(this.cursor++);
               if (this.cursor >= total) this.cursor = 0;
               BlockPos pos = part.pos();
               if (!level.hasChunkAt(pos) || part.matchesState(level, level.getBlockState(pos))) this.missing.remove(pos);
               else this.missing.put(pos, part);
            }
         }
         if (this.lastSelect == Long.MIN_VALUE || now - this.lastSelect >= 10 || camera.distanceToSqr(this.selectionCamera) >= 4.0) {
            this.lastSelect = now;
            this.selectionCamera = camera;
            selectNearest(camera);
         }
      }

      private void selectNearest(Vec3 camera) {
         int size = 0;
         for (ApStructure.Part part : this.missing.values()) {
            double dist = distance(part, camera);
            if (size < MAX_GHOSTS) {
               int idx = size++;
               while (idx > 0) {
                  int parent = (idx - 1) >>> 1;
                  if (this.heapDist[parent] >= dist) break;
                  this.heapDist[idx] = this.heapDist[parent];
                  this.heapParts[idx] = this.heapParts[parent];
                  idx = parent;
               }
               this.heapDist[idx] = dist;
               this.heapParts[idx] = part;
            } else if (dist < this.heapDist[0]) {
               int idx = 0;
               int half = size >>> 1;
               while (idx < half) {
                  int child = (idx << 1) + 1;
                  int right = child + 1;
                  if (right < size && this.heapDist[right] > this.heapDist[child]) child = right;
                  if (dist >= this.heapDist[child]) break;
                  this.heapDist[idx] = this.heapDist[child];
                  this.heapParts[idx] = this.heapParts[child];
                  idx = child;
               }
               this.heapDist[idx] = dist;
               this.heapParts[idx] = part;
            }
         }
         int prevCount = this.visibleCount;
         this.visibleCount = size;
         for (int out = size - 1; out >= 0; out--) {
            this.visible[out] = this.heapParts[0];
            size--;
            if (size > 0) {
               double lastDist = this.heapDist[size];
               ApStructure.Part lastPart = this.heapParts[size];
               int idx = 0;
               int half = size >>> 1;
               while (idx < half) {
                  int child = (idx << 1) + 1;
                  int right = child + 1;
                  if (right < size && this.heapDist[right] > this.heapDist[child]) child = right;
                  if (lastDist >= this.heapDist[child]) break;
                  this.heapDist[idx] = this.heapDist[child];
                  this.heapParts[idx] = this.heapParts[child];
                  idx = child;
               }
               this.heapDist[idx] = lastDist;
               this.heapParts[idx] = lastPart;
            }
         }
         if (this.visibleCount > 0) {
            Arrays.fill(this.heapParts, 0, this.visibleCount, null);
         }
         if (this.visibleCount < prevCount) {
            Arrays.fill(this.visible, this.visibleCount, prevCount, null);
         }
      }
   }

   private static record GhostConsumer(VertexConsumer delegate, int alpha) implements VertexConsumer {
      public VertexConsumer addVertex(float var1, float var2, float var3) {
         this.delegate.addVertex(var1, var2, var3);
         return this;
      }

      public VertexConsumer setColor(int var1, int var2, int var3, int var4) {
         this.delegate.setColor(var1 * 3 / 4, var2 * 15 / 16, Math.min(255, var3 + 24), this.alpha);
         return this;
      }

      public VertexConsumer setUv(float var1, float var2) {
         this.delegate.setUv(var1, var2);
         return this;
      }

      public VertexConsumer setUv1(int var1, int var2) {
         this.delegate.setUv1(var1, var2);
         return this;
      }

      public VertexConsumer setUv2(int var1, int var2) {
         this.delegate.setUv2(var1, var2);
         return this;
      }

      public VertexConsumer setNormal(float var1, float var2, float var3) {
         this.delegate.setNormal(var1, var2, var3);
         return this;
      }

      public void addVertex(float var1, float var2, float var3, int var4, float var5, float var6, int var7, int var8, float var9, float var10, float var11) {
         int var12 = var4 >> 16 & 0xFF;
         int var13 = var4 >> 8 & 0xFF;
         int var14 = var4 & 0xFF;
         int var15 = this.alpha << 24 | var12 * 3 / 4 << 16 | var13 * 15 / 16 << 8 | Math.min(255, var14 + 24);
         this.delegate.addVertex(var1, var2, var3, var15, var5, var6, var7, var8, var9, var10, var11);
      }
   }
}
