package app.tuxguitarmcp.writer;

import java.util.List;
import java.util.Map;

public final class JsonTest {
    private static int failures = 0;

    public static void main(String[] args) {
        testPrimitives();
        testNestedStructure();
        if (failures > 0) {
            System.err.println(failures + " Pruefung(en) fehlgeschlagen.");
            System.exit(1);
        }
        System.out.println("Alle Pruefungen erfolgreich.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            System.err.println("FEHLER: " + message);
            failures++;
        }
    }

    private static void testPrimitives() {
        check(Json.parse("\"hallo\"").equals("hallo"), "String falsch geparst");
        check(Json.parse("42").equals(42.0), "Ganzzahl falsch geparst");
        check(Json.parse("-3.5").equals(-3.5), "Dezimalzahl falsch geparst");
        check(Boolean.TRUE.equals(Json.parse("true")), "true falsch geparst");
        check(Boolean.FALSE.equals(Json.parse("false")), "false falsch geparst");
        check(Json.parse("null") == null, "null falsch geparst");
    }

    @SuppressWarnings("unchecked")
    private static void testNestedStructure() {
        String json = "{\"title\":\"Test\",\"tags\":[1,2,3],\"nested\":{\"a\":true}}";
        Map<String, Object> result = (Map<String, Object>) Json.parse(json);
        check("Test".equals(result.get("title")), "Verschachtelter String falsch");
        List<Object> tags = (List<Object>) result.get("tags");
        check(tags.size() == 3, "Array-Groesse falsch: " + tags.size());
        check(tags.get(0).equals(1.0), "Array-Element falsch");
        Map<String, Object> nested = (Map<String, Object>) result.get("nested");
        check(Boolean.TRUE.equals(nested.get("a")), "Verschachteltes Objekt falsch");
    }
}
