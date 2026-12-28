package za.co.neroland.nerotech.link;

import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import za.co.neroland.nerotech.factory.LineAnalysis;
import za.co.neroland.nerotech.factory.TargetRule;

/**
 * The pure half of the {@code lines} section (link schema 3): what one production line of a Control Console looks like
 * to the app. It carries the line's name, its program, the verdict and the steps by block id. Never a coordinate, a
 * distance, a dimension, an owner or a player.
 */
final class LinesFormat {

    /** Most lines in one answer. */
    static final int MAX_LINES = 48;

    private LinesFormat() {
    }

    /**
     * One line.
     *
     * @param item   the item id a target counts, or empty while none is chosen
     * @param target how many of it to keep in stock
     * @param stored how many are in stock
     */
    static JsonObject row(String name, TargetRule.Mode mode, String item, int target, int stored, boolean running,
            LineAnalysis.Result result) {
        JsonObject out = new JsonObject();
        out.addProperty("name", name);
        out.addProperty("mode", lower(mode));
        out.addProperty("running", running);
        if (!item.isEmpty()) {
            out.addProperty("item", item);
            out.addProperty("target", target);
            out.addProperty("stored", stored);
        }
        out.addProperty("verdict", result.verdict() == LineAnalysis.Verdict.HELD && mode == TargetRule.Mode.TARGET
                ? "target_reached" : lower(result.verdict()));
        out.addProperty("step", result.step());
        JsonArray steps = new JsonArray();
        for (LineAnalysis.Step step : result.steps()) {
            JsonObject row = new JsonObject();
            row.addProperty("kind", step.kind());
            row.addProperty("machines", step.machines());
            row.addProperty("mover", step.mover());
            JsonObject doing = new JsonObject();
            for (LineAnalysis.Doing what : LineAnalysis.Doing.values()) {
                int pct = NearbyFormat.pct(step.share(what));
                if (pct > 0) {
                    doing.addProperty(lower(what), pct);
                }
            }
            row.add("doing", doing);
            steps.add(row);
        }
        out.add("steps", steps);
        return out;
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
