package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.dto.DataSetLoadDto;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AddFileInfoOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void defaultIsValid() {
        assertEquals(List.of(), messages(new AddFileInfoOption("src", new DataSetLoadDto())));
    }

    @Test
    void booleanIsValid() {
        assertEquals(List.of(), messages(new AddFileInfoOption("src", "true")));
        assertEquals(List.of(), messages(new AddFileInfoOption("src", "FALSE")));
    }

    @Test
    void notBooleanIsInvalid() {
        assertEquals(List.of("Invalid value for option '-src.addFileInfo': 'yes' is not a boolean")
                , messages(new AddFileInfoOption("src", "yes")));
    }
}
