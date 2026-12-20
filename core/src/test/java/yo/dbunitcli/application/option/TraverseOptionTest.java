package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.dataset.DataSourceType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TraverseOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void validValuesAreValid() {
        assertEquals(List.of(), messages(new TraverseOption("src", "true", "^skip.*", ".*\\.csv$")));
    }

    @Test
    void emptyPatternsAreValid() {
        assertEquals(List.of(), messages(new TraverseOption("src", "false", null, "")));
    }

    @Test
    void invalidValuesAreInvalid() {
        assertEquals(List.of("Invalid value for option '-src.recursive': 'yes' is not a boolean"
                        , "Invalid value for option '-src.regInclude': invalid regex: '[a' (Unclosed character class)"
                        , "Invalid value for option '-src.regExclude': invalid regex: '(b' (Unclosed group)")
                , messages(new TraverseOption("src", "yes", "(b", "[a")));
    }

    @Test
    void fileTraverseOptionValidatesTraverseOption() {
        assertEquals(List.of("Invalid value for option '-src.recursive': 'yes' is not a boolean")
                , messages(new FileTraverseOption(new TraverseOption("src", "yes", null, null), "", DataSourceType.csv)));
    }
}
