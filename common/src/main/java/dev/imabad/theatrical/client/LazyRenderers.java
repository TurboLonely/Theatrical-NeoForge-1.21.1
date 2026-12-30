package dev.imabad.theatrical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class LazyRenderers {

    public static abstract class LazyRenderer {
        public abstract void render(MultiBufferSource.BufferSource bufferSource, PoseStack poseStack, Camera camera, float partialTick);
        public abstract Vec3 getPos(float partialTick);
    }

    private static final List<LazyRenderer> renderers = new ArrayList<>();
    private static double[] distances = new double[64];
    private static int[] order = new int[64];

    public static void addLazyRender(LazyRenderer renderer) {
        renderers.add(renderer);
    }

    public static void clear() {
        renderers.clear();
    }

    public static void doRender(Camera camera, PoseStack poseStack, MultiBufferSource.BufferSource renderer, float partialTick) {
        int count = renderers.size();
        if (count == 0) {
            return;
        }
        try {
            if (count == 1) {
                renderers.get(0).render(renderer, poseStack, camera, partialTick);
            } else {
                if (distances.length < count) {
                    distances = new double[count];
                    order = new int[count];
                }
                Vec3 camPos = camera.getPosition();
                for (int i = 0; i < count; i++) {
                    distances[i] = camPos.distanceToSqr(renderers.get(i).getPos(partialTick));
                    order[i] = i;
                }
                // Insertion sort descending by squared distance (far-to-near, zero boxing/allocations).
                for (int i = 1; i < count; i++) {
                    int keyIdx = order[i];
                    double keyDist = distances[keyIdx];
                    int j = i - 1;
                    while (j >= 0 && distances[order[j]] < keyDist) {
                        order[j + 1] = order[j];
                        j--;
                    }
                    order[j + 1] = keyIdx;
                }
                for (int i = 0; i < count; i++) {
                    renderers.get(order[i]).render(renderer, poseStack, camera, partialTick);
                }
            }
            renderer.endBatch();
        } finally {
            renderers.clear();
        }
    }
}
