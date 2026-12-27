//? if fabric
package studio.hvoya.core;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Кнопка настроек в списке модов. Класс загружается, только если стоит Mod Menu. */
public class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> HvoyaMod.instance().settingsScreen(parent);
    }
}
//? end
