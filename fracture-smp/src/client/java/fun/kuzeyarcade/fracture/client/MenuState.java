package fun.kuzeyarcade.fracture.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The latest data the server sent for the menu. */
public final class MenuState {
    private MenuState() {}
    public static JsonObject data = new JsonObject();
    public static long updatedAt = 0;

    public static void update(String json) {
        try { data = JsonParser.parseString(json).getAsJsonObject(); updatedAt = System.currentTimeMillis(); }
        catch (Exception ignored) {}
    }

    public static JsonObject obj(String k) { JsonElement e = data.get(k); return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
    public static JsonArray arr(String k) { return arr(data, k); }
    public static JsonArray arr(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray(); }
    public static String str(JsonObject o, String k, String d) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsString() : d; }
    public static int num(JsonObject o, String k, int d) { JsonElement e = o.get(k); try { return e != null && e.isJsonPrimitive() ? (int) Math.round(e.getAsDouble()) : d; } catch (Exception x) { return d; } }
    public static double dbl(JsonObject o, String k, double d) { JsonElement e = o.get(k); try { return e != null && e.isJsonPrimitive() ? e.getAsDouble() : d; } catch (Exception x) { return d; } }
    public static long lng(JsonObject o, String k, long d) { JsonElement e = o.get(k); try { return e != null && e.isJsonPrimitive() ? e.getAsLong() : d; } catch (Exception x) { return d; } }
    public static JsonObject obj(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
    public static boolean bool(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() && e.getAsBoolean(); }
}
