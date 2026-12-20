package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RegexOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void headerSplitAndDataSplitAreValid() {
        assertEquals(List.of(), messages(new RegexOption("src", "\\s+", "\\s+", null)));
    }

    @Test
    void headerNameInsteadOfHeaderSplitIsValid() {
        assertEquals(List.of(), messages(new RegexOption("src", null, ",", "A,B")));
    }

    @Test
    void dataSplitAndHeaderAreRequired() {
        assertEquals(List.of("Missing required option: '-src.regDataSplit=<regDataSplit>'"
                        , "Error: Missing required argument (specify one of these): (-src.regHeaderSplit=<regHeaderSplit> | -src.headerName=<headerName>)")
                , messages(new RegexOption("src", null, null, null)));
    }

    @Test
    void invalidRegexIsInvalid() {
        assertEquals(List.of("Invalid value for option '-src.regDataSplit': invalid regex: '[a' (Unclosed character class)"
                        , "Invalid value for option '-src.regHeaderSplit': invalid regex: '(b' (Unclosed group)")
                , messages(new RegexOption("src", "(b", "[a", null)));
    }
}
