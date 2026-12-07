package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.module.VisualModule;

import java.util.List;

/**
 * Модуль {@code ArmorDurability} (категория {@link Category#VISUALS}):
 * отображает текущую прочность надетых частей брони других игроков прямо поверх брони или рядом с игроком.
 */
public class ArmorDurabilityModule extends VisualModule {
    public static final String DISPLAY_VALUE = "Value";
    public static final String DISPLAY_PERCENT = "Percent";

    public static final String POS_ON_ARMOR = "On Armor";
    public static final String POS_BESIDE_PLAYER = "Beside Player";

    public final ModeSetting displayMode = new ModeSetting(
            "Display Mode",
            "Format of shown durability (numeric value or percentage)",
            DISPLAY_VALUE,
            List.of(DISPLAY_VALUE, DISPLAY_PERCENT)
    );
    public final ModeSetting position = new ModeSetting(
            "Position",
            "Placement relative to each armor piece (On Armor or Beside Player)",
            POS_ON_ARMOR,
            List.of(POS_ON_ARMOR, POS_BESIDE_PLAYER)
    );
    public final BooleanSetting colorCoding = new BooleanSetting(
            "Color Coding",
            "Gradually tint durability text from green through yellow to red",
            true
    );

    public ArmorDurabilityModule() {
        super(
                "ArmorDurability",
                "Shows worn armor durability on other players at each piece level",
                Category.VISUALS,
                false
        );
        addSettings(displayMode, position, colorCoding);
    }
}
