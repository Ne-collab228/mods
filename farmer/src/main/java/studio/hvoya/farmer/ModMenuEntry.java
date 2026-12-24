package studio.hvoya.farmer;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import studio.hvoya.farmer.screen.SettingsScreen;

/** Кнопка настроек в списке модов. Класс загружается, только если стоит Mod Menu. */
public class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new SettingsScreen(FarmerClient.FARMER.config(), parent);
    }
}
