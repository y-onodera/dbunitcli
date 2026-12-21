package yo.dbunitcli.application.command;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import yo.dbunitcli.application.Command;
import yo.dbunitcli.resource.FileResources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * コマンドを引数付きで実行し、検証エラーで終了コード2になることと、stderrに出る違反メッセージを確かめる
 */
abstract class AbstractValidationTest {

    @TempDir
    Path workspace;

    private String originalNoExit;

    @BeforeEach
    void setUpValidation() {
        System.setProperty(FileResources.PROPERTY_WORKSPACE, this.workspace.toString());
        this.originalNoExit = System.setProperty("dbunitcli.noExit", "true");
    }

    @AfterEach
    void tearDownValidation() {
        System.clearProperty(FileResources.PROPERTY_WORKSPACE);
        // surefireが全テストに-Ddbunitcli.noExit=trueを渡しているため、消さずに元へ戻す
        if (this.originalNoExit == null) {
            System.clearProperty("dbunitcli.noExit");
        } else {
            System.setProperty("dbunitcli.noExit", this.originalNoExit);
        }
    }

    abstract Command<?, ?> command();

    /**
     * 終了コード2で終わることを確かめ、stderrに出た違反メッセージを行ごとに返す
     */
    List<String> violations(final String... args) {
        return CommandExit.stderr("2", this.command(), args);
    }

    void assertViolations(final List<String> expected, final String... args) {
        assertEquals(expected, this.violations(args));
    }

    void assertViolation(final String expected, final String... args) {
        this.assertViolations(List.of(expected), args);
    }

    Path createFile(final String path, final String content) throws IOException {
        final Path file = this.workspace.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    Path createFile(final String path) throws IOException {
        return this.createFile(path, "");
    }

    static String invalid(final String option, final String reason) {
        return "Invalid value for option '" + option + "': " + reason;
    }

    static String notFound(final String option, final String value) {
        return invalid(option, "file not found: '" + value + "'");
    }

    static String notBoolean(final String option, final String value) {
        return invalid(option, "'" + value + "' is not a boolean");
    }
}
