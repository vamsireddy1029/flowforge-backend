package com.flowforge.engine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TemplateResolverTest {

    private final TemplateResolver resolver = new TemplateResolver();
    private final Map<String, Object> vars = Map.of(
            "trigger", Map.of("name", "Ada", "age", 36),
            "steps", Map.of("Fetch user", Map.of("statusCode", 200, "body", Map.of("tags", List.of("a", "b")))));

    @Test
    void replacesPlaceholdersInsideText() {
        Map<String, Object> out = resolver.resolve(Map.of("msg", "Hi {{trigger.name}}, status {{steps.Fetch user.statusCode}}"), vars);
        assertThat(out.get("msg")).isEqualTo("Hi Ada, status 200");
    }

    @Test
    void singlePlaceholderKeepsType() {
        Map<String, Object> out = resolver.resolve(Map.of("age", "{{trigger.age}}", "tag", "{{steps.Fetch user.body.tags.1}}"), vars);
        assertThat(out.get("age")).isEqualTo(36);
        assertThat(out.get("tag")).isEqualTo("b");
    }

    @Test
    void unknownPathBecomesEmptyAndNestedStructuresAreResolved() {
        Map<String, Object> out = resolver.resolve(Map.of("x", "{{nope.nothing}}", "list", List.of("{{trigger.name}}")), vars);
        assertThat(out.get("x")).isEqualTo("");
        assertThat(out.get("list")).isEqualTo(List.of("Ada"));
    }
}
