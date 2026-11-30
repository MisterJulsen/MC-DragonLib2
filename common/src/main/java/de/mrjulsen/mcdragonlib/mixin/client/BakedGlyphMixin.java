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

package de.mrjulsen.mcdragonlib.mixin.client;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.VertexConsumer;

import de.mrjulsen.mcdragonlib.client.util.ClippingVertexConsumer;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;

@Mixin(value = BakedGlyph.class, priority = 500)
public abstract class BakedGlyphMixin {

    @Shadow @Final private float u0;
    @Shadow @Final private float u1;
    @Shadow @Final private float v0;
    @Shadow @Final private float v1;
    @Shadow @Final private float left;
    @Shadow @Final private float right;
    @Shadow @Final private float up;
    @Shadow @Final private float down;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void dragonlib$renderClipped(boolean italic, float x, float y, Matrix4f matrix, VertexConsumer buffer, float red, float green, float blue, float alpha, int packedLight, CallbackInfo ci) {
        if (!(buffer instanceof ClippingVertexConsumer)) {
            return;
        }

        float x0 = x + left;
        float x1 = x + right;
        float y0 = y + up;
        float y1 = y + down;
        float slantTop = italic ? 1.0F - 0.25F * up : 0.0F;
        float slantBottom = italic ? 1.0F - 0.25F * down : 0.0F;

        buffer.addVertex(matrix, x0 + slantTop, y0, 0.0F).setColor(red, green, blue, alpha).setUv(u0, v0).setLight(packedLight);
        buffer.addVertex(matrix, x0 + slantBottom, y1, 0.0F).setColor(red, green, blue, alpha).setUv(u0, v1).setLight(packedLight);
        buffer.addVertex(matrix, x1 + slantBottom, y1, 0.0F).setColor(red, green, blue, alpha).setUv(u1, v1).setLight(packedLight);
        buffer.addVertex(matrix, x1 + slantTop, y0, 0.0F).setColor(red, green, blue, alpha).setUv(u1, v0).setLight(packedLight);
        ci.cancel();
    }
}
