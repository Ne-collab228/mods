package studio.hvoya.lyra.screen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import studio.hvoya.lyra.logic.Item;
import studio.hvoya.lyra.logic.Lyrics;
import studio.hvoya.lyra.logic.TextLine;
import studio.hvoya.lyra.logic.Wave;

/** То, что переживает закрытие плеера: вкладка, поиск, открытые списки, тексты. */
public final class Session {
    public enum Tab {
        QUEUE, LYRICS, SEARCH, LIBRARY, WAVE
    }

    /** Прокрутка с плавным доездом. */
    static final class Scroll {
        double at, target;
        int max;
        private long last;

        void clamp() {
            target = Math.max(0, Math.min(target, max));
        }

        int step() {
            clamp();
            long now = System.nanoTime();
            double part = Math.min(1, (now - last) / 1e9 * 16);
            last = now;
            at += (target - at) * part;
            if (Math.abs(target - at) < 0.5) at = target;
            return (int) Math.round(at);
        }

        void jump(double to) {
            target = to;
            clamp();
            at = target;
        }
    }

    /** Один открытый список: результаты поиска, коллекция или содержимое альбома. */
    static final class Page {
        final Scroll scroll = new Scroll();
        int list = -1;
        String title = "";
        List<Item> items = List.of();
        boolean loading = true;
        Component error;
        String code = "";
    }

    static final class Text {
        Lyrics lyrics;
        Component error;
        boolean missing;
    }

    Tab tab = Tab.QUEUE;
    final TextLine query = new TextLine(100);
    String filter = "ALL";
    String searched = "";
    final List<Page> search = new ArrayList<>();
    final List<Page> library = new ArrayList<>();
    final Map<String, Text> lyrics = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Text> eldest) {
            return size() > 20;
        }
    };
    final Scroll queueScroll = new Scroll();
    /** Для какого трека очередь уже прокручена к текущему. */
    String queueShown = "";
    final Scroll lyricsScroll = new Scroll();
    final Scroll waveScroll = new Scroll();
    /** Последние настройки волны, что прислала Lyra: пока они те же, выбор игрока не перетираем. */
    Wave seenWave;
    private int connection;

    /** После переподключения номера списков Lyra недействительны. */
    void follow(int session) {
        if (connection == session) return;
        connection = session;
        search.clear();
        library.clear();
        lyrics.clear();
        searched = "";
    }
}
