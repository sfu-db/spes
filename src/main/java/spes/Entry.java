package spes;

import AlgeNode.AlgeNode;
import AlgeNodeParser.AlgeNodeParserPair;
import AlgeRule.AlgeRule;
import Z3Helper.z3Utility;
import com.google.gson.JsonObject;
import com.microsoft.z3.Context;
import org.apache.calcite.plan.RelOptUtil;
import org.apache.calcite.rel.RelNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Command-line entry point for SPES.
 */
public final class Entry {
    private Entry() {
    }

    public static void main(String[] args) {
        final Map<String, String> options;
        try {
            options = parseOptions(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            printUsage();
            System.exit(2);
            return;
        }

        if (options.containsKey("help")) {
            printUsage();
            return;
        }

        String sql1 = required(options, "sql1");
        String sql2 = required(options, "sql2");
        String schema = required(options, "schema");
        if (sql1 == null || sql2 == null || schema == null) {
            printUsage();
            System.exit(2);
            return;
        }

        try {
            schema = readSchemaArgument(schema);
        } catch (IOException e) {
            JsonObject result = unknown("cannot read schema: " + e.getMessage());
            System.out.println(result);
            System.exit(2);
            return;
        }

        System.out.println(verify(sql1, sql2, schema));
    }

    /**
     * Verify two SQL queries under the supplied CREATE TABLE definitions.
     */
    public static JsonObject verify(String sql1, String sql2, String schema) {
        if (containsUnsupportedFeature(sql1) || containsUnsupportedFeature(sql2)) {
            return unknown("sql feature not supported");
        }

        final RelNode plan1;
        final RelNode plan2;
        try {
            plan1 = new SpesParser(schema).getRelNode(sql1);
            plan2 = new SpesParser(schema).getRelNode(sql2);
        } catch (IllegalArgumentException e) {
            return unknown("invalid schema: " + e.getMessage());
        } catch (Exception e) {
            return unknown("syntax or validation error in sql");
        }

        try (Context context = new Context()) {
            z3Utility.reset();
            AlgeNode expression1 =
                    AlgeRule.normalize(AlgeNodeParserPair.constructAlgeNode(plan1, context));
            AlgeNode expression2 =
                    AlgeRule.normalize(AlgeNodeParserPair.constructAlgeNode(plan2, context));

            JsonObject result = new JsonObject();
            result.addProperty("decision", expression1.isEq(expression2) ? "true" : "false");
            result.addProperty("plan1", RelOptUtil.toString(plan1));
            result.addProperty("plan2", RelOptUtil.toString(plan2));
            return result;
        } catch (Exception e) {
            return unknown("sql feature not supported");
        } catch (LinkageError e) {
            return unknown(
                    "Z3 native libraries are unavailable; set LD_LIBRARY_PATH "
                            + "to the directory containing libz3.so and libz3java.so");
        }
    }

    private static JsonObject unknown(String reason) {
        JsonObject result = new JsonObject();
        result.addProperty("decision", "unknown");
        result.addProperty("reason", reason);
        return result;
    }

    private static boolean containsUnsupportedFeature(String sql) {
        String normalized = " " + sql.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ") + " ";
        String[] keywords = {
                " VALUES ", " EXISTS ", " ROW ", " ORDER ", " CAST ",
                " INTERSECT ", " EXCEPT ", " IN "
        };
        for (String keyword : keywords) {
            if (normalized.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, String> parseOptions(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String argument = args[i];
            if (!argument.startsWith("-")) {
                throw new IllegalArgumentException("unexpected argument: " + argument);
            }

            String option = argument.replaceFirst("^-+", "");
            int equals = option.indexOf('=');
            if (equals >= 0) {
                options.put(option.substring(0, equals), option.substring(equals + 1));
            } else if ("help".equals(option) || "h".equals(option)) {
                options.put("help", "true");
            } else {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("missing value for -" + option);
                }
                options.put(option, args[++i]);
            }
        }
        return options;
    }

    private static String required(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.trim().isEmpty()) {
            System.err.println("missing required option: -" + name);
            return null;
        }
        return value;
    }

    private static String readSchemaArgument(String value) throws IOException {
        String pathValue = value.startsWith("@") ? value.substring(1) : value;
        try {
            Path path = Paths.get(pathValue);
            if (value.startsWith("@") || Files.isRegularFile(path)) {
                return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
            }
        } catch (InvalidPathException ignored) {
            // The argument is inline DDL rather than a path.
        }
        return value;
    }

    private static void printUsage() {
        System.err.println(
                "Usage: java -jar equitas.jar "
                        + "-sql1 <query1> -sql2 <query2> -schema <ddl-or-file>\n"
                        + "       java -jar equitas.jar "
                        + "-sql1=<query1> -sql2=<query2> -schema=<ddl-or-file>\n\n"
                        + "The schema may be inline CREATE TABLE DDL, a file path, "
                        + "or @ followed by a file path.");
    }
}
