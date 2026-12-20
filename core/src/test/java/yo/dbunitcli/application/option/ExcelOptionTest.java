package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import yo.dbunitcli.application.Option;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExcelOptionTest {

    private static List<String> messages(final Option option) {
        return option.validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void emptyIsValid() {
        assertEquals(List.of(), messages(new ExcelOption("src", null, null)));
    }

    @Test
    void existingSchemaIsValid(@TempDir final Path dir) throws IOException {
        final Path schema = Files.writeString(dir.resolve("schema.json"), "{}");
        assertEquals(List.of(), messages(new ExcelOption("src", schema.toString(), null)));
    }

    @Test
    void missingSchemaIsInvalid(@TempDir final Path dir) {
        final String schema = dir.resolve("nothing.json").toString();
        assertEquals(List.of("Invalid value for option '-src.xlsxSchema': file not found: '" + schema + "'")
                , messages(new ExcelOption("src", schema, null)));
    }
}
