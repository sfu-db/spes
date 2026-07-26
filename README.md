# SQL Query Equivalence
A tool for checking equivalence of SQL queries.

# z3 update
needs to build on z3 4.6 version:
github link: https://github.com/Z3Prover/z3/releases

# test case
1. check SimpleTest in test/java/SimpleQuery/Tests.

# build
Build and test the project with the included Gradle wrapper:

```sh
./gradlew clean build
```

The resulting fat JAR is `build/libs/equitas-1.0-SNAPSHOT.jar`. It contains
the project's Java dependencies, so no separate dependency JARs are needed.

The build uses the Z3 Java JAR and native libraries from `../SQLSolver/lib` by
default. Set `SPES_Z3_DIR` or pass `-Pz3Dir=/path/to/z3/lib` when they are
stored elsewhere:

```sh
SPES_Z3_DIR=/path/to/z3/lib ./gradlew clean build
```

At runtime, Z3 still requires `libz3.so` and `libz3java.so` to be available:

```sh
export LD_LIBRARY_PATH=../SQLSolver/lib
```

Run SPES with two SQL queries and a schema containing `CREATE TABLE`
statements:

```sh
java -jar build/libs/equitas-1.0-SNAPSHOT.jar \
  -sql1 "SELECT deptno FROM emp" \
  -sql2 "SELECT deptno FROM emp WHERE 1 = 1" \
  -schema ../SQLSolver/sqlsolver_data/schemas/calcite_test.base.schema.sql
```

The CLI accepts both `-option value` and `-option=value`. The schema may be
inline DDL, a file path, or `@` followed by a file path. The result is emitted
as one JSON object.
