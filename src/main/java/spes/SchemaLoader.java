package spes;

import org.apache.calcite.rel.type.RelDataType;
import org.apache.calcite.rel.type.RelDataTypeFactory;
import org.apache.calcite.schema.SchemaPlus;
import org.apache.calcite.schema.impl.AbstractTable;
import org.apache.calcite.sql.type.SqlTypeName;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal CREATE TABLE loader for the schemas consumed by the SPES CLI.
 */
final class SchemaLoader {
    private static final Pattern CREATE_TABLE = Pattern.compile(
            "(?is)\\bCREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?([^\\s(]+)\\s*\\(");
    private static final Pattern COLUMN = Pattern.compile(
            "^\\s*(`[^`]+`|\"[^\"]+\"|\\[[^]]+]|[^\\s]+)\\s+(.+)$",
            Pattern.DOTALL);

    private SchemaLoader() {
    }

    static void load(String ddl, SchemaPlus schema) {
        Matcher matcher = CREATE_TABLE.matcher(ddl);
        int tableCount = 0;
        while (matcher.find()) {
            int openParen = matcher.end() - 1;
            int closeParen = matchingParen(ddl, openParen);
            if (closeParen < 0) {
                throw new IllegalArgumentException("unclosed table definition");
            }

            String tableName = normalizeTableName(matcher.group(1));
            List<ColumnDefinition> columns =
                    parseColumns(ddl.substring(openParen + 1, closeParen));
            if (columns.isEmpty()) {
                throw new IllegalArgumentException("table " + tableName + " has no columns");
            }

            schema.add(tableName, new DdlTable(columns));
            tableCount++;
        }

        if (tableCount == 0) {
            throw new IllegalArgumentException("no CREATE TABLE statement found");
        }
    }

    private static int matchingParen(String text, int openParen) {
        int depth = 0;
        char quote = 0;
        for (int i = openParen; i < text.length(); i++) {
            char current = text.charAt(i);
            if (quote != 0) {
                if (current == quote && (i + 1 >= text.length() || text.charAt(i + 1) != quote)) {
                    quote = 0;
                } else if (current == quote) {
                    i++;
                }
                continue;
            }
            if (current == '\'' || current == '"' || current == '`') {
                quote = current;
            } else if (current == '(') {
                depth++;
            } else if (current == ')' && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static List<ColumnDefinition> parseColumns(String definitions) {
        List<ColumnDefinition> columns = new ArrayList<>();
        for (String definition : splitTopLevel(definitions)) {
            String trimmed = definition.trim();
            String upper = trimmed.toUpperCase(Locale.ROOT);
            if (upper.isEmpty()
                    || upper.startsWith("PRIMARY ")
                    || upper.startsWith("FOREIGN ")
                    || upper.startsWith("UNIQUE ")
                    || upper.startsWith("CONSTRAINT ")
                    || upper.startsWith("CHECK ")
                    || upper.startsWith("KEY ")) {
                continue;
            }

            Matcher matcher = COLUMN.matcher(trimmed);
            if (!matcher.matches()) {
                throw new IllegalArgumentException("invalid column definition: " + trimmed);
            }

            String name = unquote(matcher.group(1)).toUpperCase(Locale.ROOT);
            String typeDefinition = matcher.group(2);
            columns.add(new ColumnDefinition(
                    name,
                    sqlType(typeDefinition),
                    precision(typeDefinition),
                    scale(typeDefinition),
                    !typeDefinition.toUpperCase(Locale.ROOT).contains("NOT NULL")));
        }
        return columns;
    }

    private static List<String> splitTopLevel(String text) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        int depth = 0;
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (quote != 0) {
                if (current == quote && (i + 1 >= text.length() || text.charAt(i + 1) != quote)) {
                    quote = 0;
                } else if (current == quote) {
                    i++;
                }
            } else if (current == '\'' || current == '"' || current == '`') {
                quote = current;
            } else if (current == '(') {
                depth++;
            } else if (current == ')') {
                depth--;
            } else if (current == ',' && depth == 0) {
                parts.add(text.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(text.substring(start));
        return parts;
    }

    private static SqlTypeName sqlType(String definition) {
        String type = definition.trim().toUpperCase(Locale.ROOT)
                .replaceFirst("\\s.*$", "")
                .replaceFirst("\\(.*$", "");
        if (type.contains("CHAR") || type.equals("TEXT") || type.equals("STRING")
                || type.equals("ENUM")) {
            return SqlTypeName.VARCHAR;
        }
        if (type.equals("BIGINT")) {
            return SqlTypeName.BIGINT;
        }
        if (type.equals("SMALLINT")) {
            return SqlTypeName.SMALLINT;
        }
        if (type.equals("TINYINT")) {
            return SqlTypeName.TINYINT;
        }
        if (type.contains("INT") || type.equals("SERIAL")) {
            return SqlTypeName.INTEGER;
        }
        if (type.equals("DECIMAL") || type.equals("NUMERIC") || type.equals("NUMBER")) {
            return SqlTypeName.DECIMAL;
        }
        if (type.equals("DOUBLE") || type.equals("DOUBLE PRECISION")) {
            return SqlTypeName.DOUBLE;
        }
        if (type.equals("FLOAT")) {
            return SqlTypeName.FLOAT;
        }
        if (type.equals("REAL")) {
            return SqlTypeName.REAL;
        }
        if (type.equals("BOOL") || type.equals("BOOLEAN")) {
            return SqlTypeName.BOOLEAN;
        }
        if (type.equals("DATE")) {
            return SqlTypeName.DATE;
        }
        if (type.equals("TIME")) {
            return SqlTypeName.TIME;
        }
        if (type.startsWith("TIMESTAMP") || type.equals("DATETIME")) {
            return SqlTypeName.TIMESTAMP;
        }
        if (type.contains("BINARY") || type.contains("BLOB")) {
            return SqlTypeName.VARBINARY;
        }
        return SqlTypeName.ANY;
    }

    private static int precision(String definition) {
        Matcher matcher = Pattern.compile("\\((\\d+)").matcher(definition);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }

    private static int scale(String definition) {
        Matcher matcher = Pattern.compile("\\(\\d+\\s*,\\s*(\\d+)").matcher(definition);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }

    private static String normalizeTableName(String name) {
        String[] parts = name.split("\\.");
        return unquote(parts[parts.length - 1]).toUpperCase(Locale.ROOT);
    }

    private static String unquote(String identifier) {
        if (identifier.length() >= 2) {
            char first = identifier.charAt(0);
            char last = identifier.charAt(identifier.length() - 1);
            if ((first == '`' && last == '`')
                    || (first == '"' && last == '"')
                    || (first == '[' && last == ']')) {
                return identifier.substring(1, identifier.length() - 1);
            }
        }
        return identifier;
    }

    private static final class ColumnDefinition {
        private final String name;
        private final SqlTypeName type;
        private final int precision;
        private final int scale;
        private final boolean nullable;

        private ColumnDefinition(
                String name, SqlTypeName type, int precision, int scale, boolean nullable) {
            this.name = name;
            this.type = type;
            this.precision = precision;
            this.scale = scale;
            this.nullable = nullable;
        }
    }

    private static final class DdlTable extends AbstractTable {
        private final List<ColumnDefinition> columns;

        private DdlTable(List<ColumnDefinition> columns) {
            this.columns = columns;
        }

        @Override
        public RelDataType getRowType(RelDataTypeFactory typeFactory) {
            RelDataTypeFactory.FieldInfoBuilder builder = typeFactory.builder();
            for (ColumnDefinition column : columns) {
                RelDataType type;
                if (column.type == SqlTypeName.DECIMAL
                        && column.precision >= 0 && column.scale >= 0) {
                    type = typeFactory.createSqlType(
                            column.type, column.precision, column.scale);
                } else if ((column.type == SqlTypeName.VARCHAR
                        || column.type == SqlTypeName.VARBINARY)
                        && column.precision >= 0) {
                    type = typeFactory.createSqlType(column.type, column.precision);
                } else {
                    type = typeFactory.createSqlType(column.type);
                }
                builder.add(column.name, typeFactory.createTypeWithNullability(type, column.nullable));
            }
            return builder.build();
        }
    }
}
