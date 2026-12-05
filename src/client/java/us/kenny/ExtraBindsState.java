package us.kenny;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import us.kenny.core.MultiKeyBinding;
import us.kenny.core.StickyMultiKeyBinding;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Master on/off switch for the extra (MultiKeyBinding) keybinds, plus the
 * per-keybind "Master Toggle: Affects / Ignores" option.
 *
 * <ul>
 * <li>{@link #extraBindsEnabled} true: every extra keybind works normally.</li>
 * <li>{@link #extraBindsEnabled} false: extra keybinds set to "Affects" (the
 * default) are disabled; those set to "Ignores" keep working.</li>
 * </ul>
 *
 * Vanilla (primary) bindings are never affected. State is stored in
 * {@code config/multi-key-bindings-extra.json}, separate from profiles.
 */
public final class ExtraBindsState {
    /** Name of the vanilla KeyMapping registered for the master toggle. */
    public static final String TOGGLE_KEY_NAME = "key.multi-key-bindings.toggle_extra_keybinds";

    /** Master switch. */
    public static boolean extraBindsEnabled = true;

    /** IDs of extra keybinds that keep working while the master switch is OFF. */
    private static final Set<UUID> IGNORES_MASTER_TOGGLE = new HashSet<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private ExtraBindsState() {
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("multi-key-bindings-extra.json");
    }

    /**
     * Binds to the master-toggle key itself must always work, otherwise turning
     * extra keybinds OFF could lock the user out of turning them back ON.
     */
    public static boolean isMasterToggleBinding(MultiKeyBinding binding) {
        return binding.getAction().equals("multi." + TOGGLE_KEY_NAME);
    }

    /** Whether this extra keybind may currently trigger. */
    public static boolean isActive(MultiKeyBinding binding) {
        return extraBindsEnabled || IGNORES_MASTER_TOGGLE.contains(binding.getId())
                || isMasterToggleBinding(binding);
    }

    /** True (default) = "Affects": this keybind is disabled while the master switch is OFF. */
    public static boolean isAffectedByMasterToggle(UUID id) {
        return !IGNORES_MASTER_TOGGLE.contains(id);
    }

    public static void setAffectedByMasterToggle(UUID id, boolean affected) {
        boolean changed = affected ? IGNORES_MASTER_TOGGLE.remove(id) : IGNORES_MASTER_TOGGLE.add(id);
        if (changed) {
            if (!extraBindsEnabled) {
                MultiKeyBinding binding = MultiKeyBindingManager.getKeyBindings().stream()
                        .filter(b -> b.getId().equals(id)).findFirst().orElse(null);
                if (binding != null && !isActive(binding)) {
                    stop(binding);
                }
            }
            save();
        }
    }

    /** Forget a deleted keybind's setting. */
    public static void forget(UUID id) {
        if (IGNORES_MASTER_TOGGLE.remove(id)) {
            save();
        }
    }

    /** Flip the master switch and return the new value. */
    public static boolean toggle() {
        setEnabled(!extraBindsEnabled);
        return extraBindsEnabled;
    }

    public static void setEnabled(boolean enabled) {
        extraBindsEnabled = enabled;
        if (!enabled) {
            // Don't leave a now-disabled keybind stuck in the "held" state.
            for (MultiKeyBinding binding : new ArrayList<>(MultiKeyBindingManager.getKeyBindings())) {
                if (!isActive(binding)) {
                    stop(binding);
                }
            }
        }
        save();
    }

    private static void stop(MultiKeyBinding binding) {
        if (binding instanceof StickyMultiKeyBinding sticky) {
            // untoggle() rather than release(): release() would schedule a restore
            // of the toggled state when the next screen closes.
            sticky.untoggle();
        } else {
            binding.release();
        }
    }

    public static void load() {
        Path file = path();
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            if (json == null) {
                return;
            }
            if (json.has("extraBindsEnabled")) {
                extraBindsEnabled = json.get("extraBindsEnabled").getAsBoolean();
            }
            IGNORES_MASTER_TOGGLE.clear();
            if (json.has("ignoreMasterToggle")) {
                for (JsonElement element : json.getAsJsonArray("ignoreMasterToggle")) {
                    try {
                        IGNORES_MASTER_TOGGLE.add(UUID.fromString(element.getAsString()));
                    } catch (IllegalArgumentException ignored) {
                        // skip malformed id
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            MultiKeyBindingClient.LOGGER.error("Failed to read extra keybind state", e);
        }
    }

    public static void save() {
        JsonObject json = new JsonObject();
        json.addProperty("extraBindsEnabled", extraBindsEnabled);
        JsonArray ignores = new JsonArray();
        IGNORES_MASTER_TOGGLE.forEach(id -> ignores.add(id.toString()));
        json.add("ignoreMasterToggle", ignores);
        try (Writer writer = Files.newBufferedWriter(path())) {
            GSON.toJson(json, writer);
        } catch (IOException e) {
            MultiKeyBindingClient.LOGGER.error("Failed to write extra keybind state", e);
        }
    }
}
