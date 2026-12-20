package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JdbcLoadOptionTest {

    private static final JdbcOption JDBC = new JdbcOption("src", null, "jdbc:h2:mem:test", null, null);

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void booleanIsValid() {
        assertEquals(List.of(), messages(new JdbcLoadOption("src", JDBC, "true")));
    }

    @Test
    void useJdbcMetaDataMustBeBoolean() {
        assertEquals(List.of("Invalid value for option '-src.useJdbcMetaData': 'yes' is not a boolean")
                , messages(new JdbcLoadOption("src", JDBC, "yes")));
    }

    @Test
    void jdbcIsAlsoValidated() {
        assertEquals(List.of("Error: Missing required argument (specify one of these): (-src.jdbcUrl=<jdbcUrl> | -src.jdbcProperties=<jdbcProperties>)")
                , messages(new JdbcLoadOption("src", new JdbcOption("src"), "false")));
    }
}
