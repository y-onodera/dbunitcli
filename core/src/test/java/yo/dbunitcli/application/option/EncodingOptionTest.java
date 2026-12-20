package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EncodingOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void supportedEncodingIsValid() {
        assertEquals(List.of(), messages(new EncodingOption("src", "MS932")));
    }

    @Test
    void emptyIsValid() {
        assertEquals(List.of(), messages(new EncodingOption("src", "")));
    }

    @Test
    void unsupportedEncodingIsInvalid() {
        assertEquals(List.of("Invalid value for option '-src.encoding': unsupported encoding: 'xxx'")
                , messages(new EncodingOption("src", "xxx")));
    }

    @Test
    void illegalCharsetNameIsInvalid() {
        assertEquals(List.of("Invalid value for option '-src.encoding': unsupported encoding: 'a b'")
                , messages(new EncodingOption("src", "a b")));
    }
}
