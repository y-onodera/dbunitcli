package yo.dbunitcli.application;

import picocli.CommandLine;
import yo.dbunitcli.Strings;
import yo.dbunitcli.resource.FileResources;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record ArgumentMapper(String prefix, ArgumentFunction function, ArgumentFilter filter) {

    private static final Pattern ENV_VARIABLE = Pattern.compile("\\$\\{env\\.([^}]+)}");

    public ArgumentMapper(final String prefix) {
        this(prefix, new DefaultArgumentFunction(), new DefaultArgumentFilter());
    }

    public ArgumentMapper(final String prefix, final ArgumentFunction argumentMapper) {
        this(prefix, argumentMapper, new DefaultArgumentFilter());
    }

    public void populate(final String[] args, final CompositeDto compositeDto) {
        compositeDto.dto().forEach(dto -> this.populate(args, dto));
    }

    public void populate(final String[] args, final Object dto) {
        final CommandLine cmdLine = new CommandLine(dto);
        final String[] targetArgs = this.replaceEnv(this.function().apply(args, this.prefix()));
        try {
            cmdLine.parseArgs(this.filter().filterArguments(this.prefix(), cmdLine, targetArgs));
        } catch (final CommandLine.ParameterException ex) {
            throw new CommandLine.ParameterException(cmdLine, this.withPrefix(ex.getMessage(), cmdLine, targetArgs), ex);
        }
    }

    /**
     * prefix付きで指定されたオプションは、エラー表示のオプション名もprefix付きにする（picocliはprefixを除いた名前で表示するため）
     */
    private String withPrefix(final String message, final CommandLine cmdLine, final String[] args) {
        if (Strings.isEmpty(this.prefix())) {
            return message;
        }
        String result = message;
        for (final CommandLine.Model.OptionSpec option : cmdLine.getCommandSpec().options()) {
            for (final String name : option.names()) {
                final String prefixed = Option.withPrefix(this.prefix(), name);
                if (Arrays.stream(args).anyMatch(it -> it.startsWith(prefixed + "="))) {
                    result = result.replace("'" + name + "'", "'" + prefixed + "'")
                                   .replace("'" + name + "=", "'" + prefixed + "=");
                }
            }
        }
        return result;
    }

    private String[] replaceEnv(final String[] args) {
        if (Arrays.stream(args).noneMatch(it -> ENV_VARIABLE.matcher(it).find())) {
            return args;
        }
        final Properties env = ArgumentMapper.loadEnv();
        return Arrays.stream(args)
                .map(it -> ArgumentMapper.replaceEnv(it, env))
                .toArray(String[]::new);
    }

    /**
     * 引数を並べたテキスト中の${env.…}を置換する。テンプレートとして描画する前に置換しないと、${が描画の構文エラーになる
     */
    public static String replaceEnv(final String text) {
        if (!ENV_VARIABLE.matcher(text).find()) {
            return text;
        }
        return ArgumentMapper.replaceEnv(text, ArgumentMapper.loadEnv());
    }

    private static String replaceEnv(final String arg, final Properties env) {
        final Matcher matcher = ENV_VARIABLE.matcher(arg);
        final StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            final String value = env.getProperty(matcher.group(1));
            if (value == null) {
                throw ArgumentMapper.undefinedEnv(arg, matcher);
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /**
     * 未定義の変数は入力の誤りなので、検証エラーとして使い方の誤りの終了コードで終える
     */
    private static OptionValidationException undefinedEnv(final String text, final Matcher matcher) {
        final String reason = "env variable not defined: '" + matcher.group(1) + "' in " + FileResources.envFile().getPath();
        // 引数を改行で並べたテキストでも、変数を含む行のオプション名を示す
        final int lineStart = text.lastIndexOf('\n', matcher.start()) + 1;
        final String line = text.substring(lineStart);
        final int nameEnd = line.indexOf('=');
        if (!line.startsWith("-") || nameEnd < 0 || nameEnd > matcher.start() - lineStart) {
            return new OptionValidationException(List.of(new Option.Violation(List.of(), reason)));
        }
        final String option = line.substring(0, nameEnd);
        return new OptionValidationException(List.of(new Option.Violation(List.of(option)
                , "Invalid value for option '" + option + "': " + reason)));
    }

    private static Properties loadEnv() {
        final Properties result = new Properties();
        final File envFile = FileResources.envFile();
        if (envFile.exists()) {
            try (final Reader reader = Files.newBufferedReader(envFile.toPath(), StandardCharsets.UTF_8)) {
                result.load(reader);
            } catch (final IOException ex) {
                throw new AssertionError("Failed to load " + envFile, ex);
            }
        }
        return result;
    }
}
