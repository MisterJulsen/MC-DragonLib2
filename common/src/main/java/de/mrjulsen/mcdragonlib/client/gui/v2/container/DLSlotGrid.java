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

package de.mrjulsen.mcdragonlib.client.gui.v2.container;

import java.util.List;

import de.mrjulsen.mcdragonlib.client.gui.v2.GuiComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;

public class DLSlotGrid extends GuiComponent {

    public static final int HOTBAR_GAP = 4;
    public static final int INVENTORY_SIZE = 36;

    public DLSlotGrid(int x, int y, int columns, List<Slot> slots) {
        super(x, y, columns * DLSlotView.SIZE, Mth.positiveCeilDiv(slots.size(), columns) * DLSlotView.SIZE);
        hitTestVisible.set(false);
        for (int i = 0; i < slots.size(); i++) {
            addComponent(new DLSlotView(i % columns * DLSlotView.SIZE, i / columns * DLSlotView.SIZE, slots.get(i)));
        }
    }

    public static DLSlotGrid playerInventory(int x, int y, List<Slot> slots) {
        if (slots.size() != INVENTORY_SIZE) {
            throw new IllegalArgumentException("Invalid inventory size. Requires " + INVENTORY_SIZE + " slots, got " + slots.size() + ".");
        }
        DLSlotGrid inventory = new DLSlotGrid(x, y, 9, slots.subList(0, 27));
        inventory.setHeight(4 * DLSlotView.SIZE + HOTBAR_GAP);
        inventory.addComponent(new DLSlotGrid(0, 3 * DLSlotView.SIZE + HOTBAR_GAP, 9, slots.subList(27, 36)));
        return inventory;
    }
}
