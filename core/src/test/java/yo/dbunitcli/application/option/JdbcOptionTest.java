package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import yo.dbunitcli.application.Option;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JdbcOptionTest {

    @TempDir
    Path dir;

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    private String properties(final String content) throws IOException {
        return Files.writeString(this.dir.resolve("jdbc.properties"), content).toString();
    }

    @Test
    void urlOnlyIsValid() {
        assertEquals(List.of(), messages(new JdbcOption("src", null, "jdbc:h2:mem:test", null, null)));
    }

    @Test
    void propertiesWithUrlIsValid() throws IOException {
        assertEquals(List.of(), messages(new JdbcOption("src", this.properties("url=jdbc:h2:mem:test"), null, null, null)));
    }

    @Test
    void urlOrPropertiesIsRequired() {
        assertEquals(List.of("Error: Missing required argument (specify one of these): (-src.jdbcUrl=<jdbcUrl> | -src.jdbcProperties=<jdbcProperties>)")
                , messages(new JdbcOption("src")));
    }

    @Test
    void missingPropertiesIsInvalid() {
        final String properties = this.dir.resolve("nothing.properties").toString();
        assertEquals(List.of("Invalid value for option '-src.jdbcProperties': file not found: '" + properties + "'")
                , messages(new JdbcOption("src", properties, "jdbc:h2:mem:test", null, null)));
    }

    @Test
    void propertiesWithoutUrlIsInvalid() throws IOException {
        final String properties = this.properties("user=sa");
        assertEquals(List.of("Invalid value for option '-src.jdbcProperties': url is not defined in '" + properties + "'")
                , messages(new JdbcOption("src", properties, null, null, null)));
    }

    @Test
    void propertiesWithoutUrlIsValidWhenUrlIsSpecified() throws IOException {
        assertEquals(List.of(), messages(new JdbcOption("src", this.properties("user=sa"), "jdbc:h2:mem:test", null, null)));
    }
}
