package yo.dbunitcli.application.command;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import yo.dbunitcli.resource.FileResources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 検証を通った後に失敗するケース。実行時エラーは終了コード1でstderrに原因のメッセージ1行、
 * 入力の誤り（未定義の環境変数）は検証エラーと同じ終了コード2になる
 */
class RuntimeErrorTest {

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

    Path createFile(final String path, final String content) throws IOException {
        final Path file = this.workspace.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    String envFile() {
        return FileResources.envFile().getPath();
    }

    @Nested
    class ConvertError {

        Path src;

        @BeforeEach
        void createSrc() throws IOException {
            this.src = RuntimeErrorTest.this.createFile("src/a.csv", "id,name\n1,a\n");
        }

        List<String> convert(final String... args) {
            return CommandExit.stderr("1", new Convert(), args);
        }

        @Test
        void settingSyntaxError() throws IOException {
            final Path setting = RuntimeErrorTest.this.createFile("setting/broken.json", "{ \"settings\": [ ");
            assertEquals(List.of("invalid setting file " + setting + ": Invalid token=EOF at (line no=1, column no=48, offset=47)."
                                 + " Expected tokens are: [CURLYOPEN, SQUAREOPEN, STRING, NUMBER, TRUE, FALSE, NULL]")
                    , this.convert("-src=" + this.src, "-setting=" + setting, "-result=" + RuntimeErrorTest.this.workspace.resolve("result")));
        }

        @Test
        void settingValueTypeError() throws IOException {
            final Path setting = RuntimeErrorTest.this.createFile("setting/wrongType.json", "{ \"settings\": \"a\" }");
            assertEquals(List.of("invalid setting file " + setting + ": unexpected value type: string found where array expected")
                    , this.convert("-src=" + this.src, "-setting=" + setting, "-result=" + RuntimeErrorTest.this.workspace.resolve("result")));
        }

        @Test
        void importedSettingErrorShowsImportedFile() throws IOException {
            final Path imported = RuntimeErrorTest.this.createFile("setting/imported.json", "{ \"settings\": [ { \"name\": [1] } ] }");
            final Path setting = RuntimeErrorTest.this.createFile("setting/main.json"
                    , "{ \"import\": [ { \"path\": \"" + imported.toString().replace("\\", "/") + "\" } ] }");
            assertEquals(List.of("invalid setting file " + imported + ": Array must contain only strings")
                    , this.convert("-src=" + this.src, "-setting=" + setting, "-result=" + RuntimeErrorTest.this.workspace.resolve("result")));
        }

        @Test
        void brokenXlsx() throws IOException {
            final Path xlsx = RuntimeErrorTest.this.createFile("src/broken.xlsx", "not xlsx");
            assertEquals(List.of("No valid entries or contents found, this is not a valid OOXML (Office Open XML) file")
                    , this.convert("-src=" + xlsx, "-srcType=xlsx", "-result=" + RuntimeErrorTest.this.workspace.resolve("result")));
        }

        @Test
        void brokenXls() throws IOException {
            final Path xls = RuntimeErrorTest.this.createFile("src/broken.xls", "not xls");
            assertEquals(List.of("Invalid header signature; read 0x00736C7820746F6E, expected 0xE11AB1A1E011CFD0"
                                 + " - Your file appears not to be a valid OLE2 document")
                    , this.convert("-src=" + xls, "-srcType=xls", "-result=" + RuntimeErrorTest.this.workspace.resolve("result")));
        }

        @Test
        void resultDirIsFile() throws IOException {
            final Path result = RuntimeErrorTest.this.createFile("result/file", "");
            final List<String> stderr = this.convert("-src=" + this.src, "-result=" + result);
            assertEquals(1, stderr.size());
            // 理由の文言はOSの言語で変わるため、書けなかったファイルのパスだけを確かめる
            assertTrue(stderr.getFirst().startsWith(result.resolve("a.csv") + " ("), stderr.getFirst());
        }

        @Test
        void undefinedEnvIsUsageError() {
            assertEquals(List.of("Invalid value for option '-src': env variable not defined: 'nothing' in " + RuntimeErrorTest.this.envFile())
                    , CommandExit.stderr("2", new Convert(), "-src=${env.nothing}/a.csv", "-result=" + RuntimeErrorTest.this.workspace.resolve("result")));
        }
    }

    @Nested
    class GenerateError {

        @Test
        void templateSyntaxError() throws IOException {
            final Path src = RuntimeErrorTest.this.createFile("src/a.csv", "id,name\n1,a\n");
            final Path template = RuntimeErrorTest.this.createFile("template/broken.txt", "$foo(");
            assertEquals(List.of("template syntax error in " + template + ": 1:5: premature EOF")
                    , CommandExit.stderr("1", new Generate(), "-src=" + src, "-generateType=txt", "-template=" + template
                            , "-result=" + RuntimeErrorTest.this.workspace.resolve("result")));
        }
    }

    @Nested
    class RunError {

        @Test
        void cmdExitCodeOtherThanZeroIsFailure() throws IOException {
            final Path script = RuntimeErrorTest.this.createFile("run/fail.cmd", OS.WINDOWS.isCurrentOs() ? "@exit /b 3\r\n" : "#!/bin/sh\nexit 3\n");
            assertTrue(script.toFile().setExecutable(true));
            assertEquals(List.of("script failed with exit code 3: " + script)
                    , CommandExit.stderr("1", new Run(), "-scriptType=cmd", "-src=" + script));
        }

        @Test
        void antBuildFailure() throws IOException {
            final Path script = RuntimeErrorTest.this.createFile("run/fail.xml"
                    , "<project default=\"main\">\n<target name=\"main\">\n<fail message=\"stop build\"/>\n</target>\n</project>\n");
            assertEquals(List.of("stop build")
                    , CommandExit.stderr("1", new Run(), "-scriptType=ant", "-src=" + script));
        }
    }

    @Nested
    class ParameterizeError {

        Path template;

        // テンプレートとして描画されるため、Windowsでも区切りは/にする
        String workspace;

        @BeforeEach
        void createFiles() throws IOException {
            this.workspace = RuntimeErrorTest.this.workspace.toString().replace('\\', '/');
            RuntimeErrorTest.this.createFile("src/broken.xlsx", "not xlsx");
            RuntimeErrorTest.this.createFile("src/good.csv", "id,name\n1,a\n");
            this.template = RuntimeErrorTest.this.createFile("template/convert.txt"
                    , "-src=" + this.workspace + "/src/$param.name$.$param.ext$\n"
                      + "-srcType=$param.ext$\n"
                      + "-result=" + this.workspace + "/result/$param.name$\n");
        }

        Path param(final String... rows) throws IOException {
            return RuntimeErrorTest.this.createFile("param/param.csv", "name,ext\n" + String.join("\n", rows) + "\n");
        }

        boolean converted(final String name) {
            return Files.exists(RuntimeErrorTest.this.workspace.resolve("result/" + name + "/good.csv"));
        }

        @Test
        void errorStopsRemainingCommands() throws IOException {
            assertEquals(List.of("No valid entries or contents found, this is not a valid OOXML (Office Open XML) file")
                    , CommandExit.stderr("1", new Parameterize(), "-param.srcType=csv", "-param.src=" + this.param("broken,xlsx", "good,csv")
                            , "-cmd=convert", "-template=" + this.template));
            assertFalse(this.converted("good"));
        }

        @Test
        void validationErrorStopsRemainingCommands() throws IOException {
            assertEquals(List.of("Invalid value for option '-src.src': file not found: '"
                                 + this.workspace + "/src/missing.csv'")
                    , CommandExit.stderr("2", new Parameterize(), "-param.srcType=csv", "-param.src=" + this.param("missing,csv", "good,csv")
                            , "-cmd=convert", "-template=" + this.template));
            assertFalse(this.converted("good"));
        }

        @Test
        void ignoreFailContinuesAfterErrorAndValidationError() throws IOException {
            assertEquals(List.of("No valid entries or contents found, this is not a valid OOXML (Office Open XML) file"
                            , "Invalid value for option '-src.src': file not found: '"
                              + this.workspace + "/src/missing.csv'")
                    , CommandExit.stderr("1", new Parameterize(), "-param.srcType=csv", "-param.src=" + this.param("broken,xlsx", "missing,csv", "good,csv")
                            , "-cmd=convert", "-ignoreFail=true", "-template=" + this.template));
            assertTrue(this.converted("good"));
        }

        @Test
        void undefinedEnvInTemplateIsUsageError() throws IOException {
            final Path template = RuntimeErrorTest.this.createFile("template/env.txt", "-srcType=csv\n-src=${env.nothing}/a.csv\n");
            assertEquals(List.of("Invalid value for option '-src': env variable not defined: 'nothing' in " + RuntimeErrorTest.this.envFile())
                    , CommandExit.stderr("2", new Parameterize(), "-param.srcType=csv", "-param.src=" + this.param("good,csv")
                            , "-cmd=convert", "-template=" + template));
        }
    }
}
