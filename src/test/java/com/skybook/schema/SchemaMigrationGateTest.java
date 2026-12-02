package com.skybook.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class SchemaMigrationGateTest {

    private static final Pattern VERSION_PREFIX = Pattern.compile("^V(\\d+)__.*\\.sql$");

    @Test
    void migrationsAreSequentialImmutableAndContainExpectedV5SchemaChanges() throws Exception {
        Resource[] resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:db/migration/V*.sql");

        assertThat(resources).isNotEmpty();

        List<Integer> versions = new ArrayList<>();
        String v5Sql = null;

        for (Resource resource : resources) {
            String filename = resource.getFilename();
            assertThat(filename).isNotNull();
            Matcher matcher = VERSION_PREFIX.matcher(filename);
            assertThat(matcher.matches())
                    .as("Migration filename must match Flyway Vx__name.sql: %s", filename)
                    .isTrue();

            int version = Integer.parseInt(matcher.group(1));
            versions.add(version);

            String sql = resource.getContentAsString(StandardCharsets.UTF_8);
            String upper = sql.toUpperCase(Locale.ROOT);
            assertThat(upper)
                    .as("Migration %s must not contain destructive DROP TABLE or TRUNCATE", filename)
                    .doesNotContain("DROP TABLE")
                    .doesNotContain("TRUNCATE");

            if (version == 5) {
                v5Sql = sql;
            }
        }

        Collections.sort(versions);
        assertThat(versions).containsExactly(1, 2, 3, 4, 5);
        assertThat(v5Sql).isNotNull()
                .contains("CREATE TABLE IF NOT EXISTS fx_rates")
                .contains("meal_preference")
                .contains("ground_privilege")
                .contains("'USD'")
                .contains("'BRL'")
                .contains("'EUR'")
                .contains("'GBP'");
    }
}
