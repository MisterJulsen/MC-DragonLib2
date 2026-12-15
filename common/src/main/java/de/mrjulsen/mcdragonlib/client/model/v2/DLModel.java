/*
 * DragonLib 3 - 1.20.1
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

package de.mrjulsen.mcdragonlib.client.model.v2;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import de.mrjulsen.mcdragonlib.client.model.DLBlockModelRegistry;
import de.mrjulsen.mcdragonlib.client.model.IDynamicBakedModel;
import de.mrjulsen.mcdragonlib.client.model.ModelCacheKey;
import de.mrjulsen.mcdragonlib.client.model.ModelContext;
import de.mrjulsen.mcdragonlib.client.model.extension.DLBakedQuad;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A model that is built at runtime. Register it with {@link DLBlockModelRegistry} to replace the model of a block
 * or block item.
 * <p>
 * The {@link Mesh} returned by {@link #createMesh} is baked once per {@link #createCacheKey cache key} and cached.
 * Each quad is placed in the chunk render type of {@link Quad#renderType()} and culled by {@link Quad#cullface()}.
 *
 * <pre>{@code
 * public class LampModel extends DLModel {
 *     protected Mesh createMesh(ModelType type, BakedModel originalModel, BlockState state, RandomSource random, ModelContext context) {
 *         Mesh mesh = Mesh.fromBakedModel(originalModel, state, random);
 *         mesh.filter(q -> q.hasTag("light")).each(q -> q.emissive(state.getValue(LIT)));
 *         return mesh;
 *     }
 * }
 * }</pre>
 */
public abstract class DLModel {

    private static final int NO_CULLFACE = Direction.values().length;

    /** Quads by cullface index ({@link Direction#get3DDataValue()}, {@link #NO_CULLFACE} for none) and render type. */
    private record BakedQuads(List<ListMultimap<RenderType, BakedQuad>> byCullface) {
        static BakedQuads create() {
            List<ListMultimap<RenderType, BakedQuad>> list = new ArrayList<>(NO_CULLFACE + 1);
            for (int i = 0; i <= NO_CULLFACE; i++) {
                list.add(ArrayListMultimap.create());
            }
            return new BakedQuads(list);
        }

        ListMultimap<RenderType, BakedQuad> get(@Nullable Direction cullface) {
            return byCullface.get(cullface == null ? NO_CULLFACE : cullface.get3DDataValue());
        }
    }

    /** Receives the baked quads of a model. See {@link #buildQuads}. */
    @FunctionalInterface
    public interface QuadSink {
        void accept(@Nullable Direction cullface, RenderType renderType, BakedQuad quad);
    }

    private final Map<ModelCacheKey, BakedQuads> cache = new ConcurrentHashMap<>();
    private final Set<RenderType> knownRenderTypes = new HashSet<>();
    private volatile List<RenderType> renderTypes = null;


    /**
     * Creates the mesh of this model. Called only when nothing is cached for the {@link #createCacheKey cache key},
     * so it may be expensive. The returned mesh is not used afterwards and may be reused.
     *
     * @param type          whether the quads of the block or of its item are requested
     * @param originalModel the model that was replaced by this one, e.g. to modify it with {@link Mesh#fromBakedModel}
     * @param state         the block state, for items the state passed to the registry
     * @param context       the data of an {@link de.mrjulsen.mcdragonlib.client.model.ICustomModelBlockEntity}, otherwise {@link ModelContext#EMPTY}
     */
    protected abstract Mesh createMesh(ModelType type, BakedModel originalModel, BlockState state, RandomSource random, ModelContext context);

    /**
     * Creates the key the baked quads are cached with. Not called for item models. By default the block state
     * and the model context.
     */
    protected ModelCacheKey createCacheKey(BlockState state, RandomSource random, ModelContext context) {
        return new ModelCacheKey(context, state);
    }

    /** Return {@code true} to rebuild the cached quads for this request. */
    protected boolean invalidateCacheFor(ModelType type, BlockState state, RandomSource random, ModelContext context) {
        return false;
    }

    /**
     * Whether ambient occlusion is used for this model. {@code null} (default) keeps the setting of the original
     * model. Can also be set per quad with {@link Quad#ambientOcclusion(boolean)}.
     */
    public @Nullable Boolean useAmbientOcclusion() {
        return null;
    }

    /**
     * Bakes the quads of this model. Override only to produce {@link BakedQuad}s yourself, the default bakes the
     * {@link #createMesh mesh}.
     */
    protected void buildQuads(ModelType type, BakedModel originalModel, BlockState state, RandomSource random, ModelContext context, QuadSink sink) {
        for (Quad quad : createMesh(type, originalModel, state, random, context)) {
            sink.accept(quad.cullface(), quad.renderType(), quad.bake(Material::sprite));
        }
    }


    public void clearCache() {
        cache.clear();
        synchronized (knownRenderTypes) {
            knownRenderTypes.clear();
            renderTypes = null;
        }
    }

    public void clearCache(ModelCacheKey key) {
        cache.remove(key);
    }

    /**
     * Returns the quads for one cullface and render type, used by the platform models.
     * @param renderType ignored for items, which get the quads of all render types
     */
    public final List<BakedQuad> getQuads(ModelType type, BakedModel originalModel, BlockState state, RandomSource random, @Nullable RenderType renderType, @Nullable Direction cullface, ModelContext context) {
        ModelCacheKey key = type.isItem() ? new ModelCacheKey(context) : createCacheKey(state, random, context);
        if (invalidateCacheFor(type, state, random, context)) {
            cache.remove(key);
        }

        BakedQuads quads = cache.get(key);
        if (quads == null) {
            quads = build(type, originalModel, state, random, key.context());
            BakedQuads existing = cache.putIfAbsent(key, quads);
            if (existing != null) {
                quads = existing;
            }
        }

        ListMultimap<RenderType, BakedQuad> byRenderType = quads.get(cullface);
        if (type.isItem()) {
            return List.copyOf(byRenderType.values());
        }
        return renderType == null || !byRenderType.containsKey(renderType) ? List.of() : byRenderType.get(renderType);
    }

    private BakedQuads build(ModelType type, BakedModel originalModel, BlockState state, RandomSource random, ModelContext context) {
        BakedQuads quads = BakedQuads.create();
        buildQuads(type, originalModel, state, random, context, (cullface, renderType, quad) -> quads.get(cullface).put(renderType, quad));

        synchronized (knownRenderTypes) {
            boolean changed = false;
            for (ListMultimap<RenderType, BakedQuad> map : quads.byCullface()) {
                changed |= knownRenderTypes.addAll(map.keySet());
            }
            if (changed || renderTypes == null) {
                renderTypes = List.copyOf(knownRenderTypes);
            }
        }
        return quads;
    }

    /** The chunk render types this model has quads for. All chunk render types until the first quads were built. */
    public final List<RenderType> getSupportedRenderTypes() {
        List<RenderType> types = renderTypes;
        return cache.isEmpty() || types == null ? RenderType.chunkBufferLayers() : types;
    }

    /** Renders the block model into one consumer, without tint and light. */
    public void render(PoseStack.Pose pose, VertexConsumer consumer, @Nullable BlockState state, ModelContext context) {
        render(pose, consumer, ModelType.BLOCK, state, context, 0xFFFFFF, 0, 0);
    }

    /**
     * Renders all quads of all render types into one consumer.
     * @param tintColor RGB color multiplied with the tinted quads
     */
    public void render(PoseStack.Pose pose, VertexConsumer consumer, ModelType type, @Nullable BlockState state, ModelContext context, int tintColor, int packedLight, int packedOverlay) {
        RandomSource random = RandomSource.create();
        final long seed = 42L;
        BakedModel originalModel = DLBlockModelRegistry.getOriginalModel(type, state);
        float a = (tintColor >> 24 & 0xFF) / 255f;
        float r = (tintColor >> 16 & 0xFF) / 255f;
        float g = (tintColor >> 8 & 0xFF) / 255f;
        float b = (tintColor & 0xFF) / 255f;
        for (RenderType renderType : getSupportedRenderTypes()) {
            for (int i = 0; i <= NO_CULLFACE; i++) {
                random.setSeed(seed);
                Direction cullface = i == NO_CULLFACE ? null : Direction.from3DDataValue(i);
                for (BakedQuad quad : getQuads(type, originalModel, state, random, renderType, cullface, context)) {
                    boolean tinted = quad.isTinted();
                    int light = quad instanceof DLBakedQuad ext && ext.isEmissive() ? LightTexture.FULL_BRIGHT : packedLight;
                    consumer.putBulkData(pose, quad, tinted ? r : 1, tinted ? g : 1, tinted ? b : 1, tinted ? a : 1, light, packedOverlay);
                }
            }
            if (type.isItem()) {
                break;
            }
        }
    }


    /** The dynamic model currently used for the block state, if it has one. */
    public static Optional<DLModel> find(@Nullable BlockState state) {
        if (state == null) {
            return Optional.empty();
        }
        BakedModel model = Minecraft.getInstance().getModelManager().getBlockModelShaper().getBlockModel(state);
        return model instanceof IDynamicBakedModel dynamic ? Optional.ofNullable(dynamic.getDynamicModel()) : Optional.empty();
    }
}
