package me.itzmr.nebulavisuals.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import me.itzmr.nebulavisuals.module.KeybindSetting;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.VisualModule;
import me.itzmr.nebulavisuals.render.engine2d.screen.NebulaTextInput;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Менеджер пользовательских биндов вкладки {@code Binds} в ClickGUI.
 * Поддерживает привязку клавиатуры/кнопок мыши к переключению модулей ({@code Toggle}/{@code Enable}/{@code Disable})
 * и отправке команд чата (включая {@code //wand}), с сохранением в JSON-конфигах.
 */
public final class BindManager {
    public enum BindActionType {
        TOGGLE_MODULE("Toggle Module", "binds.action.toggle_module"),
        SEND_COMMAND("Send Command", "binds.action.send_command");

        public final String id;
        public final String langKey;

        BindActionType(String id, String langKey) {
            this.id = id;
            this.langKey = langKey;
        }

        public String getLocalizedLabel() {
            return LocalizationManager.tr(langKey);
        }

        public static BindActionType fromRaw(String raw) {
            if (raw != null) {
                for (BindActionType t : values()) {
                    if (t.name().equalsIgnoreCase(raw) || t.id.equalsIgnoreCase(raw)) {
                        return t;
                    }
                }
            }
            return TOGGLE_MODULE;
        }
    }

    public enum BindModuleState {
        TOGGLE("Toggle"),
        ENABLE("Enable"),
        DISABLE("Disable");

        public final String label;

        BindModuleState(String label) {
            this.label = label;
        }

        public static BindModuleState fromRaw(String raw) {
            if (raw != null) {
                for (BindModuleState s : values()) {
                    if (s.name().equalsIgnoreCase(raw) || s.label.equalsIgnoreCase(raw)) {
                        return s;
                    }
                }
            }
            return TOGGLE;
        }
    }

    public static final class BindEntry {
        private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

        private final int id;
        private int keyCode = KeybindSetting.UNBOUND;
        private boolean listening = false;
        private BindActionType actionType = BindActionType.TOGGLE_MODULE;
        private String moduleName;
        private BindModuleState moduleState = BindModuleState.TOGGLE;
        private String command = "/";
        private final NebulaTextInput commandInput = new NebulaTextInput(256);

        public BindEntry() {
            this.id = NEXT_ID.getAndIncrement();
            this.moduleName = resolveDefaultModuleName();
            this.commandInput.setText(this.command);
        }

        public int getId() {
            return id;
        }

        public int getKeyCode() {
            return keyCode;
        }

        public boolean isBound() {
            return keyCode != KeybindSetting.UNBOUND;
        }

        public void bindKey(int glfwKey) {
            this.keyCode = glfwKey;
            ConfigManager.markDirty();
        }

        public void bindMouse(int glfwMouseButton) {
            this.keyCode = KeybindSetting.encodeMouseButton(glfwMouseButton);
            ConfigManager.markDirty();
        }

        public void unbind() {
            this.keyCode = KeybindSetting.UNBOUND;
            ConfigManager.markDirty();
        }

        public boolean isListening() {
            return listening;
        }

        public void setListening(boolean listening) {
            this.listening = listening;
        }

        public String getKeyDisplayName() {
            return KeybindSetting.formatDisplay(keyCode, listening);
        }

        public BindActionType getActionType() {
            return actionType;
        }

        public void setActionType(BindActionType actionType) {
            if (actionType != null && this.actionType != actionType) {
                this.actionType = actionType;
                if (actionType == BindActionType.SEND_COMMAND && (command == null || command.isEmpty())) {
                    command = "/";
                    commandInput.setText(command);
                }
                ConfigManager.markDirty();
            }
        }

        public String getModuleName() {
            return moduleName;
        }

        public void setModuleName(String moduleName) {
            if (moduleName != null && !moduleName.isBlank() && !moduleName.equals(this.moduleName)) {
                this.moduleName = moduleName;
                ConfigManager.markDirty();
            }
        }

        public BindModuleState getModuleState() {
            return moduleState;
        }

        public void setModuleState(BindModuleState moduleState) {
            if (moduleState != null && this.moduleState != moduleState) {
                this.moduleState = moduleState;
                ConfigManager.markDirty();
            }
        }

        public String getCommand() {
            return command;
        }

        public void setCommand(String command) {
            String next = command != null ? command : "";
            if (!next.equals(this.command)) {
                this.command = next;
                ConfigManager.markDirty();
            }
            if (!next.equals(commandInput.getText())) {
                commandInput.setText(next);
            }
        }

        public void syncCommandFromInput() {
            String next = commandInput.getText();
            if (!next.equals(this.command)) {
                this.command = next;
                ConfigManager.markDirty();
            }
        }

        public NebulaTextInput getCommandInput() {
            return commandInput;
        }

        private void loadValues(int keyCode, BindActionType actionType, String moduleName,
                                BindModuleState moduleState, String command) {
            this.keyCode = keyCode;
            this.actionType = actionType != null ? actionType : BindActionType.TOGGLE_MODULE;
            this.moduleName = (moduleName != null && !moduleName.isBlank()) ? moduleName : resolveDefaultModuleName();
            this.moduleState = moduleState != null ? moduleState : BindModuleState.TOGGLE;
            this.command = command != null ? command : "/";
            this.commandInput.setText(this.command);
        }
    }

    private static final List<BindEntry> BINDS = new ArrayList<>();

    private BindManager() {}

    public static List<BindEntry> getBinds() {
        synchronized (BINDS) {
            return Collections.unmodifiableList(new ArrayList<>(BINDS));
        }
    }

    public static BindEntry addBind() {
        BindEntry entry = new BindEntry();
        synchronized (BINDS) {
            BINDS.add(entry);
        }
        ConfigManager.markDirty();
        return entry;
    }

    public static void removeBind(BindEntry entry) {
        if (entry == null) {
            return;
        }
        boolean removed;
        synchronized (BINDS) {
            removed = BINDS.remove(entry);
        }
        if (removed) {
            ConfigManager.markDirty();
        }
    }

    public static void clear() {
        synchronized (BINDS) {
            BINDS.clear();
        }
    }

    public static JsonArray toJsonArray() {
        JsonArray arr = new JsonArray();
        List<BindEntry> snapshot = getBinds();
        for (BindEntry entry : snapshot) {
            JsonObject obj = new JsonObject();
            obj.addProperty("key", entry.getKeyCode());
            obj.addProperty("actionType", entry.getActionType().name());
            obj.addProperty("module", entry.getModuleName());
            obj.addProperty("state", entry.getModuleState().name());
            obj.addProperty("command", entry.getCommand());
            arr.add(obj);
        }
        return arr;
    }

    public static void fromJsonArray(JsonArray arr) {
        clear();
        if (arr == null) {
            return;
        }
        synchronized (BINDS) {
            for (JsonElement el : arr) {
                if (el == null || !el.isJsonObject()) {
                    continue;
                }
                JsonObject obj = el.getAsJsonObject();
                int key = obj.has("key") && obj.get("key").isJsonPrimitive() && obj.getAsJsonPrimitive("key").isNumber()
                        ? obj.get("key").getAsInt()
                        : KeybindSetting.UNBOUND;
                BindActionType actionType = obj.has("actionType") && obj.get("actionType").isJsonPrimitive()
                        ? BindActionType.fromRaw(obj.get("actionType").getAsString())
                        : BindActionType.TOGGLE_MODULE;
                String moduleName = obj.has("module") && obj.get("module").isJsonPrimitive()
                        ? obj.get("module").getAsString()
                        : resolveDefaultModuleName();
                BindModuleState state = obj.has("state") && obj.get("state").isJsonPrimitive()
                        ? BindModuleState.fromRaw(obj.get("state").getAsString())
                        : BindModuleState.TOGGLE;
                String command = obj.has("command") && obj.get("command").isJsonPrimitive()
                        ? obj.get("command").getAsString()
                        : "/";

                BindEntry entry = new BindEntry();
                entry.loadValues(key, actionType, moduleName, state, command);
                BINDS.add(entry);
            }
        }
    }

    public static boolean isValidJsonArray(JsonArray arr) {
        if (arr == null) {
            return false;
        }
        for (JsonElement el : arr) {
            if (el == null || !el.isJsonObject()) {
                return false;
            }
            JsonObject obj = el.getAsJsonObject();
            if (!obj.has("key") || !obj.get("key").isJsonPrimitive() || !obj.getAsJsonPrimitive("key").isNumber()) {
                return false;
            }
            if (!obj.has("actionType") || !obj.get("actionType").isJsonPrimitive() || !obj.getAsJsonPrimitive("actionType").isString()) {
                return false;
            }
            if (!obj.has("module") || !obj.get("module").isJsonPrimitive() || !obj.getAsJsonPrimitive("module").isString()) {
                return false;
            }
            if (!obj.has("state") || !obj.get("state").isJsonPrimitive() || !obj.getAsJsonPrimitive("state").isString()) {
                return false;
            }
            if (!obj.has("command") || !obj.get("command").isJsonPrimitive() || !obj.getAsJsonPrimitive("command").isString()) {
                return false;
            }
        }
        return true;
    }

    public static void onKeyPressed(int glfwKey) {
        if (glfwKey == KeybindSetting.UNBOUND) {
            return;
        }
        handleCodePressed(glfwKey);
    }

    public static void onMousePressed(int glfwMouseButton) {
        handleCodePressed(KeybindSetting.encodeMouseButton(glfwMouseButton));
    }

    private static void handleCodePressed(int code) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null || mc.currentScreen != null) {
            return;
        }
        List<BindEntry> snapshot = getBinds();
        for (BindEntry entry : snapshot) {
            if (entry.isBound() && entry.getKeyCode() == code) {
                executeBind(entry, mc);
            }
        }
    }

    public static void executeBind(BindEntry entry, MinecraftClient mc) {
        if (entry == null || mc == null || mc.player == null || mc.world == null) {
            return;
        }
        if (entry.getActionType() == BindActionType.TOGGLE_MODULE) {
            VisualModule module = ModuleManager.getByName(entry.getModuleName());
            if (module == null) {
                return;
            }
            switch (entry.getModuleState()) {
                case TOGGLE -> module.toggle();
                case ENABLE -> module.setEnabled(true);
                case DISABLE -> module.setEnabled(false);
            }
        } else {
            if (mc.player.networkHandler == null) {
                return;
            }
            String raw = entry.getCommand() != null ? entry.getCommand().trim() : "";
            if (raw.isEmpty()) {
                return;
            }
            if (raw.startsWith("/")) {
                // Сохраняем второй и последующие слэши (например, //wand -> sendChatCommand("/wand"))
                String withoutLeadingSlash = raw.substring(1);
                if (!withoutLeadingSlash.isEmpty()) {
                    mc.player.networkHandler.sendChatCommand(withoutLeadingSlash);
                }
            } else {
                mc.player.networkHandler.sendChatMessage(raw);
            }
        }
    }

    public static List<String> getSortedModuleNames() {
        List<String> names = new ArrayList<>();
        for (VisualModule m : ModuleManager.getModules()) {
            names.add(m.getName());
        }
        names.sort((a, b) -> a.toLowerCase(Locale.ROOT).compareTo(b.toLowerCase(Locale.ROOT)));
        return names;
    }

    private static String resolveDefaultModuleName() {
        List<String> names = getSortedModuleNames();
        return names.isEmpty() ? "Watermark" : names.get(0);
    }
}
