package io.jahiduls.movies;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class GradleBuildConfigTest {

    private static final Pattern GRADLE_9_DIST = Pattern.compile(
            "(?m)^distributionUrl=https\\\\?://services\\.gradle\\.org/distributions/gradle-9\\.\\d+(\\.\\d+)?-(bin|all)\\.zip$"
    );
    private static final Pattern SPRING_BOOT_PLUGIN = Pattern.compile(
            "id\\s+['\"]org\\.springframework\\.boot['\"]\\s+version\\s+['\"](\\d+)\\.(\\d+)\\.\\d+['\"]"
    );
    private static final Pattern ALIGNED_BOM = Pattern.compile(
            "platform\\(['\"]org\\.springframework\\.boot:spring-boot-dependencies:2\\.7\\.18['\"]\\)"
    );
    private static final Pattern JAVA_VERSION = Pattern.compile("java-version:\\s*['\"]?(\\d+)");

    @Test
    void gradleWrapperTargetsGradle9() throws IOException {
        String properties = new String(
                Files.readAllBytes(Paths.get("gradle/wrapper/gradle-wrapper.properties")),
                StandardCharsets.UTF_8
        );

        assertThat(GRADLE_9_DIST.matcher(properties).find())
                .as("Expected gradle-wrapper.properties to reference a Gradle 9 distribution, got:\n%s", properties)
                .isTrue();
        assertThat(properties).contains("validateDistributionUrl=true");
    }

    @Test
    void buildUsesGradle9CompatibleSpringBootPluginAndAlignedBom() throws IOException {
        String buildGradle = new String(Files.readAllBytes(Paths.get("build.gradle")), StandardCharsets.UTF_8);

        Matcher matcher = SPRING_BOOT_PLUGIN.matcher(buildGradle);
        assertThat(matcher.find())
                .as("Expected org.springframework.boot plugin version declaration in build.gradle")
                .isTrue();
        int major = Integer.parseInt(matcher.group(1));
        int minor = Integer.parseInt(matcher.group(2));
        assertThat(major > 3 || (major == 3 && minor >= 5))
                .as("Expected Spring Boot Gradle plugin >= 3.5 for Gradle 9 compatibility, got %d.%d", major, minor)
                .isTrue();

        assertThat(buildGradle)
                .doesNotContain("io.spring.dependency-management");
        assertThat(ALIGNED_BOM.matcher(buildGradle).find())
                .as("Expected non-enforced Spring Boot 2.7.18 dependencies platform BOM in build.gradle")
                .isTrue();
    }

    @Test
    void serviceWorkflowConfiguresJava17OrNewerForGradle9() throws IOException {
        Path workflow = Paths.get("../.github/workflows/service.yml");
        assertThat(Files.exists(workflow)).isTrue();

        String content = new String(Files.readAllBytes(workflow), StandardCharsets.UTF_8);
        Matcher matcher = JAVA_VERSION.matcher(content);
        boolean sawJavaVersion = false;
        while (matcher.find()) {
            sawJavaVersion = true;
            int majorVersion = Integer.parseInt(matcher.group(1));
            assertThat(majorVersion)
                    .as("%s configures java-version %d, but Gradle 9 requires Java 17+", workflow, majorVersion)
                    .isGreaterThanOrEqualTo(17);
        }
        assertThat(sawJavaVersion)
                .as("Expected at least one java-version declaration in %s", workflow)
                .isTrue();
    }
}
