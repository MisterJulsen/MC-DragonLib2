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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.mrjulsen.mcdragonlib.client.gui.v2.container.IHideableSlot;
import net.minecraft.world.inventory.Slot;

@Mixin(Slot.class)
public abstract class SlotMixin implements IHideableSlot {

    @Unique
    private boolean dragonlib$hidden;

    @Override
    public boolean dragonlib$isHidden() {
        return dragonlib$hidden;
    }

    @Override
    public void dragonlib$setHidden(boolean hidden) {
        this.dragonlib$hidden = hidden;
    }

    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true)
    private void dragonlib$isActive(CallbackInfoReturnable<Boolean> cir) {
        if (dragonlib$hidden) {
            cir.setReturnValue(false);
        }
    }
}
