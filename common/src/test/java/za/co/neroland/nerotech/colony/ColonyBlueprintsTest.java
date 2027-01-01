package za.co.neroland.nerotech.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The Machine Shop NeroTech ships for NeroColonies (0.13.0) under {@code data/nerotech/nerocolonies/}: three
 * blueprint levels, the tending file that keeps their machines fed and the making file with what can be ordered there. They are data only (NeroTech never depends
 * on NeroColonies), so this test checks the contract NeroColonies applies when it loads them: only
 * {@code nerotech:}, {@code nerolandcore:} and {@code nerocolonies:} blocks (or air), only those namespaces as
 * materials, at least one material, never a Starter Works, {@code upgrade_to} only inside {@code nerotech}, and the
 * tending rules (buildings of its own namespace, machines of its own namespace that every named building places,
 * keep 1 to 256, reserve 0 to 100000, faces up/down/side, budget 1 to 256); plus what the generator promises
 * (every level holds all three machine kinds, more of each per level, and a lower level's machines stand on the
 * same plot cells in the levels above). {@code tools/gen_colony_blueprints.py --check} is the fuller structural
 * check.
 */
class ColonyBlueprintsTest {

    private static final Set<String> ALLOWED = Set.of("nerotech", "nerolandcore", "nerocolonies");
    private static final Set<String> AIR = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");
    private static final List<String> LEVELS = List.of("machine_shop_1", "machine_shop_2", "machine_shop_3");
    private static final List<String> MACHINES = List.of("nerotech:ore_processor", "nerotech:fabricator",
            "nerotech:nero_generator");
    private static final Set<String> BLOCK_ENTITIES = Set.of("nerotech:ore_processor", "nerotech:fabricator",
            "nerotech:nero_generator", "nerotech:battery_bank", "nerocolonies:storage_crate");
    private static final Set<String> FACES = Set.of("up", "down", "side");

    private static Path resources() {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            Path candidate = p.resolve("common/src/main/resources");
            if (Files.isDirectory(candidate.resolve("data/nerotech"))) {
                return candidate;
            }
        }
        throw new IllegalStateException("resources not found above " + dir);
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static Map<String, JsonObject> blueprints() throws IOException {
        Path folder = resources().resolve("data/nerotech/nerocolonies/blueprints");
        Map<String, JsonObject> out = new TreeMap<>();
        List<Path> files;
        try (Stream<Path> list = Files.list(folder)) {
            files = new ArrayList<>(list.filter(p -> p.toString().endsWith(".json")).toList());
        }
        for (Path file : files) {
            String name = file.getFileName().toString();
            out.put(name.substring(0, name.length() - 5), read(file));
        }
        return out;
    }

    private static String blockId(String state) {
        int bracket = state.indexOf('[');
        String id = (bracket < 0 ? state : state.substring(0, bracket)).trim();
        return id.contains(":") ? id : "minecraft:" + id;
    }

    private static String namespace(String id) {
        return id.substring(0, id.indexOf(':'));
    }

    private static int width(JsonObject blueprint) {
        return blueprint.getAsJsonArray("layers").get(0).getAsJsonArray().get(0).getAsString().length();
    }

    private static int depth(JsonObject blueprint) {
        return blueprint.getAsJsonArray("layers").get(0).getAsJsonArray().size();
    }

    /** Every block-entity cell as "state@x,y,z" in plot cells: centred on X, flush with the plot's south edge. */
    private static Set<String> entityCells(JsonObject blueprint, int plotWidth, int plotDepth) {
        JsonObject palette = blueprint.getAsJsonObject("palette");
        JsonArray layers = blueprint.getAsJsonArray("layers");
        int x0 = (plotWidth - width(blueprint)) / 2;
        int z0 = plotDepth - depth(blueprint);
        Set<String> out = new HashSet<>();
        for (int y = 0; y < layers.size(); y++) {
            JsonArray rows = layers.get(y).getAsJsonArray();
            for (int z = 0; z < rows.size(); z++) {
                String row = rows.get(z).getAsString();
                for (int x = 0; x < row.length(); x++) {
                    String key = String.valueOf(row.charAt(x));
                    if (!palette.has(key)) {
                        continue;
                    }
                    String state = palette.get(key).getAsString();
                    if (BLOCK_ENTITIES.contains(blockId(state))) {
                        out.add(state + "@" + (x + x0) + "," + y + "," + (z + z0));
                    }
                }
            }
        }
        return out;
    }

    private static int count(JsonObject blueprint, String block) {
        JsonObject palette = blueprint.getAsJsonObject("palette");
        int n = 0;
        for (JsonElement layer : blueprint.getAsJsonArray("layers")) {
            for (JsonElement row : layer.getAsJsonArray()) {
                for (char c : row.getAsString().toCharArray()) {
                    String key = String.valueOf(c);
                    if (palette.has(key) && block.equals(blockId(palette.get(key).getAsString()))) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    @Test
    @DisplayName("three Machine Shop levels, each keeping NeroColonies' mod-building rules")
    void pure() throws IOException {
        Map<String, JsonObject> all = blueprints();
        assertEquals(new TreeSet<>(LEVELS), all.keySet());
        for (Map.Entry<String, JsonObject> entry : all.entrySet()) {
            String id = entry.getKey();
            JsonObject json = entry.getValue();
            String stage = json.get("stage").getAsString();
            assertTrue("settled".equals(stage) || "growing".equals(stage), id + " stage " + stage);
            for (Map.Entry<String, JsonElement> palette : json.getAsJsonObject("palette").entrySet()) {
                assertEquals(1, palette.getKey().length(), id + " palette key " + palette.getKey());
                String block = blockId(palette.getValue().getAsString());
                assertTrue(AIR.contains(block) || ALLOWED.contains(namespace(block)), id + " places " + block);
            }
            JsonArray materials = json.getAsJsonArray("materials");
            assertTrue(materials != null && materials.size() > 0, id + " lists no materials");
            for (JsonElement material : materials) {
                JsonObject m = material.getAsJsonObject();
                assertTrue(m.has("item") && !m.has("tag"), id + " material " + m);
                assertTrue(ALLOWED.contains(namespace(m.get("item").getAsString())), id + " material " + m);
                assertTrue(m.get("count").getAsInt() > 0, id + " material " + m);
            }
            int level = LEVELS.indexOf(id) + 1;
            assertEquals(level, json.get("level").getAsInt(), id + " level");
            if (level < LEVELS.size()) {
                assertEquals("nerotech:" + LEVELS.get(level), json.get("upgrade_to").getAsString(), id);
            } else {
                assertFalse(json.has("upgrade_to"), id + " is the top level");
            }
        }
    }

    @Test
    @DisplayName("every level has a full floor, fits NeroColonies' default limits, never shrinks and has a name")
    void shapeAndNames() throws IOException {
        JsonObject lang = read(resources().resolve("assets/nerotech/lang/en_us.json"));
        Map<String, JsonObject> all = blueprints();
        int width = 0;
        int depth = 0;
        for (String id : LEVELS) {
            JsonObject json = all.get(id);
            assertNotNull(json, id);
            String name = json.get("name").getAsString();
            assertEquals("blueprint.nerotech." + id, name);
            assertTrue(lang.has(name), "en_us has no " + name);
            JsonObject palette = json.getAsJsonObject("palette");
            JsonArray layers = json.getAsJsonArray("layers");
            assertTrue(layers.size() <= 40, id + " is " + layers.size() + " high");
            JsonArray floor = layers.get(0).getAsJsonArray();
            assertTrue(floor.size() <= 32, id + " is " + floor.size() + " deep");
            for (JsonElement row : floor) {
                String cells = row.getAsString();
                assertTrue(cells.length() <= 32, id + " is " + cells.length() + " wide");
                for (char c : cells.toCharArray()) {
                    String key = String.valueOf(c);
                    assertTrue(palette.has(key) && !AIR.contains(blockId(palette.get(key).getAsString())),
                            id + " has a hole in its floor");
                }
            }
            assertTrue(width(json) >= width && depth(json) >= depth, id + " shrinks");
            width = width(json);
            depth = depth(json);
        }
    }

    @Test
    @DisplayName("every level holds all three machines, more each level, and keeps the ones below in place")
    void machinesGrowAndStay() throws IOException {
        Map<String, JsonObject> all = blueprints();
        JsonObject top = all.get(LEVELS.get(LEVELS.size() - 1));
        int plotWidth = width(top);
        int plotDepth = depth(top);
        for (int i = 0; i < LEVELS.size(); i++) {
            JsonObject level = all.get(LEVELS.get(i));
            assertTrue(count(level, "nerocolonies:storage_crate") > 0, LEVELS.get(i) + " has no Storage Crate");
            for (String machine : MACHINES) {
                assertTrue(count(level, machine) > 0, LEVELS.get(i) + " has no " + machine);
                if (i > 0) {
                    assertTrue(count(level, machine) > count(all.get(LEVELS.get(i - 1)), machine),
                            LEVELS.get(i) + " adds no " + machine);
                }
            }
            for (int j = i + 1; j < LEVELS.size(); j++) {
                Set<String> lower = entityCells(level, plotWidth, plotDepth);
                Set<String> upper = entityCells(all.get(LEVELS.get(j)), plotWidth, plotDepth);
                assertTrue(upper.containsAll(lower), LEVELS.get(i) + "'s machines move in " + LEVELS.get(j));
            }
        }
        assertTrue(count(top, "nerotech:battery_bank") > 0, "level III relays power through a Battery Bank");
        assertTrue(count(top, "nerotech:radiator") > 0, "level III cools its rows with Radiators");
    }

    @Test
    @DisplayName("the tending file names every level and only machines every level places")
    void tending() throws IOException {
        Map<String, JsonObject> all = blueprints();
        JsonObject file = read(resources().resolve("data/nerotech/nerocolonies/tending/machine_shop.json"));
        List<String> buildings = new ArrayList<>();
        for (JsonElement b : file.getAsJsonArray("buildings")) {
            buildings.add(b.getAsString());
        }
        assertEquals(LEVELS.stream().map(id -> "nerotech:" + id).toList(), buildings);
        List<String> blocks = new ArrayList<>();
        for (JsonElement element : file.getAsJsonArray("machines")) {
            JsonObject rule = element.getAsJsonObject();
            String block = rule.get("block").getAsString();
            blocks.add(block);
            assertEquals("nerotech", namespace(block), block);
            for (String id : LEVELS) {
                assertTrue(count(all.get(id), block) > 0, id + " does not place " + block);
            }
            int lines = 0;
            for (String kind : List.of("inputs", "fuel")) {
                if (!rule.has(kind)) {
                    continue;
                }
                for (JsonElement line : rule.getAsJsonArray(kind)) {
                    JsonObject stock = line.getAsJsonObject();
                    lines++;
                    assertTrue(stock.has("item") != stock.has("tag"), block + " line " + stock);
                    int keep = stock.get("keep").getAsInt();
                    int reserve = stock.has("reserve") ? stock.get("reserve").getAsInt() : 0;
                    assertTrue(keep >= 1 && keep <= 256, block + " keep " + keep);
                    assertTrue(reserve >= 0 && reserve <= 100_000, block + " reserve " + reserve);
                    if (stock.has("face")) {
                        assertTrue(FACES.contains(stock.get("face").getAsString()), block + " face " + stock);
                    }
                }
            }
            if (rule.has("outputs")) {
                lines += rule.getAsJsonArray("outputs").size();
            }
            assertTrue(lines > 0, block + " has no line");
            if (rule.has("output_face")) {
                assertTrue(FACES.contains(rule.get("output_face").getAsString()), block + " output face");
            }
            int budget = rule.has("budget") ? rule.get("budget").getAsInt() : 16;
            assertTrue(budget >= 1 && budget <= 256, block + " budget " + budget);
        }
        assertEquals(MACHINES.stream().sorted().toList(), blocks.stream().sorted().toList());
    }

    @Test
    @DisplayName("The making file names every level, and each thing it makes has the recipe it says")
    void making() throws IOException {
        JsonObject file = read(resources().resolve("data/nerotech/nerocolonies/making/machine_shop.json"));
        List<String> buildings = new ArrayList<>();
        for (JsonElement b : file.getAsJsonArray("buildings")) {
            buildings.add(b.getAsString());
        }
        assertEquals(LEVELS.stream().map(id -> "nerotech:" + id).toList(), buildings);
        assertEquals("nerocolonies:engineer", file.get("trade").getAsString());

        Set<String> crafted = new HashSet<>();
        Set<String> runs = new HashSet<>();
        List<Path> recipes;
        try (Stream<Path> list = Files.list(resources().resolve("data/nerotech/recipe"))) {
            recipes = new ArrayList<>(list.filter(p -> p.toString().endsWith(".json")).toList());
        }
        for (Path path : recipes) {
            JsonObject recipe = read(path);
            String type = recipe.get("type").getAsString();
            if (type.startsWith("minecraft:crafting_")) {
                crafted.add(recipe.getAsJsonObject("result").get("id").getAsString());
            } else if (type.equals("nerotech:ore_processing") || type.equals("nerotech:fabricating")) {
                JsonObject result = recipe.getAsJsonObject("result");
                int count = result.has("count") ? result.get("count").getAsInt() : 1;
                JsonElement ingredient = recipe.get("ingredient");
                List<JsonElement> choices = new ArrayList<>();
                if (ingredient.isJsonArray()) {
                    ingredient.getAsJsonArray().forEach(choices::add);
                } else {
                    choices.add(ingredient);
                }
                for (JsonElement choice : choices) {
                    runs.add(choice.getAsString() + ">" + count + ">" + result.get("id").getAsString());
                }
            }
        }

        Set<String> seen = new HashSet<>();
        for (JsonElement craft : file.getAsJsonArray("crafts")) {
            String item = craft.getAsString();
            assertTrue(seen.add(item), item + " is listed twice");
            assertTrue(crafted.contains(item), item + " has no crafting recipe");
        }
        assertFalse(seen.isEmpty(), "nothing to craft");

        JsonArray makes = file.getAsJsonArray("makes");
        assertFalse(makes.isEmpty(), "nothing to make");
        for (JsonElement element : makes) {
            JsonObject make = element.getAsJsonObject();
            assertEquals(1, make.getAsJsonArray("inputs").size(), "the machines take one input");
            JsonObject input = make.getAsJsonArray("inputs").get(0).getAsJsonObject();
            JsonObject output = make.getAsJsonObject("output");
            assertEquals(1, input.get("count").getAsInt());
            String run = input.get("item").getAsString() + ">" + output.get("count").getAsInt() + ">"
                    + output.get("item").getAsString();
            assertTrue(runs.contains(run), "no machine recipe for " + run);
            assertEquals(3600, make.get("energy").getAsInt(), run + " energy");
        }
    }
}
