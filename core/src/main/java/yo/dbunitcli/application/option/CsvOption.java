package yo.dbunitcli.application.option;

import yo.dbunitcli.Strings;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.dto.DataSetLoadDto;
import yo.dbunitcli.dataset.ComparableDataSetParam;

import java.util.List;
import java.util.Optional;

public record CsvOption(
        String prefix
        , String delimiter
        , String ignoreQuoted
) implements ComparableDataSetParamOption {

    private static final String DEFAULT_DELIMITER = ",";

    public CsvOption(final String prefix, final DataSetLoadDto dto) {
        this(prefix
                , Optional.ofNullable(dto.getDelimiter())
                        .filter(Strings::isNotEmpty)
                        .map(it -> it
                                .replace("\\b", "\b")
                                .replace("\\t", "\t")
                                .replace("\\n", "\n")
                                .replace("\\r", "\r")
                                .replace("\\f", "\f")
                        ).orElse("")
                , Strings.isNotEmpty(dto.getIgnoreQuoted()) ? dto.getIgnoreQuoted() : "false");
    }

    @Override
    public String delimiter() {
        return Strings.orDefault(this.delimiter, DEFAULT_DELIMITER);
    }

    @Override
    public String getPrefix() {
        return this.prefix;
    }

    @Override
    public ParametersBuilder toParametersBuilder() {
        return new ParametersBuilder(this.getPrefix())
                .putWithDefault("-delimiter", this.delimiter
                        .replace("\b", "\\b")
                        .replace("\t", "\\t")
                        .replace("\n", "\\n")
                        .replace("\r", "\\r")
                        .replace("\f", "\\f")
                        , DEFAULT_DELIMITER)
                .putFlag("-ignoreQuoted", this.ignoreQuoted);
    }

    /**
     * エスケープ（\t等）を戻した後の区切り文字は1文字でなければならない
     */
    @Override
    public List<Violation> validate() {
        return Option.concat(this.validateSingleChar("-delimiter", this.delimiter)
                , this.validateBoolean("-ignoreQuoted", this.ignoreQuoted));
    }

    @Override
    public ComparableDataSetParam.Builder populate(final ComparableDataSetParam.Builder builder) {
        return builder
                .setDelimiter(this.delimiter().charAt(0))
                .setIgnoreQuoted(Boolean.parseBoolean(this.ignoreQuoted));
    }

}
