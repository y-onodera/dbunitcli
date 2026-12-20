package yo.dbunitcli.application;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import yo.dbunitcli.application.command.Convert;
import yo.dbunitcli.application.dto.DataSetLoadDto;
import yo.dbunitcli.application.dto.TemplateRenderDto;
import yo.dbunitcli.application.option.ComparableDataSetParamOption;
import yo.dbunitcli.application.option.EncodingOption;
import yo.dbunitcli.application.option.FixedOption;
import yo.dbunitcli.application.option.HeaderNameOption;
import yo.dbunitcli.application.option.TemplateRenderOption;
import yo.dbunitcli.dataset.ComparableDataSetParam;
import yo.dbunitcli.common.Parameter;
import yo.dbunitcli.resource.FileResources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CommandLineOptionValidationTest {

    @TempDir
    Path workspace;

    @BeforeEach
    void setUp() {
        System.setProperty(FileResources.PROPERTY_WORKSPACE, this.workspace.toString());
    }

    @AfterEach
    void tearDown() {
        System.clearProperty(FileResources.PROPERTY_WORKSPACE);
    }

    private void createFile(final String path) throws IOException {
        final Path file = this.workspace.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "");
    }

    private static List<String> messages(final List<Option.Violation> violations) {
        return violations.stream().map(Option.Violation::message).toList();
    }

    @Nested
    class Helper {

        private final TestOption option = new TestOption("new", List.of());

        @Test
        void violationHasPrefixedOptionNames() {
            assertEquals(List.of(List.of("-new.cmd")), this.option.validateRequired("-cmd", "").stream()
                                                                  .map(Option.Violation::options).toList());
            assertEquals(List.of(List.of("-new.cmdParam", "-new.template"))
                    , this.option.validateExclusive("-cmdParam", "a", "-template", "b").stream()
                                 .map(Option.Violation::options).toList());
        }

        @Test
        void requiredEmptyIsInvalid() {
            assertEquals(List.of("Missing required option: '-new.cmd=<cmd>'"), messages(this.option.validateRequired("-cmd", "")));
        }

        @Test
        void requiredSpecifiedIsValid() {
            assertEquals(List.of(), messages(this.option.validateRequired("-cmd", "convert")));
        }

        @Test
        void fileNotExistsIsInvalid() {
            assertEquals(List.of("Invalid value for option '-new.setting': file not found: 'notExists.json'")
                    , messages(this.option.validateFileExists("-setting", "notExists.json", Option.BaseDir.SETTING)));
        }

        @Test
        void fileExistsIsValid() throws IOException {
            CommandLineOptionValidationTest.this.createFile("resources/setting/a.json");
            assertEquals(List.of(), messages(this.option.validateFileExists("-setting", "a.json", Option.BaseDir.SETTING)));
        }

        @Test
        void fileEmptyIsNotChecked() {
            assertEquals(List.of(), messages(this.option.validateFileExists("-setting", "", Option.BaseDir.SETTING)));
        }

        @Test
        void settingIsCommaSeparated() throws IOException {
            CommandLineOptionValidationTest.this.createFile("resources/setting/a.json");
            assertEquals(List.of("Invalid value for option '-new.setting': file not found: 'b.json'")
                    , messages(this.option.validateFilesExist("-setting", "a.json, b.json", Option.BaseDir.SETTING)));
        }
    }

    @Nested
    class Exec {

        @Test
        void validateBeforeExecute() {
            final TestCommand command = new TestCommand();
            final OptionValidationException ex = assertThrows(OptionValidationException.class
                    , () -> command.exec(new TestOption("", List.of(new Option.Violation(List.of(), "error1")
                            , new Option.Violation(List.of(), "error2")))));
            assertEquals("error1\nerror2", ex.getMessage());
            assertEquals(0, command.executed.size());
        }

        @Test
        void executeWhenValid() {
            final TestCommand command = new TestCommand();
            final TestOption option = new TestOption("", List.of());
            command.exec(option);
            assertEquals(List.of(option), command.executed);
        }
    }

    @Nested
    class FormDisplay {

        @Test
        void invalidValueDoesNotBreakFormDisplay() {
            // フォーム表示（toParameters）は型変換しないため、不正な値でも組み立てられる
            assertDoesNotThrow(() -> FileResources.runInContext(
                    () -> new Convert().parseOption(new String[]{"-src.startRow=a", "-src.loadData=ture"}).toParameters()));
        }
    }

    @Nested
    class TemplateRender {

        @Test
        void forceFormulaRecalcIsFalseUnlessSpecifiedTrue() {
            final TemplateRenderDto dto = new TemplateRenderDto();
            assertEquals("false", new TemplateRenderOption("template", dto).forceFormulaRecalc());
            dto.setForceFormulaRecalc("false");
            assertEquals("false", new TemplateRenderOption("template", dto).forceFormulaRecalc());
            dto.setForceFormulaRecalc("true");
            assertEquals("true", new TemplateRenderOption("template", dto).forceFormulaRecalc());
        }
    }

    @Nested
    class JoinedOption {

        @Test
        void sameCheckOfSameKeyAndValueIsSkipped() {
            final ComparableDataSetParamOption option = ComparableDataSetParamOption.join(
                    new EncodingOption("src", "xxx")
                    , new DuplicateKeyOption("src", "xxx", "", "yyy"));
            assertEquals(List.of("Invalid value for option '-src.encoding': unsupported encoding: 'xxx'"
                            , "Invalid value for option '-src.other': unsupported encoding: 'yyy'")
                    , messages(option.validate()));
        }

        @Test
        void sameKeyWithDifferentValueIsCheckedAgain() {
            final ComparableDataSetParamOption option = ComparableDataSetParamOption.join(
                    new EncodingOption("src", "xxx")
                    , new DuplicateKeyOption("src", "zzz", "", ""));
            assertEquals(List.of("Invalid value for option '-src.encoding': unsupported encoding: 'xxx'"
                            , "Invalid value for option '-src.encoding': unsupported encoding: 'zzz'")
                    , messages(option.validate()));
        }

        @Test
        void multiKeyCheckIsNotSkipped() {
            final ComparableDataSetParamOption option = ComparableDataSetParamOption.join(
                    new EncodingOption("src", "UTF-8")
                    , new DuplicateKeyOption("src", "UTF-8", "x", ""));
            assertEquals(List.of("Error: -src.encoding=<encoding>, -src.exclusive=<exclusive> are mutually exclusive (specify only one)")
                    , messages(option.validate()));
        }

        @Test
        void checkNotDoneByPreviousOptionIsNotSkipped() {
            final ComparableDataSetParamOption option = ComparableDataSetParamOption.join(
                    new HeaderNameOption("src", new DataSetLoadDto())
                    , new FixedOption("src", new DataSetLoadDto()));
            assertEquals(List.of("Missing required option: '-src.fixedLength=<fixedLength>'"
                            , "Missing required option: '-src.headerName=<headerName>'")
                    , messages(option.validate()));
        }
    }

    /**
     * EncodingOptionと同じ-encodingを持つ部品
     */
    record DuplicateKeyOption(String prefix, String encoding, String exclusive, String other)
            implements ComparableDataSetParamOption {

        @Override
        public String getPrefix() {
            return this.prefix;
        }

        @Override
        public ParametersBuilder toParametersBuilder() {
            return new ParametersBuilder(this.prefix)
                    .put("-encoding", this.encoding)
                    .put("-exclusive", this.exclusive)
                    .put("-other", this.other);
        }

        @Override
        public List<Option.Violation> validate() {
            return Option.concat(this.validateEncoding("-encoding", this.encoding)
                    , this.validateExclusive("-encoding", this.encoding, "-exclusive", this.exclusive)
                    , this.validateEncoding("-other", this.other));
        }

        @Override
        public ComparableDataSetParam.Builder populate(final ComparableDataSetParam.Builder builder) {
            return builder;
        }
    }

    record TestOption(String prefix, List<Option.Violation> errors) implements CommandLineOption<CommandDto> {

        @Override
        public String getPrefix() {
            return this.prefix;
        }

        @Override
        public List<Option.Violation> validate() {
            return this.errors;
        }

        @Override
        public CommandDto toDto() {
            return new CommandDto();
        }

        @Override
        public Parameter parameter() {
            return Parameter.none();
        }

        @Override
        public ParametersBuilder toParametersBuilder() {
            return new ParametersBuilder(this.prefix);
        }
    }

    static class TestCommand implements Command<CommandDto, TestOption> {

        final List<TestOption> executed = new ArrayList<>();

        @Override
        public void execute(final TestOption options) {
            this.executed.add(options);
        }

        @Override
        public CommandDto createDto(final String[] args) {
            return new CommandDto();
        }

        @Override
        public TestOption parseOption(final String resultFile, final CommandDto dto, final Parameter param) {
            return new TestOption("", List.of());
        }
    }
}
