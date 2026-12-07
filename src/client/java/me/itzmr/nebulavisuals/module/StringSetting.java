package me.itzmr.nebulavisuals.module;

import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaTextInput;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Строковая настройка модуля с встроенным контроллером {@link NebulaTextInput}
 * для редактирования прямо в карточке ClickGUI и сохранения в JSON-конфигах.
 */
public class StringSetting extends Setting<String> {
    private final int maxLength;
    private final String placeholder;
    private final NebulaTextInput input;
    private boolean syncingFromInput = false;

    public StringSetting(String name, String description, String defaultValue, int maxLength, String placeholder, Supplier<Boolean> visibility) {
        super(name, description, defaultValue != null ? defaultValue : "", visibility);
        this.maxLength = Math.max(1, maxLength);
        this.placeholder = placeholder != null ? placeholder : "";
        this.input = new NebulaTextInput(this.maxLength);
        this.input.setText(this.value);
    }

    public StringSetting(String name, String description, String defaultValue, int maxLength, String placeholder) {
        this(name, description, defaultValue, maxLength, placeholder, () -> true);
    }

    public StringSetting(String name, String description, String defaultValue, int maxLength) {
        this(name, description, defaultValue, maxLength, defaultValue != null ? defaultValue : "", () -> true);
    }

    public int getMaxLength() {
        return maxLength;
    }

    public String getPlaceholder() {
        return placeholder;
    }

    public NebulaTextInput getInput() {
        return input;
    }

    public void syncFromInput() {
        syncingFromInput = true;
        try {
            setValue(input.getText());
        } finally {
            syncingFromInput = false;
        }
    }

    @Override
    public void setValue(String value) {
        String clean = value != null ? value : "";
        if (clean.length() > maxLength) {
            clean = clean.substring(0, maxLength);
        }
        if (!Objects.equals(this.value, clean)) {
            super.setValue(clean);
        }
        if (!syncingFromInput && !Objects.equals(input.getText(), clean)) {
            input.setText(clean);
        }
    }
}
