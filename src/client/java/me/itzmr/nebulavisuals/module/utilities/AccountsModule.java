package me.itzmr.nebulavisuals.module.utilities;

import me.itzmr.nebulavisuals.module.ActionSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.VisualModule;
import me.itzmr.nebulavisuals.render.engine2d.screen.AccountsScreen;
import net.minecraft.client.MinecraftClient;

/**
 * Модуль Accounts (категория Utilities): открывает экран управления оффлайн-аккаунтами.
 */
public class AccountsModule extends VisualModule {
    public final ActionSetting manageAccounts = new ActionSetting(
            "Manage Accounts",
            "Open saved offline accounts list and switch active username",
            "Open",
            AccountsModule::openAccountsScreen
    );

    public AccountsModule() {
        super(
                "Accounts",
                "Manage offline profiles and switch active username",
                Category.UTILITIES,
                false
        );
        addSettings(manageAccounts);
    }

    @Override
    public void toggle() {
        openAccountsScreen();
    }

    public static void openAccountsScreen() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        client.setScreen(new AccountsScreen(client.currentScreen));
    }
}
