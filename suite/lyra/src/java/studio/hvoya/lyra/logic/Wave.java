package studio.hvoya.lyra.logic;

/** Настройки волны из state.wave: имена из Lyra, пустая строка — не выбрано. */
public record Wave(String activity, String mood, String character, String language) {
}
