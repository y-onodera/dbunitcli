package yo.dbunitcli.application.command;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import yo.dbunitcli.application.Command;
import yo.dbunitcli.common.Parameter;
import yo.dbunitcli.resource.FileResources;
import yo.dbunitcli.resource.Workers;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

public class Parameterize implements Command<ParameterizeDto, ParameterizeOption> {

    private static final Logger LOGGER = LoggerFactory.getLogger(Parameterize.class);

    public static void main(final String[] args) {
        new Parameterize().exec(args);
    }

    /**
     * パラメータごとにコマンドを実行する。-parallelが2以上なら作業スレッドで並列に実行する（実行順は不定）。
     * ignoreFail=falseで失敗（差分あり・検証エラー・実行時エラー）したら未着手のコマンドは始めず、並列時は実行中のコマンドが終わるのを待ってから失敗させる
     */
    @Override
    public void execute(final ParameterizeOption options) {
        final AtomicInteger failCount = new AtomicInteger();
        final Consumer<Parameter> action = it -> {
            try {
                options.createCommand(it).exec(options.createArgs(it), it);
            } catch (final RuntimeException | AssertionError fail) {
                if (!Boolean.parseBoolean(options.ignoreFail())) {
                    throw fail;
                }
                if (fail instanceof Command.CommandFailException) {
                    Parameterize.LOGGER.info(fail.getMessage());
                } else {
                    Parameterize.LOGGER.error("error:", fail);
                    System.err.println(Command.errorMessage(fail));
                }
                failCount.incrementAndGet();
            }
        };
        try (final Stream<Parameter> params = options.loadParams()) {
            Workers.forEachUntilFailure(options.parallelism(), "parameterize-", params, action);
        }
        if (failCount.get() > 0) {
            Parameterize.LOGGER.info("total fail count:{}", failCount.get());
            throw new Command.CommandFailException("execute has fail count");
        }
    }

    /**
     * 出力先はパラメータごとのコマンドが決めるため、それらに共通する結果ベースディレクトリを返す
     */
    @Override
    public String resultDir(final String name, final String[] args, final Parameter parameter) {
        return FileResources.resultDir().getAbsoluteFile().getPath();
    }

    @Override
    public ParameterizeDto createDto(final String[] args) {
        return ParameterizeOption.toDto(args);
    }

    @Override
    public ParameterizeOption parseOption(final String resultFile, final ParameterizeDto dto, final Parameter param) {
        return new ParameterizeOption(dto, param);
    }

}
