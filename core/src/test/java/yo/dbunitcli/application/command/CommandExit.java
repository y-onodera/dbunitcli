package yo.dbunitcli.application.command;

import yo.dbunitcli.application.Command;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * コマンドを引数付きで実行し、終了コードとstderrに出た行を受け取る。-Ddbunitcli.noExit=trueが前提
 */
record CommandExit(String code, List<String> stderr) {

    static CommandExit exec(final Command<?, ?> command, final String... args) {
        final PrintStream originalErr = System.err;
        final ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
        try {
            final RuntimeException ex = assertThrows(RuntimeException.class, () -> command.exec(args));
            return new CommandExit(ex.getMessage(), err.toString(StandardCharsets.UTF_8).lines().toList());
        } finally {
            System.setErr(originalErr);
        }
    }

    /**
     * 終了コードを確かめ、stderrの行を返す
     */
    static List<String> stderr(final String expectedCode, final Command<?, ?> command, final String... args) {
        final CommandExit result = CommandExit.exec(command, args);
        assertEquals(expectedCode, result.code(), () -> String.join("\n", result.stderr()));
        return result.stderr();
    }
}
