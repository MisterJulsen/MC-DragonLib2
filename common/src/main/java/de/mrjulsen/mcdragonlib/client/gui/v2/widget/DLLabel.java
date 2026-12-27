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

package de.mrjulsen.mcdragonlib.client.gui.v2.widget;

import java.util.ArrayList;
import java.util.List;

import de.mrjulsen.mcdragonlib.client.gui.v2.GuiComponent;
import de.mrjulsen.mcdragonlib.client.gui.v2.SizeMode;
import de.mrjulsen.mcdragonlib.client.gui.v2.event.GuiEvents;
import de.mrjulsen.mcdragonlib.client.gui.v2.render.*;
import de.mrjulsen.mcdragonlib.client.gui.v2.theme.Theme;
import de.mrjulsen.mcdragonlib.data.ETextAlignment;
import de.mrjulsen.mcdragonlib.data.EVerticalAlignment;
import de.mrjulsen.mcdragonlib.util.DLColor;
import de.mrjulsen.mcdragonlib.util.TextUtils;
import de.mrjulsen.mcdragonlib.util.math.Size;
import de.mrjulsen.mcdragonlib.util.properties.BooleanProperty;
import de.mrjulsen.mcdragonlib.util.properties.NumberProperty;
import de.mrjulsen.mcdragonlib.util.properties.Property;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

public class DLLabel extends GuiComponent {

    protected record TextLines(List<FormattedText> lines, boolean truncated) {}

    public static final String DEFAULT_ELLIPSIS = "...";
    public static final int UNLIMITED = 0;

    public final Property<Component> text = new Property<>(TextUtils.empty());
    public final BooleanProperty lineWrap = new BooleanProperty(true);
    public final NumberProperty<Integer> maxLines = new NumberProperty<>(UNLIMITED, UNLIMITED, Integer.MAX_VALUE);
    public final NumberProperty<Integer> lineSpacing = new NumberProperty<>(0);
    public final Property<String> ellipsis = new Property<>(DEFAULT_ELLIPSIS);
    public final Property<ETextAlignment> align = new Property<>(ETextAlignment.LEFT);
    public final Property<EVerticalAlignment> verticalAlign = new Property<>(EVerticalAlignment.TOP);
    public final BooleanProperty drawFontShadow = new BooleanProperty(true);
    public final BooleanProperty showTruncatedTooltip = new BooleanProperty(false);

    // Data
    private TextLines lines = new TextLines(List.of(), false);
    private List<FormattedText> tooltipLines = List.of();

    public DLLabel(int x, int y, int width) {
        this(x, y, width, 0);
        heightMode.set(SizeMode.AUTO);
    }

    public DLLabel(int x, int y, int width, int height) {
        super(x, y, width, height);

        text.addChangeListener((o, n) -> invalidateLayout());
        lineWrap.addChangeListener((o, n) -> invalidateLayout());
        maxLines.addChangeListener((o, n) -> invalidateLayout());
        lineSpacing.addChangeListener((o, n) -> invalidateLayout());
        ellipsis.addChangeListener((o, n) -> invalidateLayout());
        addEventListener(GuiEvents.LayoutUpdatedEvent.class, (s, e) -> {
            lines = createLines(contentWidth(), contentHeight(), lineLimit());
            tooltipLines = TextUtils.font().getSplitter().splitLines(text.get(), Math.max(getWindowManager().screenWidth() / 2, s.width()), Style.EMPTY);
        });
    }

    public boolean isTruncated() {
        return lines.truncated();
    }

    public int visibleLineCount() {
        return lines.lines().size();
    }

    @Override
    protected Size measureContent(double availableWidth, double availableHeight) {
        Font font = TextUtils.font();
        List<FormattedText> lines = createLines(resolveTextWidth(availableWidth), Integer.MAX_VALUE, lineLimit()).lines();

        int w = 0;
        for (FormattedText line : lines) {
            w = Math.max(w, TextUtils.textWidth(font, line));
        }
        return Size.of(w, textHeight(lines.size()));
    }

    @Override
    protected void render(DLGuiGraphics g, double mouseX, double mouseY) {
        DLColor textColor = getThemeValue(Theme.TEXT);
        if (!isEnabled()) {
            textColor = getThemeValue(Theme.TEXT_DISABLED);
        }

        double y = contentY() + Math.max(0, verticalAlign.get().offset(contentHeight(), textHeight(lines.lines().size())));
        for (FormattedText line : lines.lines()) {
            GuiUtils.text(g, line, contentX(), y, contentWidth(), align.get(), textColor, drawFontShadow.get());
            y += lineHeight();
        }

        if (isHovered() && isTruncated() && showTruncatedTooltip.get()) {
            g.defer(LayerRegistry.TOOLTIP, () -> {
                GuiUtils.tooltipAt(g, getTransform().screenX() - 4, getTransform().screenY() - 4, tooltipLines, Integer.MAX_VALUE);
            });
        }
    }

    public int lineHeight() {
        return TextUtils.lineHeight(TextUtils.font()) + lineSpacing.get();
    }

    private int textHeight(int lineCount) {
        return Math.max(0, lineCount * lineHeight() - lineSpacing.get());
    }

    private int lineLimit() {
        return maxLines.get() > UNLIMITED ? maxLines.get() : Integer.MAX_VALUE;
    }

    private int resolveTextWidth(double availableWidth) {
        double border = padding.get().horizontal();
        double width = switch (widthMode.get()) {
            case FIXED -> dContentWidth();
            case PERCENT -> (availableWidth + border) * widthFactor.get() - border;
            default -> availableWidth;
        };
        return (int)Math.max(0, Math.min(width, maxSize.get().w() - border));
    }

    protected TextLines createLines(int width, int height, int limit) {
        Font font = TextUtils.font();
        int w = lineWrap.get() ? Math.max(1, width) : Integer.MAX_VALUE;
        List<FormattedText> src = font.getSplitter().splitLines(text.get(), w, Style.EMPTY);
        int maxLines = Math.min(limit, src.size());
        boolean truncated = false;

        List<FormattedText> lines = new ArrayList<>(maxLines);
        for (int i = 0; i < maxLines; i++) {
            FormattedText line = src.get(i);
            boolean isLastLine = i < maxLines - 1 && (lineHeight() * (i + 2) > height || (i == 0 && font.lineHeight > height));
            boolean lastBeforeCut = i == maxLines - 1 && maxLines < src.size();
            if (lastBeforeCut || TextUtils.textWidth(font, line) > width || isLastLine) {
                line = appendEllipsis(font, line, width);
                truncated = true;
            }
            lines.add(line);

            if (isLastLine) break;
        }
        return new TextLines(lines, truncated);
    }

    private FormattedText appendEllipsis(Font font, FormattedText line, int width) {
        List<Component> parts = TextUtils.toComponent(font.substrByWidth(line, width)).getSiblings();
        Style style = parts.isEmpty() ? Style.EMPTY : parts.get(parts.size() - 1).getStyle();
        Component suffix = TextUtils.text(ellipsis.get()).withStyle(style);
        int remaining = Math.max(0, width - TextUtils.textWidth(font, suffix));
        return FormattedText.composite(font.substrByWidth(line, remaining), suffix);
    }
}
