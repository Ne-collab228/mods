package com.terraformersmc.modmenu.api;

/** Заглушка для компиляции: настоящий класс приносит сам Mod Menu, в jar мода она не попадает. */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return null;
    }
}
