package me.itzmr.nebulavisuals.module.utilities;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.VisualModule;

/**
 * Модуль {@code Mouse Tweaks} (категория {@link Category#UTILITIES}):
 * ускоряет работу с инвентарём и сундуками протягиванием ПКМ (RMB Drag по 1 предмету),
 * быстрым переносом Shift+ЛКМ (LMB Shift Drag) и прокруткой колёсиком мыши над слотами.
 */
public class MouseTweaksModule extends VisualModule {
    public final BooleanSetting rmbDrag = new BooleanSetting(
            "RMB Drag",
            "Place 1 item per slot smoothly when dragging right mouse button (even repeatedly)",
            true
    );
    public final BooleanSetting lmbShiftDrag = new BooleanSetting(
            "LMB Shift Drag",
            "Quick-move hovered stacks while holding Shift + Left Mouse Button",
            true
    );
    public final BooleanSetting wheelTweaks = new BooleanSetting(
            "Wheel Tweaks",
            "Scroll down over container slot to pull 1 item, scroll up over inventory slot to push 1 item",
            true
    );

    public MouseTweaksModule() {
        super(
                "Mouse Tweaks",
                "Inventory & chest RMB drag, Shift+LMB drag, and wheel item transfers",
                Category.UTILITIES,
                false
        );
        addSettings(rmbDrag, lmbShiftDrag, wheelTweaks);
    }
}
