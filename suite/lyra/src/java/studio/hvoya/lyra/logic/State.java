package studio.hvoya.lyra.logic;

/** Событие state. track == null — ничего не выбрано. Цвета — ARGB, 0 — не прислали. */
public record State(Track track, boolean playing, boolean buffering, long positionMs, long durationMs,
                    double volume, boolean muted, String repeat, boolean shuffle, boolean canLike,
                    String source, int background, int accent, String error) {
    public static final State EMPTY =
            new State(null, false, false, 0, 0, 1, false, "OFF", false, false, "OTHER", 0, 0, null);

    public State with(Track track, boolean playing, long positionMs, double volume, boolean muted, String repeat,
                      boolean shuffle) {
        return new State(track, playing, buffering, positionMs, durationMs, volume, muted, repeat, shuffle, canLike,
                source, background, accent, error);
    }
}
