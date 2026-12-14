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
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import de.mrjulsen.mcdragonlib.client.ber.BERGraphics;
import de.mrjulsen.mcdragonlib.client.model.ModelUtils;
import de.mrjulsen.mcdragonlib.client.util.DLGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A list of {@link Quad}s with two outputs: {@link #bake() baked quads} for chunk models and {@link #emit direct rendering}
 * into a {@link VertexConsumer} (e.g. in a block entity renderer).
 * <p>
 * The conventions (block units, vertex order, UVs, ...) are described in {@link Quad}.
 *
 * <pre>{@code
 * Mesh mesh = new Mesh()
 *     .boxPx(0, 0, 0, 16, 8, 16, b -> b.all(new ResourceLocation("block/stone")).cull())
 *     .add(Quad.face(Direction.UP, new Vector3f(0.25f, 0.5f, 0.25f), new Vector3f(0.75f, 0.5f, 0.75f)).texture(glowTexture).emissive(true));
 *
 * // chunk model: return the mesh from DLModel.createMesh
 * // block entity renderer:
 * mesh.emit(poseStack.last(), buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS)), light, overlay);
 * }</pre>
 */
public final class Mesh implements Transformable<Mesh>, Iterable<Quad> {

    private final List<Quad> quads = new ArrayList<>();

    public Mesh() {}

    /** A mesh with the given quads (not copied). */
    public static Mesh of(Quad... quads) {
        return new Mesh().add(quads);
    }

    /** A mesh with the given quads (not copied). */
    public static Mesh of(Collection<Quad> quads) {
        Mesh mesh = new Mesh();
        mesh.quads.addAll(quads);
        return mesh;
    }

    /**
     * Reads all quads of a baked model, including the cullfaces and the extended data of DragonLib.
     *
     * @param state the block state passed to the model, {@code null} for item models
     */
    public static Mesh fromBakedModel(BakedModel model, @Nullable BlockState state, RandomSource random) {
        Mesh mesh = new Mesh();
        for (Direction side : Direction.values()) {
            for (BakedQuad quad : model.getQuads(state, side, random)) {
                mesh.add(Quad.of(quad, side));
            }
        }
        for (BakedQuad quad : model.getQuads(state, null, random)) {
            mesh.add(Quad.of(quad, null));
        }
        return mesh;
    }

    /** Reads the current model of a block state. See {@link #fromBakedModel}. */
    public static Mesh fromBlock(BlockState state, RandomSource random) {
        return fromBakedModel(Minecraft.getInstance().getModelManager().getBlockModelShaper().getBlockModel(state), state, random);
    }

    /** Reads a loaded model by its location. See {@link #fromBakedModel}. */
    public static Mesh fromModel(ResourceLocation modelLocation, RandomSource random) {
        return fromBakedModel(ModelUtils.getModel(modelLocation), null, random);
    }


    /** Adds the quad (not copied). */
    public Mesh add(Quad quad) {
        quads.add(quad);
        return this;
    }

    /** Adds the quads (not copied). */
    public Mesh add(Quad... quads) {
        Collections.addAll(this.quads, quads);
        return this;
    }

    /** Adds copies of all quads of the other mesh. */
    public Mesh addAll(Mesh other) {
        for (Quad quad : List.copyOf(other.quads)) {
            quads.add(quad.copy());
        }
        return this;
    }

    /** Adds a box with all six faces, like an element in a JSON model. Coordinates in block units. */
    public Mesh box(Vector3f from, Vector3f to) {
        return box(from, to, b -> {});
    }

    /** Adds a box, like an element in a JSON model. Coordinates in block units. See {@link BoxBuilder}. */
    public Mesh box(Vector3f from, Vector3f to, Consumer<BoxBuilder> config) {
        BoxBuilder builder = new BoxBuilder(from, to);
        config.accept(builder);
        quads.addAll(builder.build());
        return this;
    }

    /** Same as {@link #box(Vector3f, Vector3f, Consumer)}, but in pixels ({@code 0..16}), like JSON models. */
    public Mesh boxPx(float fromX, float fromY, float fromZ, float toX, float toY, float toZ, Consumer<BoxBuilder> config) {
        return box(new Vector3f(fromX, fromY, fromZ).div(16f), new Vector3f(toX, toY, toZ).div(16f), config);
    }

    /** Same as {@link #box(Vector3f, Vector3f)}, but in pixels ({@code 0..16}), like JSON models. */
    public Mesh boxPx(float fromX, float fromY, float fromZ, float toX, float toY, float toZ) {
        return boxPx(fromX, fromY, fromZ, toX, toY, toZ, b -> {});
    }

    public boolean remove(Quad quad) {
        return quads.remove(quad);
    }

    public Mesh removeIf(Predicate<Quad> filter) {
        quads.removeIf(filter);
        return this;
    }

    public Mesh clear() {
        quads.clear();
        return this;
    }

    /** All quads, unmodifiable. */
    public List<Quad> quads() {
        return Collections.unmodifiableList(quads);
    }

    public int size() {
        return quads.size();
    }

    public boolean isEmpty() {
        return quads.isEmpty();
    }

    public Stream<Quad> stream() {
        return quads.stream();
    }

    @Override
    public Iterator<Quad> iterator() {
        return quads().iterator();
    }

    /** Changes every quad. Like {@link #forEach}, but returns the mesh for chaining. */
    public Mesh each(Consumer<Quad> action) {
        quads.forEach(action);
        return this;
    }

    /**
     * A new mesh with the quads that match. The quads are <b>not</b> copied, so changes affect this mesh too:
     * {@code mesh.filter(q -> q.hasTag("glass")).each(q -> q.renderType(RenderType.translucent()))}
     */
    public Mesh filter(Predicate<Quad> filter) {
        return of(quads.stream().filter(filter).toList());
    }

    /** The quads whose {@link Quad#direction()} is {@code direction}, or all quads for {@code null}. Not copied, see {@link #filter}. */
    public Mesh facing(@Nullable Direction direction) {
        return direction == null ? of(quads) : filter(q -> q.direction() == direction);
    }

    /** Replaces a sprite: every quad using the texture {@code from} uses {@code to} on the same atlas afterwards. */
    public Mesh retexture(ResourceLocation from, ResourceLocation to) {
        for (Quad quad : quads) {
            Material material = quad.material();
            if (material != null && material.texture().equals(from)) {
                quad.texture(new Material(material.atlasLocation(), to));
            }
        }
        return this;
    }

    /**
     * Splits the mesh by texture location (see {@link Quad#textureLocation()}), e.g. to emit each part into the
     * consumer of its own render type. The quads are not copied.
     */
    public Map<ResourceLocation, Mesh> byTexture() {
        Map<ResourceLocation, Mesh> result = new LinkedHashMap<>();
        for (Quad quad : quads) {
            result.computeIfAbsent(quad.textureLocation(), x -> new Mesh()).add(quad);
        }
        return result;
    }

    /** A deep copy of this mesh. */
    public Mesh copy() {
        return new Mesh().addAll(this);
    }


    @Override
    public Mesh transform(Matrix4f matrix) {
        for (Quad quad : quads) {
            quad.transform(matrix);
        }
        return this;
    }

    /** {@link Quad#flip() Flips} every quad. */
    public Mesh flip() {
        return each(Quad::flip);
    }

    @Override
    public List<Vector3f> positions() {
        List<Vector3f> result = new ArrayList<>(quads.size() * Quad.VERTEX_COUNT);
        for (Quad quad : quads) {
            result.addAll(quad.positions());
        }
        return result;
    }

    /**
     * Snaps vertices that are closer than {@code threshold} to each other onto the same position, which closes
     * small gaps between quads. O(n²), meant for building, not for every frame.
     */
    public Mesh weld(float threshold) {
        List<Vector3f> targets = new ArrayList<>();
        for (Quad quad : quads) {
            for (int i = 0; i < Quad.VERTEX_COUNT; i++) {
                Vector3f p = quad.positionAt(i);
                Vector3f target = null;
                for (Vector3f t : targets) {
                    if (t.distance(p) < threshold) {
                        target = t;
                        break;
                    }
                }
                if (target == null) {
                    targets.add(p);
                } else {
                    quad.position(i, target);
                }
            }
        }
        return this;
    }

    /**
     * Removes quads that {@link Quad#overlaps overlap} an earlier quad, e.g. after combining meshes. O(n²).
     *
     * @return the number of removed quads
     */
    public int removeDuplicates(float threshold) {
        List<Quad> unique = new ArrayList<>(quads.size());
        for (Quad quad : quads) {
            if (unique.stream().noneMatch(u -> u.overlaps(quad, threshold))) {
                unique.add(quad);
            }
        }
        int removed = quads.size() - unique.size();
        quads.clear();
        quads.addAll(unique);
        return removed;
    }

    /** {@link #weld Welds} vertices and {@link #removeDuplicates removes duplicate} quads with a threshold of {@code 0.0001}. */
    public Mesh cleanUp() {
        return cleanUp(1.0E-4f);
    }

    /** {@link #weld Welds} vertices and {@link #removeDuplicates removes duplicate} quads. */
    public Mesh cleanUp(float threshold) {
        weld(threshold);
        removeDuplicates(threshold);
        return this;
    }

    /** Bakes all quads with the sprites of the loaded atlases. See {@link Quad#bake(Function)}. */
    public List<BakedQuad> bake() {
        return bake(Material::sprite);
    }

    /** Bakes all quads. See {@link Quad#bake(Function)}. */
    public List<BakedQuad> bake(Function<Material, TextureAtlasSprite> sprites) {
        List<BakedQuad> result = new ArrayList<>(quads.size());
        for (Quad quad : quads) {
            result.add(quad.bake(sprites));
        }
        return result;
    }

    /**
     * Writes all quads into one consumer. The normal matrix is calculated from the position matrix, so it is
     * also correct for negative scales. See {@link Quad#emit}.
     */
    public void emit(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay) {
        emit(pose.pose(), normalMatrix(pose.pose()), consumer, light, overlay, null);
    }

    /** Writes all quads into one consumer, with tint colors. See {@link Quad#emit}. */
    public void emit(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, @Nullable IntUnaryOperator tints) {
        emit(pose.pose(), normalMatrix(pose.pose()), consumer, light, overlay, tints);
    }

    /** Writes all quads into one consumer. See {@link Quad#emit}. */
    public void emit(Matrix4f pose, Matrix3f normalMatrix, VertexConsumer consumer, int light, int overlay, @Nullable IntUnaryOperator tints) {
        for (Quad quad : quads) {
            quad.emit(pose, normalMatrix, consumer, light, overlay, tints);
        }
    }

    /** Writes all quads into one consumer with the pose, light and overlay of the graphics. See {@link Quad#emit}. */
    public void emit(DLGraphics graphics, VertexConsumer consumer) {
        emit(graphics.poseStack().last(), consumer, graphics.packedLight(), graphics.packedOverlay());
    }

    /**
     * Writes all quads into one consumer and lights them exactly like a block at {@code pos} in the world: smooth
     * lighting with ambient occlusion (if enabled in the options and by {@link Quad#ambientOcclusion()}) or flat
     * lighting, directional {@link Quad#shade() shading}, and the block colors for tinted quads.
     * <p>
     * The positions of the mesh must be relative to the block ({@code 0..1}) in world orientation, and {@code pose}
     * is the pose at the block origin, as passed to a block entity renderer. Don't rotate the pose to rotate the
     * model, the lighting wouldn't rotate with it. Use the {@code placement} of
     * {@link #emitInWorld(PoseStack.Pose, VertexConsumer, BlockAndTintGetter, BlockPos, BlockState, int, Matrix4f, IntUnaryOperator)} instead.
     * <p>
     * The light is baked into the vertex colors, like for blocks. Use a block render type such as
     * {@code RenderType.cutout()} or {@code RenderType.translucent()}, entity render types would shade a second time.
     */
    public void emitInWorld(PoseStack.Pose pose, VertexConsumer consumer, BlockAndTintGetter level, BlockPos pos, BlockState state, int overlay) {
        emitInWorld(pose, consumer, level, pos, state, overlay, null, blockColors(level, pos, state));
    }

    /**
     * See {@link #emitInWorld(PoseStack.Pose, VertexConsumer, BlockAndTintGetter, BlockPos, BlockState, int)}.
     *
     * @param placement transforms the mesh into the block before the light is calculated (e.g. a rotation around the
     *                  block center), or {@code null}
     * @param tints     maps the tint index to an RGB color, or {@code null} to ignore tints
     */
    public void emitInWorld(PoseStack.Pose pose, VertexConsumer consumer, BlockAndTintGetter level, BlockPos pos, BlockState state, int overlay, @Nullable Matrix4f placement, @Nullable IntUnaryOperator tints) {
        Matrix4f poseMatrix = pose.pose();
        Matrix3f normalMatrix = normalMatrix(poseMatrix);
        BlockLighting lighting = new BlockLighting(level, state, pos);
        for (Quad quad : quads) {
            Quad placed = placement == null ? quad : quad.copy().transform(placement);
            placed.emitInWorld(poseMatrix, normalMatrix, consumer, lighting, overlay, tints);
        }
    }

    /**
     * Lights the mesh like a block at the position of the block entity. See
     * {@link #emitInWorld(PoseStack.Pose, VertexConsumer, BlockAndTintGetter, BlockPos, BlockState, int)}.
     * Does nothing if the block entity has no level.
     */
    public void emitInWorld(BERGraphics<?> graphics, VertexConsumer consumer) {
        BlockEntity blockEntity = graphics.blockEntity();
        if (blockEntity.getLevel() == null) {
            return;
        }
        emitInWorld(graphics.poseStack().last(), consumer, blockEntity.getLevel(), blockEntity.getBlockPos(), blockEntity.getBlockState(), graphics.packedOverlay());
    }

    private static IntUnaryOperator blockColors(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return tintIndex -> Minecraft.getInstance().getBlockColors().getColor(state, level, pos, tintIndex);
    }

    /** The matrix that transforms normals correctly for the given position matrix: its inverse transpose. */
    public static Matrix3f normalMatrix(Matrix4f pose) {
        return pose.normal(new Matrix3f());
    }

    @Override
    public String toString() {
        return "Mesh[" + quads.size() + " quads]";
    }
}
