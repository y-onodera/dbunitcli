package yo.dbunitcli.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import yo.dbunitcli.Strings;
import yo.dbunitcli.common.Parameter;
import yo.dbunitcli.resource.FileResources;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

public interface Command<DTO extends CommandDto, T extends CommandLineOption<DTO>> {

    Logger LOGGER = LoggerFactory.getLogger(Command.class);

    Pattern JDBC_PASS = Pattern.compile("^(-[\\w.]*jdbcPass=).*$");

    default void exec(final String[] args) {
        try {
            FileResources.runInContext(() -> this.exec(this.parseOption(args, Parameter.none())));
        } catch (final CommandFailException ex) {
            Command.LOGGER.info(ex.getMessage());
            Command.exit(1);
        } catch (final CommandLine.ParameterException | OptionValidationException ex) {
            // picocliの既定のエラー表示に揃え、メッセージだけをstderrに出して使い方の誤りの終了コードで終える
            System.err.println(ex.getMessage());
            Command.exit(CommandLine.ExitCode.USAGE);
        } catch (final Throwable th) {
            Command.LOGGER.error("args:{}", Arrays.toString(Command.maskPassword(args)));
            Command.LOGGER.error("error:", th);
            System.err.println(Command.errorMessage(th));
            Command.exit(1);
        }
    }

    private static String[] maskPassword(final String[] args) {
        return Arrays.stream(args)
                .map(it -> JDBC_PASS.matcher(it).replaceFirst("$1****"))
                .toArray(String[]::new);
    }

    /**
     * 例外を包んだだけの層（メッセージが原因のtoStringそのもの）を飛ばし、原因を説明しているメッセージを返す
     */
    static String errorMessage(final Throwable th) {
        Throwable target = th;
        while (target.getCause() != null && target.getCause() != target
               && (target.getMessage() == null || target.getMessage().equals(target.getCause().toString()))) {
            target = target.getCause();
        }
        return target.getMessage() != null ? target.getMessage() : target.toString();
    }

    private static void exit(final int status) {
        if (Boolean.getBoolean("dbunitcli.noExit")) {
            throw new RuntimeException(String.valueOf(status));
        }
        System.exit(status);
    }

    /**
     * 展開済みのoptionsを{@link Option#validate()}で検証し、違反があればまとめて{@link OptionValidationException}で投げる
     */
    default void exec(final T options) {
        final List<Option.Violation> violations = options.validate();
        if (!violations.isEmpty()) {
            throw new OptionValidationException(violations);
        }
        this.execute(options);
    }

    void execute(T options);

    default void exec(final String[] args, final Parameter param) {
        FileResources.runInContext(() -> this.exec(this.parseOption(args, param)));
    }

    default void exec(final String resultFile, final String[] args, final Parameter param) {
        FileResources.runInContext(() -> this.exec(this.parseOption(resultFile, args, param)));
    }

    DTO createDto(String[] args);

    default T parseOption(final String[] args) {
        return this.parseOption(args, Parameter.NONE);
    }

    default T parseOption(final String[] args, final Parameter param) {
        return this.parseOption(null, args, param);
    }

    default T parseOption(final String result, final String[] args, final Parameter param) {
        final DTO dto = this.createDto(this.getExpandArgs(args));
        return this.parseOption(Optional.ofNullable(result)
                .filter(Strings::isNotEmpty)
                .orElseGet(() -> {
                            String resultFile = "result";
                            if (args.length > 0 && args[0].startsWith("@")) {
                                resultFile = FileResources.resultDir(args[0].replace("@", "")).getName();
                                final int extension = resultFile.lastIndexOf(".");
                                if (extension > 0) {
                                    resultFile = resultFile.substring(0, extension);
                                }
                            }
                            return resultFile;
                        }
                ), dto, param.addAll(dto.getInputParam()));
    }

    T parseOption(String resultFile, DTO dto, final Parameter param);

    default String[] getExpandArgs(final String[] args) {
        final List<String> result = new ArrayList<>();
        for (final String arg : args) {
            if (arg.startsWith("@")) {
                final File file = FileResources.searchWorkspace(arg.substring(1));
                if (!file.exists()) {
                    throw new AssertionError("file not exists :" + file.getPath());
                }
                try {
                    result.addAll(Files.readAllLines(file.toPath()));
                } catch (final IOException ex) {
                    throw new AssertionError("Failed to parse " + file, ex);
                }
            } else {
                result.add(arg);
            }
        }
        return result.toArray(new String[0]);
    }

    default String resultDir(String name, String[] args, Parameter parameter) {
        return "";
    }

    class CommandFailException extends RuntimeException {
        private final String message;

        public CommandFailException(final String message) {
            this.message = message;
        }

        @Override
        public String getMessage() {
            return this.message;
        }
    }
}
