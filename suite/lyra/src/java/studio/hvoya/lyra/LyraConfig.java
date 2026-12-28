package studio.hvoya.lyra;

import studio.hvoya.lyra.logic.Place;

/** Настройки. Лежат в config/hvoya_lyra.json. */
public class LyraConfig {
    public boolean mini = true;
    public boolean onlyPlaying = false;
    public boolean cover = true;
    public boolean artist = true;
    public boolean progress = true;
    public boolean buttons = true;
    /** Размер в процентах: 50–200. */
    public int scale = 100;
    /** Непрозрачность в процентах: 30–100. */
    public int opacity = 90;
    public Place.Spot spot = Place.Spot.corner(Place.Anchor.TOP_RIGHT);
    /** Последнее свободное место: выбор угла и обратно не теряет перетащенное. */
    public Place.Spot freeSpot;
    /** Последние настройки волны: имена из Lyra, пустая строка — не выбрано. */
    public String activity = "";
    public String mood = "";
    public String character = "";
    public String language = "";

    /** Чинит то, что могли испортить руками в файле. */
    public void clean() {
        scale = Math.max(50, Math.min(200, scale));
        opacity = Math.max(30, Math.min(100, opacity));
        if (spot == null || spot.anchor() == null) spot = Place.Spot.corner(Place.Anchor.TOP_RIGHT);
        if (freeSpot != null && freeSpot.anchor() != Place.Anchor.FREE) freeSpot = null;
        if (activity == null) activity = "";
        if (mood == null) mood = "";
        if (character == null) character = "";
        if (language == null) language = "";
    }
}
