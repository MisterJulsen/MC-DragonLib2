/*
 * DragonLib 3 - 1.21.1
 * Copyright (c) 2026 MrJulsen
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package de.mrjulsen.mcdragonlib.client.model.mesh;

import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import de.mrjulsen.mcdragonlib.client.model.DLBlockModelRegistry;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import de.mrjulsen.mcdragonlib.client.model.IDynamicBakedModel;
import de.mrjulsen.mcdragonlib.client.model.ModelContext;
import de.mrjulsen.mcdragonlib.client.model.v2.Quad;
import de.mrjulsen.mcdragonlib.util.DLColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * @deprecated Use {@link de.mrjulsen.mcdragonlib.client.model.v2.DLModel} and its
 * {@link de.mrjulsen.mcdragonlib.client.model.v2.Mesh}. Models of this class keep working unchanged: they are
 * a {@code v2.DLModel} that builds its quads from the legacy {@link Mesh}.
 */
@Deprecated
public abstract class DLModel extends de.mrjulsen.mcdragonlib.client.model.v2.DLModel {

    /** @deprecated Use {@link de.mrjulsen.mcdragonlib.client.model.v2.ModelType}. */
    @Deprecated
    public static enum ModelType {
        BLOCK(false),
        ITEM(true);

        final boolean isItem;

        private ModelType(boolean b) {
            this.isItem = b;
        }

        public static ModelType isItem(boolean b) {
            return b ? ITEM : BLOCK;
        }

        public de.mrjulsen.mcdragonlib.client.model.v2.ModelType toV2() {
            return isItem ? de.mrjulsen.mcdragonlib.client.model.v2.ModelType.ITEM : de.mrjulsen.mcdragonlib.client.model.v2.ModelType.BLOCK;
        }

        public static ModelType fromV2(de.mrjulsen.mcdragonlib.client.model.v2.ModelType type) {
            return isItem(type.isItem());
        }
    }

    protected abstract Mesh getMesh(ModelType type, BakedModel originalModel, BlockState state, RandomSource random, ModelContext context);

    protected boolean invalidateCacheFor(ModelType type, BlockState state, RandomSource random, ModelContext context) {
        return false;
    }

    @Override
    protected final boolean invalidateCacheFor(de.mrjulsen.mcdragonlib.client.model.v2.ModelType type, BlockState state, RandomSource random, ModelContext context) {
        return invalidateCacheFor(ModelType.fromV2(type), state, random, context);
    }

    /** Bakes the legacy mesh exactly as before. */
    @Override
    protected final void buildQuads(de.mrjulsen.mcdragonlib.client.model.v2.ModelType type, BakedModel originalModel, BlockState state, RandomSource random, ModelContext context, QuadSink sink) {
        Mesh mesh = getMesh(ModelType.fromV2(type), originalModel, state, random, context);
        for (Face face : mesh.getFaces()) {
            for (BakedQuad quad : face.build()) {
                sink.accept(face.getCullface(), face.getRenderType(), quad);
            }
        }
    }

    /** Converts the legacy mesh into a {@link de.mrjulsen.mcdragonlib.client.model.v2.Mesh}. Not used for rendering. */
    @Override
    protected final de.mrjulsen.mcdragonlib.client.model.v2.Mesh createMesh(de.mrjulsen.mcdragonlib.client.model.v2.ModelType type, BakedModel originalModel, BlockState state, RandomSource random, ModelContext context) {
        de.mrjulsen.mcdragonlib.client.model.v2.Mesh result = new de.mrjulsen.mcdragonlib.client.model.v2.Mesh();
        buildQuads(type, originalModel, state, random, context, (cullface, renderType, quad) -> result.add(Quad.of(quad, cullface).renderType(renderType)));
        return result;
    }

    public final List<BakedQuad> getQuads(ModelType type, BakedModel originalModel, BlockState state, RandomSource random, RenderType renderType, Direction cullface, ModelContext context) {
        return getQuads(type.toV2(), originalModel, state, random, renderType, cullface, context);
    }

    public void render(PoseStack.Pose pose, VertexConsumer consumer, ModelType type, @Nullable BlockState state, ModelContext context, DLColor color, int packedLight, int packedOverlay) {
        render(pose, consumer, type.toV2(), state, context, color.getAsARGB() & 0xFFFFFF, packedLight, packedOverlay);
    }


    public static BakedModel getModel(BlockState state) {
        return Minecraft.getInstance().getModelManager().getBlockModelShaper().getBlockModel(state);
    }

    public static boolean hasDynamicModel(BlockState state) {
        BakedModel model = getModel(state);
        return model instanceof IDynamicBakedModel;
    }

    /** @deprecated Use {@link de.mrjulsen.mcdragonlib.client.model.v2.DLModel#find(BlockState)}. Empty for non-legacy models. */
    @Deprecated
    public static Optional<DLModel> of(BlockState state) {
        if (!hasDynamicModel(state)) return Optional.empty();
        return Optional.ofNullable(((IDynamicBakedModel)getModel(state)).getDynamicModel() instanceof DLModel legacy ? legacy : null);
    }

    public static void renderModel(PoseStack.Pose pose, VertexConsumer consumer, @Nullable BlockState state, ModelContext context) {
        de.mrjulsen.mcdragonlib.client.model.v2.DLModel.find(state).ifPresent(x -> x.render(pose, consumer, state, context));
    }

    public static void renderModel(PoseStack.Pose pose, VertexConsumer consumer, ModelType type, @Nullable BlockState state, ModelContext context, DLColor color, int packedLight, int packedOverlay) {
        of(state).ifPresent(x -> x.render(pose, consumer, type, state, context, color, packedLight, packedOverlay));
    }

    public void render(PoseStack.Pose pose, VertexConsumer consumer, @Nullable BlockState state, ModelContext context) {
        render(pose, consumer, ModelType.BLOCK, state, context, DLColor.WHITE, 0, 0);
    }

    public void render(PoseStack.Pose pose, VertexConsumer consumer, ModelType type, @Nullable BlockState state, ModelContext context, DLColor color, int packedLight, int packedOverlay) {
        RandomSource randomSource = RandomSource.create();
        long seed = 42L;
        BakedModel originalModel = DLBlockModelRegistry.getOriginalModel(type, state);
        for (RenderType renderType : getSupportedRenderTypes()) {
            for (Direction direction : Direction.values()) {
                randomSource.setSeed(seed);
                renderQuadList(pose, consumer, color, getQuads(type, originalModel, state, randomSource, renderType, direction, context), packedLight, packedOverlay);
            }
            randomSource.setSeed(seed);
            renderQuadList(pose, consumer, color, getQuads(type, originalModel, state, randomSource, renderType, null, context), packedLight, packedOverlay);
        }
        
    }

    private static void renderQuadList(PoseStack.Pose pose, VertexConsumer consumer, DLColor color, List<BakedQuad> quads, int packedLight, int packedOverlay) {
        BakedQuad bakedQuad;
        float r;
        float g;
        float b;
        for (Iterator<BakedQuad> iterator = quads.iterator(); iterator.hasNext(); consumer.putBulkData(pose, bakedQuad, r, g, b, packedLight, packedOverlay)) {
            bakedQuad = (BakedQuad)iterator.next();
            if (bakedQuad.isTinted()) {
                r = Mth.clamp(color.getRedF(), 0.0F, 1.0F);
                g = Mth.clamp(color.getGreenF(), 0.0F, 1.0F);
                b = Mth.clamp(color.getBlueF(), 0.0F, 1.0F);
            } else {
                r = 1.0F;
                g = 1.0F;
                b = 1.0F;
            }
        }

    }
}
