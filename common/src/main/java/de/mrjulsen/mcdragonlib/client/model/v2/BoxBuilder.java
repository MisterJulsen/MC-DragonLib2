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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.joml.Vector3f;

import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/**
 * Configures a box, the equivalent of an element in a JSON model. Created by {@link Mesh#box(Vector3f, Vector3f, Consumer)}.
 * <p>
 * All six faces exist from the start, created by {@link Quad#face}, so they have the same vertex positions and
 * default UVs as in vanilla. Each face is a normal {@link Quad} and can be changed with all its methods:
 * <pre>{@code
 * mesh.box(from, to, b -> b
 *     .all(texture)
 *     .face(Direction.NORTH, f -> f.uvPx(0, 0, 16, 16).uvRotation(90).cullface(Direction.NORTH))
 *     .remove(Direction.DOWN));
 * }</pre>
 */
public final class BoxBuilder {

    private final Map<Direction, Quad> faces = new EnumMap<>(Direction.class);
    private final Vector3f from;
    private final Vector3f to;

    private Direction.Axis rotationAxis;
    private float rotationAngle;
    private Vector3f rotationOrigin;
    private boolean rotationRescale;

    BoxBuilder(Vector3f from, Vector3f to) {
        this.from = new Vector3f(from);
        this.to = new Vector3f(to);
        for (Direction side : Direction.values()) {
            faces.put(side, Quad.face(side, from, to));
        }
    }

    /** Uses the sprite of the block atlas on all faces. */
    public BoxBuilder all(ResourceLocation blockAtlasSprite) {
        return each(q -> q.texture(blockAtlasSprite));
    }

    /** Uses the material on all faces. */
    public BoxBuilder all(Material material) {
        return each(q -> q.texture(material));
    }

    /** Uses the sprite of the block atlas on one face. */
    public BoxBuilder texture(Direction side, ResourceLocation blockAtlasSprite) {
        return face(side, q -> q.texture(blockAtlasSprite));
    }

    /** Changes one face. Does nothing if the face was {@link #remove removed}. */
    public BoxBuilder face(Direction side, Consumer<Quad> config) {
        Quad quad = faces.get(side);
        if (quad != null) {
            config.accept(quad);
        }
        return this;
    }

    /** Changes all remaining faces. */
    public BoxBuilder each(Consumer<Quad> config) {
        faces.values().forEach(config);
        return this;
    }

    /** Removes faces, e.g. the ones that are never visible. */
    public BoxBuilder remove(Direction... sides) {
        for (Direction side : sides) {
            faces.remove(side);
        }
        return this;
    }

    /** Keeps only the given faces. */
    public BoxBuilder only(Direction... sides) {
        Map<Direction, Quad> kept = new EnumMap<>(Direction.class);
        for (Direction side : sides) {
            Quad quad = faces.get(side);
            if (quad != null) {
                kept.put(side, quad);
            }
        }
        faces.clear();
        faces.putAll(kept);
        return this;
    }

    /**
     * Sets the cullface of every face that lies on the border of the block to that side. Shortcut for
     * {@code each(Quad::autoCullface)}.
     */
    public BoxBuilder cull() {
        return each(Quad::autoCullface);
    }

    /**
     * Rotates the box like {@code "rotation"} of an element in a JSON model. It is applied after everything else,
     * so UVs and cullfaces refer to the unrotated box, just like in JSON models.
     *
     * @param degrees counterclockwise when looking from the positive end of the axis towards the origin.
     *                Unlike vanilla, any angle is allowed.
     * @param origin  in block units
     */
    public BoxBuilder rotate(Direction.Axis axis, float degrees, Vector3f origin) {
        return rotate(axis, degrees, origin, false);
    }

    /** See {@link #rotate(Direction.Axis, float, Vector3f)} and {@link Transformable#rotate(Direction.Axis, float, Vector3f, boolean)}. */
    public BoxBuilder rotate(Direction.Axis axis, float degrees, Vector3f origin, boolean rescale) {
        this.rotationAxis = axis;
        this.rotationAngle = degrees;
        this.rotationOrigin = new Vector3f(origin);
        this.rotationRescale = rescale;
        return this;
    }

    /** The first corner of the box, in block units. */
    public Vector3f from() {
        return new Vector3f(from);
    }

    /** The second corner of the box, in block units. */
    public Vector3f to() {
        return new Vector3f(to);
    }

    List<Quad> build() {
        List<Quad> result = new ArrayList<>(faces.values());
        if (rotationAxis != null && rotationAngle != 0) {
            for (Quad quad : result) {
                Direction cullface = quad.cullface();
                quad.rotate(rotationAxis, rotationAngle, rotationOrigin, rotationRescale);
                quad.cullface(cullface);
            }
        }
        return result;
    }
}
