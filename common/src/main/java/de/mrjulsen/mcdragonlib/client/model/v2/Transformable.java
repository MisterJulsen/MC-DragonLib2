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

import java.util.List;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/**
 * Common transformations and queries of {@link Quad} and {@link Mesh}. All transformations are based on
 * {@link #transform(Matrix4f)}, so normals, cullfaces and the vertex order are always updated consistently.
 * <p>
 * All values are in block units (one block = {@code 1.0}). Angles are in degrees.
 *
 * @param <T> the implementing type, returned for chaining
 */
public interface Transformable<T extends Transformable<T>> {

    /**
     * Transforms all positions with {@code matrix} and all normals with its inverse transpose.
     * Matrices that mirror the geometry (negative determinant) keep the quads facing outwards.
     */
    T transform(Matrix4f matrix);

    /** Copies of all vertex positions. */
    List<Vector3f> positions();

    default T translate(float x, float y, float z) {
        return transform(new Matrix4f().translation(x, y, z));
    }

    default T translate(Vector3f offset) {
        return translate(offset.x(), offset.y(), offset.z());
    }

    /** Scales relative to the origin {@code (0, 0, 0)}. */
    default T scale(float x, float y, float z) {
        return transform(new Matrix4f().scaling(x, y, z));
    }

    /** Scales relative to {@code origin}. */
    default T scale(float x, float y, float z, Vector3f origin) {
        return transform(new Matrix4f().translation(origin).scale(x, y, z).translate(-origin.x(), -origin.y(), -origin.z()));
    }

    /** Rotates around {@code origin}. */
    default T rotate(Quaternionf rotation, Vector3f origin) {
        return transform(new Matrix4f().translation(origin).rotate(rotation).translate(-origin.x(), -origin.y(), -origin.z()));
    }

    /**
     * Rotates around an axis through {@code origin}, the same way as the {@code rotation} of an element in a JSON model.
     *
     * @param degrees counterclockwise when looking from the positive end of the axis towards the origin
     */
    default T rotate(Direction.Axis axis, float degrees, Vector3f origin) {
        return rotate(axis, degrees, origin, false);
    }

    /**
     * Rotates around an axis through {@code origin}, the same way as the {@code rotation} of an element in a JSON model.
     *
     * @param degrees counterclockwise when looking from the positive end of the axis towards the origin
     * @param rescale like {@code "rescale": true} in JSON models: stretches the geometry across the two other axes,
     *                so that a rotated full-size face still spans the whole block
     */
    default T rotate(Direction.Axis axis, float degrees, Vector3f origin, boolean rescale) {
        float rad = (float) Math.toRadians(degrees);
        Quaternionf rotation = switch (axis) {
            case X -> new Quaternionf().rotationX(rad);
            case Y -> new Quaternionf().rotationY(rad);
            case Z -> new Quaternionf().rotationZ(rad);
        };
        Matrix4f matrix = new Matrix4f().translation(origin);
        if (rescale && Math.abs(Math.cos(rad)) > 1.0E-6) {
            float s = (float) (1.0 / Math.abs(Math.cos(rad)));
            matrix.scale(axis == Direction.Axis.X ? 1 : s, axis == Direction.Axis.Y ? 1 : s, axis == Direction.Axis.Z ? 1 : s);
        }
        matrix.rotate(rotation).translate(-origin.x(), -origin.y(), -origin.z());
        return transform(matrix);
    }

    /** Mirrors across the plane perpendicular to {@code axis} at the given coordinate (e.g. {@code 0.5} for the block center). */
    default T mirror(Direction.Axis axis, float plane) {
        Vector3f origin = new Vector3f(axis == Direction.Axis.X ? plane : 0, axis == Direction.Axis.Y ? plane : 0, axis == Direction.Axis.Z ? plane : 0);
        return scale(axis == Direction.Axis.X ? -1 : 1, axis == Direction.Axis.Y ? -1 : 1, axis == Direction.Axis.Z ? -1 : 1, origin);
    }

    /** Mirrors through the origin: every position {@code p} becomes {@code -p}. The geometry keeps facing outwards. */
    default T invert() {
        return scale(-1, -1, -1);
    }

    /**
     * Rotates so that the former {@code -Z} axis points to {@code direction} (yaw around Y, then pitch around X).
     */
    default T rotateTo(Vector3f direction, Vector3f pivot) {
        Vector3f dir = new Vector3f(direction).normalize();
        float yaw = (float) Math.atan2(-dir.x, -dir.z);
        float pitch = (float) Math.asin(dir.y);
        return rotate(new Quaternionf().rotateY(yaw).rotateX(pitch), pivot);
    }

    /**
     * Rotates around the {@link #center()} so that the former {@code +Z} axis points to {@code targetAxis} and the former
     * {@code +Y} axis points as close as possible to {@code up}. If {@code up} is parallel to the target, the shortest
     * rotation is used.
     */
    default T alignToAxis(Vector3f targetAxis, Vector3f up) {
        Vector3f z = new Vector3f(targetAxis).normalize();
        Vector3f x = new Vector3f(up).cross(z);
        Quaternionf rotation;
        if (x.lengthSquared() < 1.0E-8f) {
            rotation = new Quaternionf().rotateTo(new Vector3f(0, 0, 1), z);
        } else {
            x.normalize();
            Vector3f y = new Vector3f(z).cross(x);
            rotation = new Quaternionf().setFromNormalized(new Matrix4f().set(
                x.x, x.y, x.z, 0,
                y.x, y.y, y.z, 0,
                z.x, z.y, z.z, 0,
                0, 0, 0, 1));
        }
        return rotate(rotation, center());
    }

    /**
     * Projects every position onto a plane, flattening the geometry. Normals are kept.
     *
     * @param planeNormal the normal of the plane, does not need to be normalized
     * @param planePoint  any point on the plane
     */
    default T projectOntoPlane(Vector3f planeNormal, Vector3f planePoint) {
        Vector3f n = new Vector3f(planeNormal).normalize();
        float d = n.dot(planePoint);
        Matrix4f projection = new Matrix4f()
            .m00(1 - n.x * n.x).m01(-n.x * n.y).m02(-n.x * n.z)
            .m10(-n.y * n.x).m11(1 - n.y * n.y).m12(-n.y * n.z)
            .m20(-n.z * n.x).m21(-n.z * n.y).m22(1 - n.z * n.z)
            .m30(n.x * d).m31(n.y * d).m32(n.z * d);
        return transform(projection);
    }

    /** The average of all vertex positions, or the origin if there are none. */
    default Vector3f center() {
        List<Vector3f> positions = positions();
        Vector3f center = new Vector3f();
        if (positions.isEmpty()) {
            return center;
        }
        positions.forEach(center::add);
        return center.div(positions.size());
    }

    /** Moves the geometry so that its {@link #center()} is at {@code target}. */
    default T centerTo(Vector3f target) {
        return translate(new Vector3f(target).sub(center()));
    }

    /** The bounding box of all vertices, or an empty box at the origin if there are none. */
    default AABB bounds() {
        List<Vector3f> positions = positions();
        if (positions.isEmpty()) {
            return new AABB(0, 0, 0, 0, 0, 0);
        }
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (Vector3f p : positions) {
            min.min(p);
            max.max(p);
        }
        return new AABB(min.x, min.y, min.z, max.x, max.y, max.z);
    }

    /**
     * Scales and moves the geometry so that its {@link #bounds()} become {@code 0..1} on every axis. Axes without
     * extent are only moved to {@code 0}.
     */
    default T normalize() {
        AABB box = bounds();
        float sx = (float) box.getXsize(), sy = (float) box.getYsize(), sz = (float) box.getZsize();
        return transform(new Matrix4f()
            .scaling(sx == 0 ? 1 : 1 / sx, sy == 0 ? 1 : 1 / sy, sz == 0 ? 1 : 1 / sz)
            .translate((float) -box.minX, (float) -box.minY, (float) -box.minZ));
    }

    /** Whether any vertex is closer than {@code threshold} to {@code point}. */
    default boolean contains(Vector3f point, float threshold) {
        for (Vector3f p : positions()) {
            if (p.distance(point) < threshold) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code other} has the same vertices at the same positions (vertex by vertex, within {@code threshold}).
     * Always {@code false} for the same instance.
     */
    default boolean overlaps(T other, float threshold) {
        if (other == this) {
            return false;
        }
        List<Vector3f> a = positions();
        List<Vector3f> b = other.positions();
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).distance(b.get(i)) > threshold) {
                return false;
            }
        }
        return true;
    }
}
