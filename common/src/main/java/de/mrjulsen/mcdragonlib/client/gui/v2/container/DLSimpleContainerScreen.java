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

import de.mrjulsen.mcdragonlib.client.gui.v2.render.DLGuiGraphics;
import de.mrjulsen.mcdragonlib.client.gui.v2.render.GuiUtils;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.DLWindow;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.DLWindowManager;
import de.mrjulsen.mcdragonlib.client.render.DLTextureSheet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/**
 * Container screen with plain vanilla slots at the positions the menu gives them, and the v2 GUI on top.
 * Drawing order: {@link #renderMenuBackground}, vanilla slots and labels, then all windows and popups.
 * <p>The main window lets clicks through to the slots and should not draw a background of its own,
 * since it is drawn above the slots. Other windows cover slots and can be dragged over them, but slots
 * cannot be placed inside them; use {@link DLContainerScreen} for that.</p>
 */
public class DLSimpleContainerScreen<M extends AbstractContainerMenu> extends DLAbstractContainerScreen<M> {

    private static final float SLOT_CONTENT_DEPTH = 300;

    private float partialTick;
    private float guiDepthEnd = SLOT_CONTENT_DEPTH;

    public DLSimpleContainerScreen(M menu, Inventory inventory, Component title, Function<DLWindowManager, DLWindow> initialWindow) {
        super(menu, inventory, title, initialWindow);
    }

    @Override
    protected void onMainWindowOpened(DLWindow window) {
        window.hitTestVisible.set(false);
        inventoryLabelY = window.height() - 94;
    }

    protected void renderMenuBackground(DLGuiGraphics g) {
        GuiUtils.sprite(g, DLTextureSheet.DRAGONLIB_UI.getSprite(DLTextureSheet.SPRITE_NAME_WINDOW_ROUNDED), leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                GuiUtils.sprite(g, DLTextureSheet.DRAGONLIB_UI.getSprite(DLTextureSheet.SPRITE_NAME_SLOT), leftPos + slot.x - 1, topPos + slot.y - 1, DLSlotView.SIZE, DLSlotView.SIZE);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        update();
        this.partialTick = partialTick;
        // super.render draws the background (dimming and renderBg) itself.
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, guiDepthEnd);
        renderTooltip(graphics, mouseX, mouseY);
        graphics.pose().popPose();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        DLGuiGraphics g = getWindowManager().graphics();
        g.beginFrame(graphics, font, partialTick, width, height, mouseX, mouseY);
        renderMenuBackground(g);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        graphics.pose().pushPose();
        graphics.pose().translate(-leftPos, -topPos, SLOT_CONTENT_DEPTH);
        getWindowManager().render(graphics, font, partialTick, mouseX, mouseY);
        graphics.pose().popPose();
        guiDepthEnd = SLOT_CONTENT_DEPTH + (float) getWindowManager().graphics().zCursor();
    }

    @Override
    public float floatingItemDepth(float vanillaDepth) {
        return Math.max(vanillaDepth, guiDepthEnd);
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return super.isHovering(x, y, width, height, mouseX, mouseY) && hitAt(mouseX, mouseY) == null && !isModalOpen();
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        return hitAt(mouseX, mouseY) == null && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, button);
    }
}
