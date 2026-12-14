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

package de.mrjulsen.mcdragonlib.client.model;

import de.mrjulsen.mcdragonlib.client.model.v2.DLModel;
import net.minecraft.client.resources.model.BakedModel;

public interface IDynamicBakedModel {
    BakedModel getOriginalModel();

    /** The dynamic model that produces the quads. */
    DLModel getDynamicModel();

    /**
     * @deprecated Use {@link #getDynamicModel()}. Returns {@code null} if the model is not a legacy model.
     */
    @Deprecated
    default de.mrjulsen.mcdragonlib.client.model.mesh.DLModel getModel() {
        return getDynamicModel() instanceof de.mrjulsen.mcdragonlib.client.model.mesh.DLModel legacy ? legacy : null;
    }
}
