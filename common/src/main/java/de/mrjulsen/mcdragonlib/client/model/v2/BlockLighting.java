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

import java.util.BitSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Calculates the light of quads the same way as {@link ModelBlockRenderer} does for blocks in the world:
 * smooth lighting with ambient occlusion, or flat lighting, plus the directional shading.
 * One instance is reused for all quads of one render call. Not thread safe.
 */
final class BlockLighting {

    private final BlockAndTintGetter level;
    private final BlockState state;
    private final BlockPos pos;
    private final boolean smooth;

    private final ModelBlockRenderer.AmbientOcclusionFace aoFace = new ModelBlockRenderer.AmbientOcclusionFace();
    private final float[] shape = new float[Direction.values().length * 2];
    private final BitSet flags = new BitSet(3);
    private final BlockPos.MutableBlockPos lightPos = new BlockPos.MutableBlockPos();

    final float[] brightness = new float[Quad.VERTEX_COUNT];
    final int[] light = new int[Quad.VERTEX_COUNT];

    BlockLighting(BlockAndTintGetter level, BlockState state, BlockPos pos) {
        this.level = level;
        this.state = state;
        this.pos = pos;
        this.smooth = Minecraft.useAmbientOcclusion() && state.getLightEmission() == 0;
    }

    /** Calculates the light of a quad whose positions are relative to the block ({@code 0..1}, world orientation). */
    void calculate(Quad quad) {
        if (quad.emissive()) {
            for (int i = 0; i < Quad.VERTEX_COUNT; i++) {
                brightness[i] = 1;
                light[i] = LightTexture.FULL_BRIGHT;
            }
            return;
        }

        Direction direction = quad.direction();
        calculateShape(quad, direction);

        if (smooth && quad.ambientOcclusion()) {
            aoFace.calculate(level, state, pos, direction, shape, flags, quad.shade());
            for (int i = 0; i < Quad.VERTEX_COUNT; i++) {
                brightness[i] = aoFace.brightness[i];
                light[i] = aoFace.lightmap[i];
            }
        } else {
            if (quad.cullface() != null) {
                lightPos.setWithOffset(pos, quad.cullface());
            } else if (flags.get(0)) {
                lightPos.setWithOffset(pos, direction);
            } else {
                lightPos.set(pos);
            }
            int packedLight = LevelRenderer.getLightColor(level, state, lightPos);
            float shade = level.getShade(direction, quad.shade());
            for (int i = 0; i < Quad.VERTEX_COUNT; i++) {
                brightness[i] = shade;
                light[i] = packedLight;
            }
        }
    }

    /** Same as {@code ModelBlockRenderer.calculateShape}. */
    private void calculateShape(Quad quad, Direction direction) {
        float minX = 32, minY = 32, minZ = 32, maxX = -32, maxY = -32, maxZ = -32;
        for (int i = 0; i < Quad.VERTEX_COUNT; i++) {
            var p = quad.positionAt(i);
            minX = Math.min(minX, p.x);
            minY = Math.min(minY, p.y);
            minZ = Math.min(minZ, p.z);
            maxX = Math.max(maxX, p.x);
            maxY = Math.max(maxY, p.y);
            maxZ = Math.max(maxZ, p.z);
        }

        int n = Direction.values().length;
        shape[Direction.WEST.get3DDataValue()] = minX;
        shape[Direction.EAST.get3DDataValue()] = maxX;
        shape[Direction.DOWN.get3DDataValue()] = minY;
        shape[Direction.UP.get3DDataValue()] = maxY;
        shape[Direction.NORTH.get3DDataValue()] = minZ;
        shape[Direction.SOUTH.get3DDataValue()] = maxZ;
        shape[Direction.WEST.get3DDataValue() + n] = 1 - minX;
        shape[Direction.EAST.get3DDataValue() + n] = 1 - maxX;
        shape[Direction.DOWN.get3DDataValue() + n] = 1 - minY;
        shape[Direction.UP.get3DDataValue() + n] = 1 - maxY;
        shape[Direction.NORTH.get3DDataValue() + n] = 1 - minZ;
        shape[Direction.SOUTH.get3DDataValue() + n] = 1 - maxZ;

        final float min = 1.0E-4F, max = 0.9999F;
        switch (direction) {
            case DOWN -> {
                flags.set(1, minX >= min || minZ >= min || maxX <= max || maxZ <= max);
                flags.set(0, minY == maxY && (minY < min || isFullBlock()));
            }
            case UP -> {
                flags.set(1, minX >= min || minZ >= min || maxX <= max || maxZ <= max);
                flags.set(0, minY == maxY && (maxY > max || isFullBlock()));
            }
            case NORTH -> {
                flags.set(1, minX >= min || minY >= min || maxX <= max || maxY <= max);
                flags.set(0, minZ == maxZ && (minZ < min || isFullBlock()));
            }
            case SOUTH -> {
                flags.set(1, minX >= min || minY >= min || maxX <= max || maxY <= max);
                flags.set(0, minZ == maxZ && (maxZ > max || isFullBlock()));
            }
            case WEST -> {
                flags.set(1, minY >= min || minZ >= min || maxY <= max || maxZ <= max);
                flags.set(0, minX == maxX && (minX < min || isFullBlock()));
            }
            case EAST -> {
                flags.set(1, minY >= min || minZ >= min || maxY <= max || maxZ <= max);
                flags.set(0, minX == maxX && (maxX > max || isFullBlock()));
            }
        }
    }

    private boolean isFullBlock() {
        return state.isCollisionShapeFullBlock(level, pos);
    }
}
