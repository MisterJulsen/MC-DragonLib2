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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.lwjgl.glfw.GLFW;

import de.mrjulsen.mcdragonlib.client.gui.v2.GuiComponent;
import de.mrjulsen.mcdragonlib.client.gui.v2.Transform;
import de.mrjulsen.mcdragonlib.client.gui.v2.event.GuiEvents;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.DLPopup;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.DLWindow;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.DLWindowManager;
import de.mrjulsen.mcdragonlib.client.gui.v2.window.ModalLayer;
import de.mrjulsen.mcdragonlib.util.math.Rectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Common base of the v2 container screens: hosts the window manager and decides for every input
 * whether it belongs to the GUI or to vanilla's slot handling.
 * <p>The first window is the main window. Its bounds are reported as the vanilla GUI area, which is
 * where slots are relative to and where recipe viewers place themselves. Closing it closes the screen.</p>
 */
public abstract class DLAbstractContainerScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {

    private enum DragType {
        NONE,
        GUI,
        MENU
    }

    private final DLWindowManager manager = new DLWindowManager();
    private final Function<DLWindowManager, DLWindow> initialWindow;
    private DLWindow mainWindow;
    private DragType dragType = DragType.NONE;
    private boolean initialized;
    private boolean closing;
    private double lastHitX = Double.NaN;
    private double lastHitY = Double.NaN;
    private GuiComponent lastHit;

    protected DLAbstractContainerScreen(M menu, Inventory inventory, Component title, Function<DLWindowManager, DLWindow> initialWindow) {
        super(menu, inventory, title);
        this.initialWindow = initialWindow;
        this.manager.setCloseHandler(m -> {
            if (!closing) {
                onClose();
            }
        });
    }

    public DLWindowManager getWindowManager() {
        return manager;
    }

    public DLWindow getMainWindow() {
        return mainWindow;
    }

    /**
     * The screen areas covered by windows and popups, e.g. for recipe viewers to keep clear of.
     */
    public List<Rectangle> getGuiAreas() {
        List<Rectangle> areas = new ArrayList<>();
        for (DLWindow window : manager.allWindows()) {
            if (window.isVisible()) {
                areas.add(window.getTransform().screenBounds());
            }
        }
        for (DLPopup popup : manager.popups()) {
            areas.add(popup.content().getTransform().screenBounds());
        }
        return areas;
    }

    @Override
    protected void init() {
        super.init();
        manager.resize(width, height);
        if (!initialized) {
            initialized = true;
            mainWindow = manager.openWindow(initialWindow.apply(manager));
            mainWindow.addEventListener(DLWindow.WindowClosedEvent.class, (s, e) -> {
                if (!closing) {
                    onClose();
                }
            });
            onMainWindowOpened(mainWindow);
        }
        update();
    }

    protected void onMainWindowOpened(DLWindow window) {
    }

    /**
     * Depth of the item carried by the mouse. Vanilla uses 232, which must stay above everything below it.
     */
    public float floatingItemDepth(float vanillaDepth) {
        return vanillaDepth;
    }

    protected void update() {
        lastHitX = Double.NaN;
        manager.performLayout();
        if (mainWindow != null && mainWindow.isOpen()) {
            Transform transform = mainWindow.getTransform();
            leftPos = (int) transform.screenX();
            topPos = (int) transform.screenY();
            imageWidth = (int) transform.screenWidth();
            imageHeight = (int) transform.screenHeight();
        }
    }

    protected GuiComponent hitAt(double x, double y) {
        if (x != lastHitX || y != lastHitY) {
            lastHitX = x;
            lastHitY = y;
            lastHit = manager.componentAt(x, y);
        }
        return lastHit;
    }

    protected boolean isGuiPressed() {
        return dragType == DragType.GUI;
    }

    protected boolean isModalOpen() {
        ModalLayer layer = manager.currentLayer();
        return layer != null && layer.isModal();
    }

    private boolean isTyping() {
        GuiComponent focused = manager.router().focusedComponent();
        return focused != null && focused.hasEventListeners(GuiEvents.CharTypeEvent.class);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        manager.tick();
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        manager.mouseMoved(mouseX, mouseY);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        update();
        dragType = DragType.NONE;
        if (getChildAt(mouseX, mouseY).isPresent()) {
            dragType = DragType.MENU;
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (hitAt(mouseX, mouseY) instanceof DLSlotView view) {
            manager.dismissLightPopups();
            manager.focus(null);
            view.getParent(DLWindow.class).ifPresent(DLWindow::activate);
            dragType = DragType.MENU;
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (manager.mousePressed(mouseX, mouseY, button)) {
            dragType = DragType.GUI;
            return true;
        }
        if (isModalOpen()) {
            return true;
        }
        dragType = DragType.MENU;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        update();
        DragType owner = dragType;
        dragType = DragType.NONE;
        return switch (owner) {
            case GUI -> manager.mouseReleased(mouseX, mouseY, button);
            case MENU -> super.mouseReleased(mouseX, mouseY, button);
            default -> true;
        };
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        update();
        return switch (dragType) {
            case GUI -> manager.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            case MENU -> super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            default -> true;
        };
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return manager.mouseScrolled(mouseX, mouseY, scrollX, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (manager.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            return manager.escapePressed() || super.keyPressed(keyCode, scanCode, modifiers);
        }
        return !isTyping() && super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return manager.keyReleased(keyCode, scanCode, modifiers) || super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return manager.charTyped(codePoint, modifiers) || super.charTyped(codePoint, modifiers);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (!manager.filesDropped(paths)) {
            super.onFilesDrop(paths);
        }
    }

    @Override
    public void onClose() {
        closing = true;
        manager.onClosed();
        super.onClose();
    }

    @Override
    public void removed() {
        if (!closing && (minecraft.player == null || minecraft.player.containerMenu != menu)) {
            closing = true;
            manager.onClosed();
        }
        super.removed();
    }
}
