package studio.hvoya.farmer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import studio.hvoya.core.Config;

/** Настройки, свои схемы и зоны. Лежат в config/hvoya_farmer.json. */
public class FarmerConfig {
    public boolean harvest = true;
    public boolean plant = true;
    public boolean boneMeal = true;
    public boolean onlyZones = false;
    public boolean showZones = true;
    public boolean walk = false;
    public boolean returnWhenDone = false;
    public boolean closeDoors = true;
    /** Сколько дел должно набраться, чтобы уйти с точки обратно на поле. */
    public int returnAfter = 8;
    /** Точка возврата для каждого мира и измерения. */
    public Map<String, Point> returnPoints = new HashMap<>();
    public List<Scheme> schemes = new ArrayList<>();
    public List<Zone> zones = new ArrayList<>();

    /** Клетка, в которой стоят ноги. */
    public record Point(int x, int y, int z) {
    }

    private static final String NAME = "hvoya_farmer";

    public static FarmerConfig load() {
        FarmerConfig config = Config.load(NAME, FarmerConfig.class);
        config.clean();
        return config;
    }

    private void clean() {
        returnPoints = returnPoints == null ? new HashMap<>() : new HashMap<>(returnPoints);
        returnPoints.values().removeIf(Objects::isNull);
        returnAfter = Math.max(1, returnAfter);
        schemes = schemes == null ? new ArrayList<>() : new ArrayList<>(schemes);
        schemes.removeIf(scheme -> scheme == null || !scheme.isValid());
        zones = zones == null ? new ArrayList<>() : new ArrayList<>(zones);
        zones.removeIf(zone -> zone == null || zone.world() == null || zone.scheme() == null);
    }

    public void save() {
        Config.save(NAME, this);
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
}
