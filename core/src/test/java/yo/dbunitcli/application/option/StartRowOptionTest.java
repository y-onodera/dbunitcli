package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StartRowOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void emptyIsValid() {
        assertEquals(List.of(), messages(new StartRowOption("src", "")));
    }

    @Test
    void intIsValid() {
        assertEquals(List.of(), messages(new StartRowOption("src", "3")));
    }

    @Test
    void notIntIsInvalid() {
        assertEquals(List.of("Invalid value for option '-src.startRow': 'a' is not an int")
                , messages(new StartRowOption("src", "a")));
    }
}
