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
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

import de.mrjulsen.mcdragonlib.util.DLUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import de.mrjulsen.mcdragonlib.DragonLib;
import de.mrjulsen.mcdragonlib.client.model.ModelUtils;
import de.mrjulsen.mcdragonlib.client.model.extension.DLBakedQuad;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * A single quad with four vertices: the basic building block of a {@link Mesh}.
 *
 * <h2>Conventions</h2>
 * The conventions are the same as in vanilla JSON block models and {@code BakedQuad}s:
 * <ul>
 *   <li><b>Units:</b> positions are in block units, one block spans {@code 0..1}. Methods ending with {@code Px}
 *       take pixels ({@code 0..16}) instead, like JSON models.</li>
 *   <li><b>Vertex order:</b> the vertices {@code 0, 1, 2, 3} are top left, bottom left, bottom right and top right,
 *       seen from the front. That is counterclockwise, so the front is the side the quad is visible from.</li>
 *   <li><b>UVs</b> are relative to the texture: {@code (0, 0)} is its top left and {@code (1, 1)} its bottom right corner,
 *       never coordinates on the atlas. Methods ending with {@code Px} take {@code 0..16}.</li>
 *   <li><b>Normals</b> are stored per vertex and are never derived from the vertex order on their own.
 *       {@link #face} uses the normal of the direction, {@link #of(Vector3f, Vector3f, Vector3f, Vector3f)} the
 *       geometric normal. Set them explicitly with {@link #normal(float, float, float)}.</li>
 *   <li><b>Colors</b> are ARGB ({@code 0xAARRGGBB}), packed light values are those of {@link LightTexture#pack(int, int)}.</li>
 * </ul>
 *
 * <h2>Texture</h2>
 * A quad uses either a sprite on an atlas ({@link #texture(ResourceLocation)}, {@link #texture(Material)}) or a
 * standalone texture ({@link #standaloneTexture(ResourceLocation)}). Nothing is looked up when the texture is set,
 * sprites are resolved by {@link #bake} and {@link #emit}. Without a texture, the plain white sprite
 * {@code dragonlib:block/white} is used.
 *
 * <p>All setters return {@code this} for chaining. A quad is mutable, use {@link #copy()} to duplicate it.
 */
public final class Quad implements Transformable<Quad> {

    /** Used when no texture was set: a plain white sprite on the block atlas. */
    public static final Material DEFAULT_MATERIAL = new Material(InventoryMenu.BLOCK_ATLAS, DLUtils.resourceLocation(DragonLib.MODID, "block/white"));

    public static final int TOP_LEFT = 0;
    public static final int BOTTOM_LEFT = 1;
    public static final int BOTTOM_RIGHT = 2;
    public static final int TOP_RIGHT = 3;
    public static final int VERTEX_COUNT = 4;

    public static final int EDGE_LEFT = 0;
    public static final int EDGE_BOTTOM = 1;
    public static final int EDGE_RIGHT = 2;
    public static final int EDGE_TOP = 3;

    public static record Edge(Vector3f from, Vector3f to) {
        public float length() {
            return from.distance(to);
        }

        public Vector3f center() {
            return new Vector3f(from).add(to).mul(0.5f);
        }

        /** Whether both edges connect the same points (in any direction), within {@code threshold}. */
        public boolean overlaps(Edge other, float threshold) {
            return (from.distance(other.from) <= threshold && to.distance(other.to) <= threshold)
                || (from.distance(other.to) <= threshold && to.distance(other.from) <= threshold);
        }
    }

    // Vertex data
    private final float[] positions = new float[VERTEX_COUNT * 3];
    private final float[] uvs = new float[VERTEX_COUNT * 2];
    private final float[] normals = new float[VERTEX_COUNT * 3];
    private final int[] colors = { -1, -1, -1, -1 };
    private final int[] lights = new int[VERTEX_COUNT];
    private float[] uvRect = null; // null if the UVs were set per vertex
    private int uvRotation = 0;

    // Appearance
    private @Nullable Material material;
    private @Nullable ResourceLocation standaloneTexture;
    private int tintIndex = -1;
    private boolean shade = true;
    private boolean ambientOcclusion = true;
    private boolean emissive = false;
    private final List<String> tags = new ArrayList<>(0);
    private @Nullable Direction cullface;
    private @Nullable Direction direction;
    private @Nullable RenderType renderType; // null = solid, resolved lazily

    private Quad() {}

    /**
     * Creates the face of a box on the given side, exactly like a face of an element in a JSON model.
     * The vertex positions and the default UVs (derived from the position, as in JSON models without {@code uv})
     * match vanilla, so a texture looks the same as on a vanilla block.
     *
     * @param side the side of the box and the direction the face points to
     * @param from one corner of the box, in block units
     * @param to   the opposite corner of the box, in block units
     */
    public static Quad face(Direction side, Vector3f from, Vector3f to) {
        return face(side, from.x(), from.y(), from.z(), to.x(), to.y(), to.z());
    }

    /** See {@link #face(Direction, Vector3f, Vector3f)}. */
    public static Quad face(Direction side, float fromX, float fromY, float fromZ, float toX, float toY, float toZ) {
        float x0 = Math.min(fromX, toX), y0 = Math.min(fromY, toY), z0 = Math.min(fromZ, toZ);
        float x1 = Math.max(fromX, toX), y1 = Math.max(fromY, toY), z1 = Math.max(fromZ, toZ);
        Quad quad = new Quad();
        switch (side) {
            case DOWN ->  quad.setPositions(x0, y0, z1,  x0, y0, z0,  x1, y0, z0,  x1, y0, z1);
            case UP ->    quad.setPositions(x0, y1, z0,  x0, y1, z1,  x1, y1, z1,  x1, y1, z0);
            case NORTH -> quad.setPositions(x1, y1, z0,  x1, y0, z0,  x0, y0, z0,  x0, y1, z0);
            case SOUTH -> quad.setPositions(x0, y1, z1,  x0, y0, z1,  x1, y0, z1,  x1, y1, z1);
            case WEST ->  quad.setPositions(x0, y1, z0,  x0, y0, z0,  x0, y0, z1,  x0, y1, z1);
            case EAST ->  quad.setPositions(x1, y1, z1,  x1, y0, z1,  x1, y0, z0,  x1, y1, z0);
        }
        quad.normal(side.getStepX(), side.getStepY(), side.getStepZ());
        switch (side) {
            case DOWN ->  quad.uv(x0, 1 - z1, x1, 1 - z0);
            case UP ->    quad.uv(x0, z0, x1, z1);
            case NORTH -> quad.uv(1 - x1, 1 - y1, 1 - x0, 1 - y0);
            case SOUTH -> quad.uv(x0, 1 - y1, x1, 1 - y0);
            case WEST ->  quad.uv(z0, 1 - y1, z1, 1 - y0);
            case EAST ->  quad.uv(1 - z1, 1 - y1, 1 - z0, 1 - y0);
        }
        return quad;
    }

    /** Same as {@link #face(Direction, Vector3f, Vector3f)}, but in pixels ({@code 0..16}). */
    public static Quad facePx(Direction side, float fromX, float fromY, float fromZ, float toX, float toY, float toZ) {
        return face(side, fromX / 16f, fromY / 16f, fromZ / 16f, toX / 16f, toY / 16f, toZ / 16f);
    }

    /**
     * Creates a quad from four arbitrary corners in the order top left, bottom left, bottom right, top right
     * (counterclockwise seen from the front). The positions are copied. The normal is the geometric normal of
     * the corners, the UVs span the whole texture.
     */
    public static Quad of(Vector3f topLeft, Vector3f bottomLeft, Vector3f bottomRight, Vector3f topRight) {
        Quad quad = new Quad();
        quad.setPositions(
            topLeft.x(), topLeft.y(), topLeft.z(),
            bottomLeft.x(), bottomLeft.y(), bottomLeft.z(),
            bottomRight.x(), bottomRight.y(), bottomRight.z(),
            topRight.x(), topRight.y(), topRight.z()
        );
        Vector3f n = quad.geometricNormal();
        quad.normal(n.x(), n.y(), n.z());
        quad.uv(0, 0, 1, 1);
        return quad;
    }

    /**
     * Creates a quad from four corners with an explicit normal. See {@link #of(Vector3f, Vector3f, Vector3f, Vector3f)}.
     */
    public static Quad of(Vector3f topLeft, Vector3f bottomLeft, Vector3f bottomRight, Vector3f topRight, Vector3f normal) {
        return of(topLeft, bottomLeft, bottomRight, topRight).normal(normal);
    }

    /**
     * Reads a baked quad, including all extended data of DragonLib ({@link DLBakedQuad}).
     * The render type is {@link RenderType#solid()} and can be changed with {@link #renderType(RenderType)}.
     *
     * @param cullface the side the quad was returned for by {@code BakedModel.getQuads}, or {@code null}
     */
    public static Quad of(BakedQuad baked, @Nullable Direction cullface) {
        Quad quad = new Quad();
        int[] data = baked.getVertices();
        TextureAtlasSprite sprite = baked.getSprite();
        float u0 = sprite.getU0(), v0 = sprite.getV0();
        float du = sprite.getU1() - u0, dv = sprite.getV1() - v0;

        float[] pos = new float[3];
        float[] normal = new float[3];
        float[] uv = new float[2];
        int[] color = new int[4];
        int[] light = new int[2];
        for (int i = 0; i < VERTEX_COUNT; i++) {
            ModelUtils.unpackPosition(data, pos, i);
            ModelUtils.unpackNormals(data, normal, i);
            ModelUtils.unpackUV(data, uv, i);
            ModelUtils.unpackColor(data, color, i);
            ModelUtils.unpackLight(data, light, i);
            quad.position(i, pos[0], pos[1], pos[2]);
            quad.uv(i, du == 0 ? 0 : (uv[0] - u0) / du, dv == 0 ? 0 : (uv[1] - v0) / dv);
            quad.colors[i] = (color[3] & 0xFF) << 24 | (color[0] & 0xFF) << 16 | (color[1] & 0xFF) << 8 | (color[2] & 0xFF);
            quad.lights[i] = LightTexture.pack(light[0], light[1]);
            quad.setNormal(i, normal[0], normal[1], normal[2]);
        }
        if (quad.normalAt(0).lengthSquared() < 1.0E-6f) {
            Vector3f n = quad.geometricNormal();
            quad.normal(n.x(), n.y(), n.z());
        }
        quad.material = new Material(sprite.atlasLocation(), sprite.contents().name());
        quad.tintIndex = baked.getTintIndex();
        quad.shade = baked.isShade();
        quad.direction = baked.getDirection();
        quad.cullface = cullface;
        if (baked instanceof DLBakedQuad ext) {
            quad.ambientOcclusion = ext.isAmbientOcclusion();
            quad.emissive = ext.isEmissive();
            quad.tags.addAll(ext.getTags());
        }
        return quad;
    }

    /** A deep copy of this quad. */
    public Quad copy() {
        Quad quad = new Quad();
        System.arraycopy(positions, 0, quad.positions, 0, positions.length);
        System.arraycopy(uvs, 0, quad.uvs, 0, uvs.length);
        System.arraycopy(normals, 0, quad.normals, 0, normals.length);
        System.arraycopy(colors, 0, quad.colors, 0, colors.length);
        System.arraycopy(lights, 0, quad.lights, 0, lights.length);
        quad.uvRect = uvRect == null ? null : uvRect.clone();
        quad.uvRotation = uvRotation;
        quad.material = material;
        quad.standaloneTexture = standaloneTexture;
        quad.tintIndex = tintIndex;
        quad.shade = shade;
        quad.ambientOcclusion = ambientOcclusion;
        quad.emissive = emissive;
        quad.tags.addAll(tags);
        quad.cullface = cullface;
        quad.direction = direction;
        quad.renderType = renderType;
        return quad;
    }

    /** Sets the position of one vertex, in block units. */
    public Quad position(int vertex, float x, float y, float z) {
        checkVertex(vertex);
        positions[vertex * 3] = x;
        positions[vertex * 3 + 1] = y;
        positions[vertex * 3 + 2] = z;
        return this;
    }

    /** Sets the position of one vertex, in block units. The vector is copied. */
    public Quad position(int vertex, Vector3f position) {
        return position(vertex, position.x(), position.y(), position.z());
    }

    /** Sets the normal of all vertices. It is normalized. */
    public Quad normal(float x, float y, float z) {
        for (int i = 0; i < VERTEX_COUNT; i++) {
            setNormal(i, x, y, z);
        }
        return this;
    }

    /** Sets the normal of all vertices. It is normalized, the vector is copied. */
    public Quad normal(Vector3f normal) {
        return normal(normal.x(), normal.y(), normal.z());
    }

    /** Sets the normal of one vertex, e.g. for smooth shading. It is normalized. */
    public Quad normal(int vertex, float x, float y, float z) {
        checkVertex(vertex);
        setNormal(vertex, x, y, z);
        return this;
    }

    /** Sets the normal of all vertices to the geometric normal of the corners (counterclockwise = front). */
    public Quad recalculateNormal() {
        Vector3f n = geometricNormal();
        return normal(n.x(), n.y(), n.z());
    }

    /**
     * Turns the quad around: reverses the vertex order and negates the normals. The UVs stay with their vertices,
     * so the texture appears mirrored when seen from the new front.
     */
    public Quad flip() {
        swapVertices(1, 3);
        for (int i = 0; i < normals.length; i++) {
            normals[i] = -normals[i];
        }
        if (direction != null) {
            direction = direction.getOpposite();
        }
        uvRect = null;
        return this;
    }

    /**
     * {@inheritDoc}
     * <p>
     * The {@link #cullface()} and an explicit {@link #direction(Direction)} are rotated as well.
     */
    @Override
    public Quad transform(Matrix4f matrix) {
        Vector3f v = new Vector3f();
        for (int i = 0; i < VERTEX_COUNT; i++) {
            matrix.transformPosition(v.set(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2]));
            position(i, v.x, v.y, v.z);
        }
        if (Math.abs(matrix.determinant3x3()) > 1.0E-12f) {
            Matrix3f normalMatrix = Mesh.normalMatrix(matrix);
            for (int i = 0; i < VERTEX_COUNT; i++) {
                normalMatrix.transform(v.set(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2]));
                setNormal(i, v.x, v.y, v.z);
            }
        }
        if (cullface != null) {
            cullface = Direction.rotate(matrix, cullface);
        }
        if (direction != null) {
            direction = Direction.rotate(matrix, direction);
        }
        if (matrix.determinant3x3() < 0) {
            swapVertices(1, 3);
            uvRect = null;
        }
        return this;
    }

    /** Whether all four vertices are on one plane. */
    public boolean isPlanar() {
        Vector3f p0 = positionAt(0);
        Vector3f n = geometricNormal();
        for (int i = 1; i < VERTEX_COUNT; i++) {
            if (Math.abs(positionAt(i).sub(p0).dot(n)) > 1.0E-5f) {
                return false;
            }
        }
        return true;
    }

    /**
     * Splits this quad into two triangles, each stored as a quad with one doubled vertex, as Minecraft does.
     * Useful for quads that are not {@link #isPlanar() planar}. This quad is not changed.
     *
     * @param alternate {@code false} splits along the diagonal from vertex 0 to 2, {@code true} along 1 to 3
     */
    public List<Quad> triangulate(boolean alternate) {
        return alternate
            ? List.of(copy().selectVertices(0, 0, 1, 3), copy().selectVertices(1, 1, 2, 3))
            : List.of(copy().selectVertices(0, 1, 2, 2), copy().selectVertices(0, 0, 2, 3));
    }

    /**
     * Sets the {@link #cullface()} to the side of the block this quad lies on, if it lies flat on the border of the
     * block space ({@code 0..1}) and faces outwards. Otherwise the cullface is not changed.
     */
    public Quad autoCullface() {
        final float eps = 1.0E-4f;
        Direction side = Direction.getNearest(averageNormal().x, averageNormal().y, averageNormal().z);
        int axis = side.getAxis().ordinal();
        float plane = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        for (int i = 0; i < VERTEX_COUNT; i++) {
            if (Math.abs(positions[i * 3 + axis] - plane) > eps) {
                return this;
            }
            for (int a = 0; a < 3; a++) {
                float c = positions[i * 3 + a];
                if (c < -eps || c > 1 + eps) {
                    return this;
                }
            }
        }
        cullface = side;
        return this;
    }


    /**
     * Maps a rectangle of the texture onto the quad, like {@code "uv": [u0, v0, u1, v1]} in JSON models, but relative
     * ({@code 0..1}). {@code (u0, v0)} lands on the top left vertex, {@code (u1, v1)} on the bottom right one.
     * Swap the values to mirror the texture. A {@link #uvRotation(int)} is kept.
     */
    public Quad uv(float u0, float v0, float u1, float v1) {
        uvRect = new float[] { u0, v0, u1, v1 };
        applyUvRect();
        return this;
    }

    /** Same as {@link #uv(float, float, float, float)}, but in pixels ({@code 0..16}). */
    public Quad uvPx(float u0, float v0, float u1, float v1) {
        return uv(u0 / 16f, v0 / 16f, u1 / 16f, v1 / 16f);
    }

    /** Sets the texture coordinates of one vertex, relative to the texture ({@code 0..1}). */
    public Quad uv(int vertex, float u, float v) {
        checkVertex(vertex);
        uvs[vertex * 2] = u;
        uvs[vertex * 2 + 1] = v;
        uvRect = null;
        return this;
    }

    /**
     * Rotates the texture clockwise in steps of 90 degrees, like {@code "rotation"} of a face in JSON models.
     * The rotation is absolute: calling it twice with 90 results in 90, not 180.
     */
    public Quad uvRotation(int degrees) {
        if (degrees % 90 != 0) {
            throw new IllegalArgumentException("The UV rotation must be a multiple of 90 degrees, but was " + degrees);
        }
        int rotation = Math.floorMod(degrees, 360);
        if (uvRect != null) {
            uvRotation = rotation;
            applyUvRect();
        } else {
            int steps = Math.floorMod(rotation - uvRotation, 360) / 90;
            uvRotation = rotation;
            float[] old = uvs.clone();
            for (int i = 0; i < VERTEX_COUNT; i++) {
                int from = (i + steps) % VERTEX_COUNT;
                uvs[i * 2] = old[from * 2];
                uvs[i * 2 + 1] = old[from * 2 + 1];
            }
        }
        return this;
    }

    /**
     * Sets UVs that keep the texture at its original scale: one block shows the whole texture. The UV rectangle
     * starts at the top left corner. See {@link #autoUv(int, float)}.
     */
    public Quad autoUv() {
        return autoUv(TOP_LEFT, 1);
    }

    /**
     * Sets UVs that keep the texture at a fixed scale, based on the length of the edges, so that smaller quads show
     * a smaller part of the texture instead of a squeezed one.
     *
     * @param alignCorner the vertex ({@link #TOP_LEFT} etc.) whose texture corner the UV rectangle starts at
     * @param scale       the size in block units that the whole texture covers, e.g. {@code 1} for one block
     */
    public Quad autoUv(int alignCorner, float scale) {
        checkVertex(alignCorner);
        float width = Math.min(Math.max(Math.min(edge(EDGE_TOP).length(), edge(EDGE_BOTTOM).length()) / scale, 0), 1);
        float height = Math.min(Math.max(Math.min(edge(EDGE_LEFT).length(), edge(EDGE_RIGHT).length()) / scale, 0), 1);
        boolean right = alignCorner == TOP_RIGHT || alignCorner == BOTTOM_RIGHT;
        boolean bottom = alignCorner == BOTTOM_LEFT || alignCorner == BOTTOM_RIGHT;
        float u0 = right ? 1 - width : 0;
        float v0 = bottom ? 1 - height : 0;
        return uv(u0, v0, u0 + width, v0 + height);
    }

    private void applyUvRect() {
        int shift = uvRotation / 90;
        for (int i = 0; i < VERTEX_COUNT; i++) {
            int corner = (i + shift) % VERTEX_COUNT;
            uvs[i * 2] = corner == TOP_LEFT || corner == BOTTOM_LEFT ? uvRect[0] : uvRect[2];
            uvs[i * 2 + 1] = corner == TOP_LEFT || corner == TOP_RIGHT ? uvRect[1] : uvRect[3];
        }
    }


    /** Uses a sprite of the block atlas, like {@code "texture"} in JSON models (e.g. {@code minecraft:block/stone}). */
    public Quad texture(ResourceLocation blockAtlasSprite) {
        return texture(new Material(InventoryMenu.BLOCK_ATLAS, blockAtlasSprite));
    }

    /** Uses a sprite of any atlas. */
    public Quad texture(Material material) {
        this.material = Objects.requireNonNull(material);
        this.standaloneTexture = null;
        return this;
    }

    /** Uses the given sprite. Only the atlas and the name of the sprite are stored, it is looked up again when used. */
    public Quad texture(TextureAtlasSprite sprite) {
        return texture(new Material(sprite.atlasLocation(), sprite.contents().name()));
    }

    /**
     * Uses a texture that is not on an atlas (e.g. {@code mymod:textures/gui/image.png}). The UVs are passed to
     * {@link #emit} as they are. Such quads can't be {@link #bake baked}, they can only be rendered directly.
     */
    public Quad standaloneTexture(ResourceLocation texture) {
        this.standaloneTexture = Objects.requireNonNull(texture);
        this.material = null;
        return this;
    }

    /** Sets the color of all vertices, ARGB. It is multiplied with the texture. */
    public Quad color(int argb) {
        for (int i = 0; i < VERTEX_COUNT; i++) {
            colors[i] = argb;
        }
        return this;
    }

    /** Sets the color of one vertex, ARGB. */
    public Quad color(int vertex, int argb) {
        checkVertex(vertex);
        colors[vertex] = argb;
        return this;
    }

    /**
     * Sets a fixed light value of all vertices (see {@link LightTexture#pack(int, int)}). When rendered, the brighter
     * one of this value and the light of the environment is used for each channel. {@code 0} means no fixed light.
     */
    public Quad light(int packedLight) {
        for (int i = 0; i < VERTEX_COUNT; i++) {
            lights[i] = packedLight;
        }
        return this;
    }

    /** Sets a fixed light value of one vertex. See {@link #light(int)}. */
    public Quad light(int vertex, int packedLight) {
        checkVertex(vertex);
        lights[vertex] = packedLight;
        return this;
    }

    /** The tint index for block and item colors, like {@code "tintindex"} in JSON models. {@code -1} for none. */
    public Quad tintIndex(int tintIndex) {
        this.tintIndex = tintIndex;
        return this;
    }

    /** Whether the directional shading of vanilla is applied, like {@code "shade"} in JSON models. Default {@code true}. */
    public Quad shade(boolean shade) {
        this.shade = shade;
        return this;
    }

    /** Whether ambient occlusion is applied to this quad when it is baked. Default {@code true}. */
    public Quad ambientOcclusion(boolean ambientOcclusion) {
        this.ambientOcclusion = ambientOcclusion;
        return this;
    }

    /** Whether the quad glows: rendered at full brightness without shading. Default {@code false}. */
    public Quad emissive(boolean emissive) {
        this.emissive = emissive;
        return this;
    }

    /** Adds tags to this quad, e.g. to find it again later. Tags are kept when the quad is baked. */
    public Quad tag(String... tags) {
        Collections.addAll(this.tags, tags);
        return this;
    }

    /** Replaces all tags of this quad. */
    public Quad tags(Collection<String> tags) {
        this.tags.clear();
        this.tags.addAll(tags);
        return this;
    }

    /**
     * The side of the block at which the quad is hidden when the neighbor block covers it, like {@code "cullface"}
     * in JSON models. {@code null} (default) never culls it. See also {@link #autoCullface()}.
     */
    public Quad cullface(@Nullable Direction cullface) {
        this.cullface = cullface;
        return this;
    }

    /**
     * The direction used by Minecraft for shading. By default, it is the direction closest to the normal, which is
     * almost always correct. {@code null} restores the default.
     */
    public Quad direction(@Nullable Direction direction) {
        this.direction = direction;
        return this;
    }

    /** The chunk render type the quad is placed in by {@link DLModel}. Default {@link RenderType#solid()}. */
    public Quad renderType(RenderType renderType) {
        this.renderType = Objects.requireNonNull(renderType);
        return this;
    }


    public Vector3f positionAt(int vertex) {
        checkVertex(vertex);
        return new Vector3f(positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2]);
    }

    public Vector2f uvAt(int vertex) {
        checkVertex(vertex);
        return new Vector2f(uvs[vertex * 2], uvs[vertex * 2 + 1]);
    }

    public Vector3f normalAt(int vertex) {
        checkVertex(vertex);
        return new Vector3f(normals[vertex * 3], normals[vertex * 3 + 1], normals[vertex * 3 + 2]);
    }

    public int colorAt(int vertex) {
        checkVertex(vertex);
        return colors[vertex];
    }

    public int lightAt(int vertex) {
        checkVertex(vertex);
        return lights[vertex];
    }

    @Override
    public List<Vector3f> positions() {
        List<Vector3f> result = new ArrayList<>(VERTEX_COUNT);
        for (int i = 0; i < VERTEX_COUNT; i++) {
            result.add(positionAt(i));
        }
        return result;
    }

    /**
     * The edge from vertex {@code index} to the next one: {@code 0} left, {@code 1} bottom, {@code 2} right, {@code 3} top
     * (see the constants {@link #EDGE_LEFT} etc.).
     */
    public Edge edge(int index) {
        checkVertex(index);
        return new Edge(positionAt(index), positionAt((index + 1) % VERTEX_COUNT));
    }

    /** All four edges, see {@link #edge(int)}. */
    public List<Edge> edges() {
        return List.of(edge(0), edge(1), edge(2), edge(3));
    }

    /** The UV rotation in degrees, see {@link #uvRotation(int)}. */
    public int uvRotation() {
        return uvRotation;
    }

    /** The sprite used, or {@code null} if a standalone texture or no texture is used. */
    public @Nullable Material material() {
        return material;
    }

    public @Nullable ResourceLocation standaloneTexture() {
        return standaloneTexture;
    }

    /** The location of the texture: the name of the sprite, the standalone texture, or that of {@link #DEFAULT_MATERIAL}. */
    public ResourceLocation textureLocation() {
        if (standaloneTexture != null) {
            return standaloneTexture;
        }
        return (material == null ? DEFAULT_MATERIAL : material).texture();
    }

    public int tintIndex() {
        return tintIndex;
    }

    public boolean isTinted() {
        return tintIndex >= 0;
    }

    public boolean shade() {
        return shade;
    }

    public boolean ambientOcclusion() {
        return ambientOcclusion;
    }

    public boolean emissive() {
        return emissive;
    }

    /** The tags of this quad, unmodifiable. */
    public List<String> tags() {
        return Collections.unmodifiableList(tags);
    }

    public boolean hasTag(String tag) {
        return tags.contains(tag);
    }

    public @Nullable Direction cullface() {
        return cullface;
    }

    /** The explicitly set direction or the direction closest to the normal. Never {@code null}. */
    public Direction direction() {
        if (direction != null) {
            return direction;
        }
        Vector3f n = averageNormal();
        return Direction.getNearest(n.x, n.y, n.z);
    }

    public RenderType renderType() {
        return renderType == null ? RenderType.solid() : renderType;
    }


    /** Bakes this quad with the sprites of the loaded atlases. See {@link #bake(Function)}. */
    public BakedQuad bake() {
        return bake(Material::sprite);
    }

    /**
     * Bakes this quad for chunk rendering. The result is a {@link DLBakedQuad} that keeps ambient occlusion,
     * emissive and the tags. Shading and ambient occlusion are applied by Minecraft afterwards.
     *
     * @param sprites resolves the sprite of a material, e.g. the sprite getter passed to a model loader
     * @throws IllegalStateException if the quad uses a {@link #standaloneTexture standalone texture}
     */
    public BakedQuad bake(Function<Material, TextureAtlasSprite> sprites) {
        if (standaloneTexture != null) {
            throw new IllegalStateException("Quads with a standalone texture (" + standaloneTexture + ") can't be baked, they can only be rendered directly with emit().");
        }
        TextureAtlasSprite sprite = sprites.apply(material == null ? DEFAULT_MATERIAL : material);
        float u0 = sprite.getU0(), v0 = sprite.getV0();
        float du = sprite.getU1() - u0, dv = sprite.getV1() - v0;

        int[] data = new int[VERTEX_COUNT * ModelUtils.STRIDE];
        for (int i = 0; i < VERTEX_COUNT; i++) {
            int color = colors[i];
            ModelUtils.packPosition(new float[] { positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2] }, data, i);
            ModelUtils.packUV(new float[] { u0 + uvs[i * 2] * du, v0 + uvs[i * 2 + 1] * dv }, data, i);
            ModelUtils.packNormals(new float[] { normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2] }, data, i);
            ModelUtils.packColor(new int[] { color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, color >>> 24 }, data, i);
            ModelUtils.packLight(new int[] { LightTexture.block(lights[i]), LightTexture.sky(lights[i]) }, data, i);
        }
        return DLBakedQuad.create(data, tintIndex, direction(), sprite, shade, ambientOcclusion, emissive, List.copyOf(tags));
    }

    /**
     * Writes this quad into a vertex consumer, e.g. in a block entity renderer. All elements are written
     * (position, color, UV, overlay, light, normal), the consumer ignores those its format doesn't have.
     * No shading or ambient occlusion is applied: use a render type with lighting (e.g. {@code entityCutout}),
     * or {@link Mesh#emitInWorld} to light the quad exactly like a block in the world.
     *
     * @param pose         transforms the positions
     * @param normalMatrix transforms the normals, see {@link Mesh#normalMatrix(Matrix4f)}
     * @param light        the light of the environment, combined with the fixed {@link #light(int) light} of the quad.
     *                     Emissive quads always use full brightness.
     * @param tints        maps the {@link #tintIndex()} to an RGB color, or {@code null} to ignore tints
     */
    public void emit(Matrix4f pose, Matrix3f normalMatrix, VertexConsumer consumer, int light, int overlay, @Nullable IntUnaryOperator tints) {
        int[] vertexLight = new int[VERTEX_COUNT];
        for (int i = 0; i < VERTEX_COUNT; i++) {
            vertexLight[i] = emissive ? LightTexture.FULL_BRIGHT : maxLight(light, lights[i]);
        }
        write(pose, normalMatrix, consumer, FULL_BRIGHTNESS, vertexLight, overlay, tints);
    }

    private static final float[] FULL_BRIGHTNESS = { 1, 1, 1, 1 };

    /** Emits with the light of the world, see {@link Mesh#emitInWorld}. The positions must be relative to the block. */
    void emitInWorld(Matrix4f pose, Matrix3f normalMatrix, VertexConsumer consumer, BlockLighting lighting, int overlay, @Nullable IntUnaryOperator tints) {
        lighting.calculate(this);
        int[] vertexLight = new int[VERTEX_COUNT];
        for (int i = 0; i < VERTEX_COUNT; i++) {
            vertexLight[i] = maxLight(lighting.light[i], lights[i]);
        }
        write(pose, normalMatrix, consumer, lighting.brightness, vertexLight, overlay, tints);
    }

    private void write(Matrix4f pose, Matrix3f normalMatrix, VertexConsumer consumer, float[] brightness, int[] vertexLight, int overlay, @Nullable IntUnaryOperator tints) {
        float u0 = 0, v0 = 0, du = 1, dv = 1;
        if (standaloneTexture == null) {
            TextureAtlasSprite sprite = (material == null ? DEFAULT_MATERIAL : material).sprite();
            u0 = sprite.getU0();
            v0 = sprite.getV0();
            du = sprite.getU1() - u0;
            dv = sprite.getV1() - v0;
        }
        int tint = tints != null && isTinted() ? tints.applyAsInt(tintIndex) : 0xFFFFFF;
        float tr = (tint >> 16 & 0xFF) / 255f, tg = (tint >> 8 & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;

        Vector4f p = new Vector4f();
        Vector3f n = new Vector3f();
        for (int i = 0; i < VERTEX_COUNT; i++) {
            pose.transform(p.set(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2], 1));
            normalMatrix.transform(n.set(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2]));
            if (n.lengthSquared() > 0) {
                n.normalize();
            }
            int c = colors[i];
            float b = brightness[i];
            consumer.addVertex(p.x(), p.y(), p.z())
                    .setColor((c >> 16 & 0xFF) / 255f * tr * b, (c >> 8 & 0xFF) / 255f * tg * b, (c & 0xFF) / 255f * tb * b, (c >>> 24) / 255f)
                    .setUv(u0 + uvs[i * 2] * du, v0 + uvs[i * 2 + 1] * dv)
                    .setOverlay(overlay)
                    .setLight(vertexLight[i])
                    .setNormal(n.x(), n.y(), n.z());
        }
    }


    private static int maxLight(int a, int b) {
        return LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)), Math.max(LightTexture.sky(a), LightTexture.sky(b)));
    }

    private static void checkVertex(int vertex) {
        if (vertex < 0 || vertex >= VERTEX_COUNT) {
            throw new IndexOutOfBoundsException("Vertex index " + vertex + " is out of range 0.." + (VERTEX_COUNT - 1));
        }
    }

    private void setPositions(float... values) {
        System.arraycopy(values, 0, positions, 0, positions.length);
    }

    private void setNormal(int vertex, float x, float y, float z) {
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len > 1.0E-6f) {
            x /= len;
            y /= len;
            z /= len;
        }
        normals[vertex * 3] = x;
        normals[vertex * 3 + 1] = y;
        normals[vertex * 3 + 2] = z;
    }

    /** Normal from the diagonals: robust for quads with a doubled vertex (triangles). */
    private Vector3f geometricNormal() {
        Vector3f d1 = positionAt(2).sub(positionAt(0));
        Vector3f d2 = positionAt(3).sub(positionAt(1));
        Vector3f n = d1.cross(d2);
        return n.lengthSquared() > 0 ? n.normalize() : n;
    }

    private Vector3f averageNormal() {
        Vector3f n = new Vector3f();
        for (int i = 0; i < VERTEX_COUNT; i++) {
            n.add(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2]);
        }
        return n.lengthSquared() > 0 ? n.normalize() : geometricNormal();
    }

    private void swapVertices(int a, int b) {
        swap(positions, 3, a, b);
        swap(normals, 3, a, b);
        swap(uvs, 2, a, b);
        int c = colors[a]; colors[a] = colors[b]; colors[b] = c;
        int l = lights[a]; lights[a] = lights[b]; lights[b] = l;
    }

    private static void swap(float[] array, int stride, int a, int b) {
        for (int k = 0; k < stride; k++) {
            float t = array[a * stride + k];
            array[a * stride + k] = array[b * stride + k];
            array[b * stride + k] = t;
        }
    }

    /** Rebuilds the vertices from the given old vertex indices. */
    private Quad selectVertices(int... indices) {
        Quad old = copy();
        for (int i = 0; i < VERTEX_COUNT; i++) {
            int j = indices[i];
            System.arraycopy(old.positions, j * 3, positions, i * 3, 3);
            System.arraycopy(old.normals, j * 3, normals, i * 3, 3);
            System.arraycopy(old.uvs, j * 2, uvs, i * 2, 2);
            colors[i] = old.colors[j];
            lights[i] = old.lights[j];
        }
        uvRect = null;
        return this;
    }

    @Override
    public String toString() {
        return "Quad[" + direction() + ", texture=" + textureLocation() + ", tags=" + tags + "]";
    }
}
