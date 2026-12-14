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

import de.mrjulsen.mcdragonlib.DragonLib;
import de.mrjulsen.mcdragonlib.client.gui.v2.GuiComponent;
import de.mrjulsen.mcdragonlib.client.gui.v2.input.InputKind;
import de.mrjulsen.mcdragonlib.client.gui.v2.render.DLGuiGraphics;
import de.mrjulsen.mcdragonlib.client.gui.v2.render.GuiUtils;
import de.mrjulsen.mcdragonlib.client.gui.v2.theme.Theme;
import de.mrjulsen.mcdragonlib.client.gui.v2.theme.WidgetRenderer;
import de.mrjulsen.mcdragonlib.client.render.DLTextureSheet;
import de.mrjulsen.mcdragonlib.mixin.client.AbstractContainerScreenAccessor;
import de.mrjulsen.mcdragonlib.util.math.Rectangle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * Shows a menu slot at this component's position. The slot follows the component: moving, hiding or
 * clipping the component moves, hides or deactivates the slot. All interaction stays vanilla.
 * <p>Only works inside a {@link DLContainerScreen}.</p>
 */
public class DLSlotView extends GuiComponent {

    public static final int SIZE = 18;

    private static final float CONTENT_SHIFT = 99;
    private static final float CONTENT_DEPTH = 210;

    public static final WidgetRenderer<DLSlotView> VANILLA_RENDERER = (g, view, x, y, width, height) -> GuiUtils.sprite(g, DLTextureSheet.DRAGONLIB_UI.getSprite(DLTextureSheet.SPRITE_NAME_SLOT), x, y, width, height);
    public static final Theme.Key<WidgetRenderer<DLSlotView>> THEME_KEY_RENDERER = Theme.key(DragonLib.MODID + ".slot.renderer", VANILLA_RENDERER);

    private final Slot slot;

    public DLSlotView(int x, int y, Slot slot) {
        super(x, y, SIZE, SIZE);
        this.slot = slot;
        acceptedInput.set(InputKind.NONE);
    }

    public Slot slot() {
        return slot;
    }

    protected boolean placeSlot(int leftPos, int topPos) {
        Rectangle bounds = getTransform().screenBounds();
        for (GuiComponent parent = getParent().orElse(null); parent != null; parent = parent.getParent().orElse(null)) {
            Rectangle clip = parent.childClipScreenRect();
            if (clip != null && !overlaps(clip, bounds)) {
                return false;
            }
        }
        slot.x = (int)bounds.left() + 1 - leftPos;
        slot.y = (int)bounds.top() + 1 - topPos;
        return true;
    }

    private static boolean overlaps(Rectangle a, Rectangle b) {
        return a.left() < b.right() && b.left() < a.right() && a.top() < b.bottom() && b.top() < a.bottom();
    }

    @Override
    public boolean sharesDepth() {
        return true;
    }

    @Override
    protected void render(DLGuiGraphics g, double mouseX, double mouseY) {
        getThemeValue(THEME_KEY_RENDERER).render(g, this, 0, 0, dWidth(), dHeight());
        if (!(Minecraft.getInstance().screen instanceof DLContainerScreen<?> screen) || !slot.isActive()) {
            return;
        }

        g.reserveZ(CONTENT_DEPTH);
        GuiGraphics graphics = g.graphics();
        graphics.pose().pushPose();
        graphics.pose().translate(1 - slot.x, 1 - slot.y, -CONTENT_SHIFT);
        ((AbstractContainerScreenAccessor)screen).dragonlib$renderSlot(graphics, slot);
        graphics.pose().popPose();

        if (screen.isHoveredSlot(slot) && slot.isHighlightable()) {
            AbstractContainerScreen.renderSlotHighlight(graphics, 1, 1, 0);
        }
        graphics.flush();
    }
}
