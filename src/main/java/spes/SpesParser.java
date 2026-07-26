package spes;

import org.apache.calcite.rel.RelNode;
import org.apache.calcite.schema.SchemaPlus;
import org.apache.calcite.sql.SqlNode;
import org.apache.calcite.tools.FrameworkConfig;
import org.apache.calcite.tools.Frameworks;
import org.apache.calcite.tools.Planner;

/**
 * Creates a fresh Calcite planner for one query and one dynamic schema.
 */
final class SpesParser {
    private final Planner planner;

    SpesParser(String schemaDdl) {
        SchemaPlus schema = Frameworks.createRootSchema(true);
        SchemaLoader.load(schemaDdl, schema);
        FrameworkConfig config = Frameworks.newConfigBuilder()
                .defaultSchema(schema)
                .build();
        planner = Frameworks.getPlanner(config);
    }

    RelNode getRelNode(String sql) throws Exception {
        SqlNode parsed = planner.parse(sql);
        SqlNode validated = planner.validate(parsed);
        return planner.rel(validated).rel;
    }
}
