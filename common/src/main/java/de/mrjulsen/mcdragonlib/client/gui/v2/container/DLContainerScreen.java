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

import java.util.function.Function;

import de.mrjulsen.mcdragonlib.client.gui.v2.GuiComponent;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.DLWindow;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.DLWindowManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/**
 * Container screen whose slots are components: they are shown with {@link DLSlotView}s placed anywhere
 * in the component tree and can be moved, scaled, scrolled and hidden. Slots without a visible view are
 * inactive. All slot interaction is still done by vanilla.
 * <p>For menus with a fixed vanilla layout, {@link DLSimpleContainerScreen} is simpler and even more
 * compatible.</p>
 */
public class DLContainerScreen<M extends AbstractContainerMenu> extends DLAbstractContainerScreen<M> {

    private boolean backgroundRendered;

    public DLContainerScreen(M menu, Inventory inventory, Component title, Function<DLWindowManager, DLWindow> initialWindow) {
        super(menu, inventory, title, initialWindow);
    }

    @Override
    protected void update() {
        super.update();
        for (Slot slot : menu.slots) {
            IHideableSlot.setHidden(slot, true);
        }
        showSlots(getWindowManager().root());
    }

    private void showSlots(GuiComponent component) {
        if (!component.visible.get()) {
            return;
        }
        if (component instanceof DLSlotView view && view.placeSlot(leftPos, topPos)) {
            IHideableSlot.setHidden(view.slot(), false);
        }
        for (GuiComponent child : component.getComponents()) {
            showSlots(child);
        }
    }

    boolean isHoveredSlot(Slot slot) {
        return hoveredSlot == slot;
    }

    private Slot slotAt(double mouseX, double mouseY) {
        return !isGuiPressed() && hitAt(mouseX, mouseY) instanceof DLSlotView view && view.slot().isActive() ? view.slot() : null;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        update();
        Slot hovered = slotAt(mouseX, mouseY);
        hoveredSlot = hovered;
        renderBackground(graphics, mouseX, mouseY, partialTick);
        getWindowManager().render(graphics, font, partialTick, mouseX, mouseY);

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, getWindowManager().graphics().zCursor() + 1);
        backgroundRendered = true;
        try {
            super.render(graphics, mouseX, mouseY, partialTick);
        } finally {
            backgroundRendered = false;
        }
        hoveredSlot = hovered;
        renderTooltip(graphics, mouseX, mouseY);
        graphics.pose().popPose();
    }

    /**
     * {@link net.minecraft.client.gui.screens.Screen#render} draws the background again. Here that would be
     * above the windows, so only the call made by {@link #render} before the windows draws it.
     */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!backgroundRendered) {
            super.renderBackground(graphics, mouseX, mouseY, partialTick);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return hitAt(mouseX, mouseY) instanceof DLSlotView view && view.slot().x == x && view.slot().y == y;
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        return hitAt(mouseX, mouseY) == null;
    }

    @Override
    public void removed() {
        for (Slot slot : menu.slots) {
            IHideableSlot.setHidden(slot, false);
        }
        super.removed();
    }
}
