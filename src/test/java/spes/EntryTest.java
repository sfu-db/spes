package spes;

import com.google.gson.JsonObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class EntryTest {
    private static final String SCHEMA = "CREATE TABLE t (a INT);";

    @Test
    public void verifiesEquivalentQueries() {
        JsonObject result = Entry.verify(
                "SELECT a FROM t",
                "SELECT a FROM t WHERE 1 = 1",
                SCHEMA);

        assertEquals("true", result.get("decision").getAsString());
    }

    @Test
    public void distinguishesNonEquivalentQueries() {
        JsonObject result = Entry.verify(
                "SELECT a FROM t",
                "SELECT a + 1 FROM t",
                SCHEMA);

        assertEquals("false", result.get("decision").getAsString());
    }

    @Test
    public void reportsInvalidSchemasAsUnknown() {
        JsonObject result = Entry.verify(
                "SELECT a FROM t",
                "SELECT a FROM t",
                "not a schema");

        assertEquals("unknown", result.get("decision").getAsString());
        assertEquals("invalid schema: no CREATE TABLE statement found",
                result.get("reason").getAsString());
    }
}
