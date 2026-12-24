package studio.hvoya.farmer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.LevelResource;

/** Настройки, свои схемы и зоны. Лежат в config/hvoya_farmer.json. */
public class FarmerConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("hvoya_farmer.json");

    public boolean harvest = true;
    public boolean plant = true;
    public boolean boneMeal = true;
    public boolean onlyZones = false;
    public boolean showZones = true;
    public boolean walk = false;
    public List<Scheme> schemes = new ArrayList<>();
    public List<Zone> zones = new ArrayList<>();

    public static FarmerConfig load() {
        if (Files.isRegularFile(FILE)) {
            try {
                FarmerConfig config = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), FarmerConfig.class);
                if (config != null) {
                    config.clean();
                    return config;
                }
            } catch (IOException | RuntimeException e) {
                System.err.println("[Hvoya Farmer] не удалось прочитать настройки: " + e);
                try {
                    // Испорченный файл откладываем в сторону, чтобы не затереть зоны игрока.
                    Files.move(FILE, FILE.resolveSibling("hvoya_farmer.broken.json"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                    // останется на месте
                }
            }
        }
        return new FarmerConfig();
    }

    private void clean() {
        schemes = schemes == null ? new ArrayList<>() : new ArrayList<>(schemes);
        schemes.removeIf(scheme -> scheme == null || !scheme.isValid());
        zones = zones == null ? new ArrayList<>() : new ArrayList<>(zones);
        zones.removeIf(zone -> zone == null || zone.world() == null || zone.scheme() == null);
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[Hvoya Farmer] не удалось сохранить настройки: " + e);
        }
    }

    public List<Scheme> allSchemes() {
        List<Scheme> all = new ArrayList<>(Scheme.PRESETS);
        all.addAll(schemes);
        return all;
    }

    public Scheme scheme(String id) {
        return allSchemes().stream().filter(s -> s.id().equals(id)).findFirst().orElse(null);
    }

    /** Сохраняет свою схему. previous — прежнее имя, если схему переименовали. */
    public void putScheme(Scheme scheme, String previous) {
        int index = -1;
        for (int i = 0; i < schemes.size(); i++) {
            if (schemes.get(i).id().equals(Objects.requireNonNullElse(previous, scheme.id()))) index = i;
        }
        if (index >= 0) schemes.set(index, scheme);
        else schemes.add(scheme);
        if (previous != null) zones.replaceAll(z -> z.scheme().equals(previous) ? z.withScheme(scheme.id()) : z);
        save();
    }

    public boolean isUsed(Scheme scheme) {
        return zones.stream().anyMatch(z -> z.scheme().equals(scheme.id()));
    }

    /** Если зоны накладываются, главная та, что добавлена позже. */
    public Zone zoneAt(String world, BlockPos pos) {
        for (int i = zones.size() - 1; i >= 0; i--) {
            if (zones.get(i).contains(world, pos)) return zones.get(i);
        }
        return null;
    }

    /** Мир и измерение: координаты из одного мира не должны срабатывать в другом. */
    public static String worldId(Minecraft client) {
        String name = "?";
        if (client.getSingleplayerServer() != null) {
            name = client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                    .getFileName().toString();
        } else if (client.getCurrentServer() != null) {
            name = client.getCurrentServer().ip;
        }
        return name + "|" + (client.level == null ? "?" : client.level.dimension().identifier().toString());
    }
}
