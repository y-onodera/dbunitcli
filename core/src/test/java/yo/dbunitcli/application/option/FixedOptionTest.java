package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FixedOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void lengthAndHeaderOfSameCountAreValid() {
        assertEquals(List.of(), messages(new FixedOption("src", "2, 3", null, "A,B")));
    }

    @Test
    void lengthTypeIsCaseInsensitive() {
        assertEquals(List.of(), messages(new FixedOption("src", "2", "byte", "A")));
        assertEquals(List.of(), messages(new FixedOption("src", "2", "CHAR", "A")));
    }

    @Test
    void lengthAndHeaderAreRequired() {
        assertEquals(List.of("Missing required option: '-src.fixedLength=<fixedLength>'"
                        , "Missing required option: '-src.headerName=<headerName>'")
                , messages(new FixedOption("src", null, null, null)));
    }

    @Test
    void lengthMustBeInts() {
        assertEquals(List.of("Invalid value for option '-src.fixedLength': 'x' in '2,x' is not an int")
                , messages(new FixedOption("src", "2,x", null, "A,B")));
    }

    @Test
    void countMustMatch() {
        assertEquals(List.of("Error: -src.fixedLength=<fixedLength> count (2) must match -src.headerName=<headerName> count (3)")
                , messages(new FixedOption("src", "2,3", null, "A,B,C")));
    }

    @Test
    void unknownLengthTypeIsInvalid() {
        assertEquals(List.of("Invalid value for option '-src.fixedLengthType': expected one of [CHAR, BYTE] (case-insensitive) but was 'word'")
                , messages(new FixedOption("src", "2", "word", "A")));
    }
}
