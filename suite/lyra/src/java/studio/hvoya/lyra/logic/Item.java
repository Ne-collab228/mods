package studio.hvoya.lyra.logic;

/** Строка списка из search, library и open. */
public record Item(String kind, String ref, String title, String subtitle, String cover, Track track) {
}
