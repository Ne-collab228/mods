package studio.hvoya.lyra.logic;

/** Трек в том виде, в каком его присылает Lyra. Строки уже очищены, null не бывает. */
public record Track(String id, String title, String artists, String album, long durationMs, String cover,
                    String like, boolean explicit) {
    public boolean liked() {
        return "LIKE".equals(like);
    }

    public boolean disliked() {
        return "DISLIKE".equals(like);
    }

    public Track withLike(String value) {
        return new Track(id, title, artists, album, durationMs, cover, value, explicit);
    }
}
