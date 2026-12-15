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

package de.mrjulsen.mcdragonlib.compat.jei;

import java.util.List;

import de.mrjulsen.mcdragonlib.DragonLib;
import de.mrjulsen.mcdragonlib.client.gui.v2.container.DLAbstractContainerScreen;
import de.mrjulsen.mcdragonlib.util.DLUtils;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public class DragonLibJeiPlugin implements IModPlugin {

    private static final ResourceLocation ID = DLUtils.resourceLocation(DragonLib.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return ID;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        Class<DLAbstractContainerScreen<?>> clazz = (Class<DLAbstractContainerScreen<?>>) (Class<?>) DLAbstractContainerScreen.class;
        registration.addGuiContainerHandler(clazz, new IGuiContainerHandler<>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(DLAbstractContainerScreen<?> screen) {
                return screen.getGuiAreas().stream()
                    .map(r -> new Rect2i((int) r.x(), (int) r.y(), (int) r.width(), (int) r.height()))
                    .toList();
            }
        });
    }
}
