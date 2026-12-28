package studio.hvoya.finder;

import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.storage.LevelResource;
import org.lwjgl.glfw.GLFW;
import studio.hvoya.core.Config;
import studio.hvoya.core.ContainerView;
import studio.hvoya.core.Draw;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.finder.logic.Chest;
import studio.hvoya.finder.logic.Memory;
import studio.hvoya.finder.logic.MemoryFile;
import studio.hvoya.finder.logic.Places;
import studio.hvoya.finder.logic.Saver;
import studio.hvoya.finder.logic.Settings;
import studio.hvoya.finder.logic.Settle;
import studio.hvoya.finder.logic.StatusLine;
import studio.hvoya.finder.logic.Store;
import studio.hvoya.finder.mixin.BossOverlayAccessor;
import studio.hvoya.finder.screen.OptionsScreen;
import studio.hvoya.finder.screen.SearchScreen;

/** Hvoya Finder: запоминает, что лежит в открытых сундуках, и подсвечивает нужный. */
public class FinderMod extends HvoyaMod {
    private static final int KEY_SEARCH = GLFW.GLFW_KEY_O;
    private static final int KEY_CLEAR = GLFW.GLFW_KEY_END;
    private static FinderMod instance;

    private final Highlight highlight = new Highlight();
    private Settings settings;
    private KeyMapping clearKey;
    private int ticks;
    private final Saver saver = new Saver();
    private final Store store = new Store(saver, this::file);
    private final Settle settle = new Settle();
    /** Мир, для которого посчитан ключ: пересчитывать каждый раз незачем. */
    private Object keyLevel;
    private String key;
    private int keyRetryAt;

    public static FinderMod instance() {
        return instance;
    }

    public Settings settings() {
        return settings;
    }

    public Highlight highlight() {
        return highlight;
    }

    @Override
    protected void init() {
        instance = this;
        settings = Config.load("hvoya_finder", Settings.class, Settings::new);
        settings.clean();
        // Выход из игры мимо «отключения»: дописываем то, что ещё в очереди.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            store.close();
            saver.flush();
        }, "hvoya-finder-exit"));
        key("search", KEY_SEARCH, client -> open(new SearchScreen(null)));
        clearKey = key("clear", KEY_CLEAR, client -> highlight.clear());
    }

    public void saveSettings() {
        Config.save("hvoya_finder", settings);
    }

    /** Название клавиши выключения подсветки; null, если она не назначена. */
    public String clearKeyName() {
        return clearKey.isUnbound() ? null : clearKey.getTranslatedKeyMessage().getString();
    }

    /** Чем отличается этот мир от других, без измерения; null, если мы нигде или пока не понять где. */
    private String world() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return null;
        if (client.level != keyLevel || key == null && ticks >= keyRetryAt) {
            keyLevel = client.level;
            key = findWorld(client);
            keyRetryAt = ticks + Store.RETRY;
        }
        return key;
    }

    private static String findWorld(Minecraft client) {
        var local = client.getSingleplayerServer();
        if (local != null) {
            return Places.singleplayer(local.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize());
        }
        var server = client.getCurrentServer();
        return server == null ? null : Places.server(server.ip, server.isLan(), server.name);
    }

    public static String dimension(Minecraft client) {
        //? if >=1.21.11
        return client.level.dimension().identifier().toString();
        //? else
        return client.level.dimension().location().toString();
        //? end
    }

    private Path file(String world) {
        return configDir().resolve("hvoya_finder").resolve(MemoryFile.fileName(world));
    }

    /** Память текущего мира или null, если её нет или она ещё читается. */
    public Memory memory() {
        String world = world();
        return world == null ? null : store.get(world, ticks);
    }

    /** Мы в мире, а память ещё не прочитана. */
    public boolean loading() {
        return Minecraft.getInstance().level != null && memory() == null;
    }

    void remember(Chest chest) {
        String world = world();
        if (world != null) store.remember(world, chest, ticks);
    }

    public void forgetWorld() {
        String world = world();
        if (world == null) return;
        highlight.clear();
        store.forget(world, System.currentTimeMillis(), ticks);
    }

    @Override
    protected void tick(Minecraft client) {
        Watcher.tick();
        highlight.tick(client);
        ticks++;
        if (client.level == null || client.player == null) return;
        // Читаем сразу при входе и забираем прочитанное, как только готово.
        memory();
        boolean ready = settle.ready(client.level, client.player.getX(), client.player.getY(), client.player.getZ(), ticks);
        if (!ready) {
            if (store.loaded() != null) store.loaded().unsettle();
        } else if (ticks % 20 == 0) {
            checkBlocks(client);
        }
    }

    /** Сверяет память с загруженной частью мира: пропавшее прячется, вернувшееся показывается. */
    private void checkBlocks(Minecraft client) {
        Memory current = memory();
        if (current == null) return;
        boolean changed = current.check(dimension(client), pos -> {
            BlockPos at = Watcher.blockPos(pos);
            // У клиентского мира hasChunk всегда true: спрашиваем сам хранитель чанков.
            if (!client.level.getChunkSource().hasChunk(at.getX() >> 4, at.getZ() >> 4)) return null;
            return Watcher.kind(client.level.getBlockState(at));
        }, Watcher.broken(), client.getSingleplayerServer() != null, ticks, System.currentTimeMillis());
        if (changed) {
            highlight.keep(current.chests);
            store.save();
        }
    }

    @Override
    protected void disconnect() {
        highlight.clear();
        Watcher.reset();
        store.close();
        keyLevel = null;
        key = null;
        keyRetryAt = 0;
    }

    @Override
    protected void hud(Draw draw) {
        var status = highlight.status(draw);
        if (status == null) return;
        //? if >=26.2
        var bossOverlay = Minecraft.getInstance().gui.hud.getBossOverlay();
        //? else
        var bossOverlay = Minecraft.getInstance().gui.getBossOverlay();
        //? end
        int bars = ((BossOverlayAccessor) bossOverlay).hvoya$events().size();
        draw.centered(status, draw.width() / 2, StatusLine.y(bars, draw.height()), 0xFF000000 | settings.color);
    }

    @Override
    protected void containerOpened(ContainerView view) {
        Watcher.opened(view.screen());
    }

    @Override
    protected void containerClosed(ContainerView view) {
        Watcher.closed(view.screen());
    }

    @Override
    protected void containerDraw(ContainerView view, Draw draw) {
        Minecraft client = Minecraft.getInstance();
        if (!settings.highlightSlots || !highlight.active() || client.player == null) return;
        int color = 0xFF000000 | settings.color;
        for (Slot slot : view.screen().getMenu().slots) {
            if (slot.container == client.player.getInventory() || !highlight.wants(slot.getItem())) continue;
            draw.outline(view.left() + slot.x - 1, view.top() + slot.y - 1, 18, 18, color);
        }
    }

    @Override
    protected Screen settingsScreen(Screen parent) {
        return OptionsScreen.create(parent);
    }
}
