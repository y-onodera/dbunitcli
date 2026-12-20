package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.dto.DataSetLoadDto;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    private static CsvOption option(final String delimiter, final String ignoreQuoted) {
        final DataSetLoadDto dto = new DataSetLoadDto();
        dto.setDelimiter(delimiter);
        dto.setIgnoreQuoted(ignoreQuoted);
        return new CsvOption("src", dto);
    }

    @Test
    void defaultIsValid() {
        assertEquals(List.of(), messages(option(null, null)));
    }

    @Test
    void escapedTabIsSingleCharacter() {
        assertEquals(List.of(), messages(option("\\t", "true")));
    }

    @Test
    void multiCharacterDelimiterIsInvalid() {
        assertEquals(List.of("Invalid value for option '-src.delimiter': expected a single character but was ';;'")
                , messages(option(";;", "false")));
    }

    @Test
    void ignoreQuotedMustBeBoolean() {
        assertEquals(List.of("Invalid value for option '-src.ignoreQuoted': 'yes' is not a boolean")
                , messages(option(",", "yes")));
    }
}
