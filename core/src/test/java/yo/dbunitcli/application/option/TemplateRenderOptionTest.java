package yo.dbunitcli.application.option;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.dto.TemplateRenderDto;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TemplateRenderOptionTest {

    private static List<String> messages(final TemplateRenderDto dto) {
        return new TemplateRenderOption("template", dto).validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void defaultIsValid() {
        assertEquals(List.of(), messages(new TemplateRenderDto()));
    }

    @Test
    void specifiedValidValuesAreValid(@TempDir final Path dir) throws IOException {
        final TemplateRenderDto dto = new TemplateRenderDto();
        dto.setTemplateGroup(Files.writeString(dir.resolve("group.stg"), "").toString());
        dto.setEncoding("MS932");
        dto.setTemplateVarStart("%");
        dto.setTemplateVarStop("%");
        dto.setFormulaProcess("false");
        dto.setEvaluateFormulas("false");
        dto.setForceFormulaRecalc("true");
        dto.setFastFormulaProcess("true");
        dto.setDeleteBlankCells("true");
        assertEquals(List.of(), messages(dto));
    }

    @Test
    void invalidValuesAreInvalid(@TempDir final Path dir) {
        final String group = dir.resolve("nothing.stg").toString();
        final TemplateRenderDto dto = new TemplateRenderDto();
        dto.setTemplateGroup(group);
        dto.setEncoding("xxx");
        dto.setTemplateVarStart("<<");
        dto.setTemplateVarStop(">>");
        dto.setFormulaProcess("a");
        dto.setEvaluateFormulas("b");
        dto.setForceFormulaRecalc("c");
        dto.setFastFormulaProcess("d");
        dto.setDeleteBlankCells("e");
        assertEquals(List.of("Invalid value for option '-template.templateGroup': file not found: '" + group + "'"
                        , "Invalid value for option '-template.encoding': unsupported encoding: 'xxx'"
                        , "Invalid value for option '-template.templateVarStart': expected a single character but was '<<'"
                        , "Invalid value for option '-template.templateVarStop': expected a single character but was '>>'"
                        , "Invalid value for option '-template.formulaProcess': 'a' is not a boolean"
                        , "Invalid value for option '-template.evaluateFormulas': 'b' is not a boolean"
                        , "Invalid value for option '-template.forceFormulaRecalc': 'c' is not a boolean"
                        , "Invalid value for option '-template.fastFormulaProcess': 'd' is not a boolean"
                        , "Invalid value for option '-template.deleteBlankCells': 'e' is not a boolean")
                , messages(dto));
    }
}
