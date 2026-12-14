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

package de.mrjulsen.mcdragonlib.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import de.mrjulsen.mcdragonlib.client.gui.v2.container.DLAbstractContainerScreen;
import de.mrjulsen.mcdragonlib.client.gui.v2.container.DLContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {

    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;isActive()Z"))
    private boolean dragonlib$skipVanillaSlotPass(boolean active) {
        return active && !((Object) this instanceof DLContainerScreen<?>);
    }

    @ModifyConstant(method = "renderFloatingItem", constant = @Constant(floatValue = 232.0F))
    private float dragonlib$floatingItemDepth(float depth) {
        return (Object) this instanceof DLAbstractContainerScreen<?> screen ? screen.floatingItemDepth(depth) : depth;
    }
}
