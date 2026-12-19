package yo.dbunitcli.application.option;

import yo.dbunitcli.Strings;
import yo.dbunitcli.application.dto.DataSetLoadDto;
import yo.dbunitcli.dataset.ComparableDataSetParam;
import yo.dbunitcli.dataset.producer.ComparableCsvDataSetProducer;

import java.nio.charset.Charset;
import java.util.List;

public record EncodingOption(String prefix, String encoding, boolean allowBom) implements ComparableDataSetParamOption {

    public EncodingOption(final String prefix, final DataSetLoadDto dto) {
        this(prefix, dto.getEncoding(), false);
    }

    /**
     * 文字コードに加えて、BOMを読み飛ばす指定（{@link ComparableCsvDataSetProducer#UTF8_BOM}）を受け付ける
     */
    public static EncodingOption withBom(final String prefix, final DataSetLoadDto dto) {
        return new EncodingOption(prefix, dto.getEncoding(), true);
    }

    /**
     * 文字コードのオプションが空ならシステムの既定の文字コードにする
     */
    public static String orDefault(final String encoding) {
        return Strings.orDefault(encoding, EncodingOption.defaultEncoding());
    }

    public static String orDefault(final String encoding, final Charset defaultCharset) {
        return Strings.orDefault(encoding, defaultCharset.displayName());
    }

    /**
     * 未入力時に使われる文字コード（GUIのプレースホルダー）
     */
    public static String defaultEncoding() {
        return Charset.defaultCharset().displayName();
    }

    @Override
    public String encoding() {
        return EncodingOption.orDefault(this.encoding);
    }

    @Override
    public String getPrefix() {
        return this.prefix;
    }

    @Override
    public ParametersBuilder toParametersBuilder() {
        return new ParametersBuilder(this.getPrefix())
                .putWithDefault("-encoding", this.encoding, EncodingOption.defaultEncoding());
    }

    @Override
    public List<Violation> validate() {
        if (this.allowBom && ComparableCsvDataSetProducer.UTF8_BOM.equalsIgnoreCase(this.encoding)) {
            return List.of();
        }
        return this.validateEncoding("-encoding", this.encoding);
    }

    @Override
    public ComparableDataSetParam.Builder populate(final ComparableDataSetParam.Builder builder) {
        return builder.setEncoding(this.encoding());
    }

}
