package yo.dbunitcli.application.option;

import yo.dbunitcli.Strings;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.dto.DataSetLoadDto;
import yo.dbunitcli.application.json.FromJsonTableSeparatorsBuilder;
import yo.dbunitcli.dataset.ComparableDataSetParam;
import yo.dbunitcli.dataset.DataSourceType;
import yo.dbunitcli.dataset.TableSeparators;
import yo.dbunitcli.dataset.producer.ComparableDdlMetaDataProducer;

import java.io.File;
import java.io.IOException;
import java.util.List;

public record DataSetLoadOption(
        String prefix
        , boolean enableSrcTypeNone
        , DataSourceType srcType
        , String src
        , String setting
        , String settingEncoding
        , String settingTargetOnly
        , String regTableInclude
        , String regTableExclude
        , String loadData
        , String loadMetaData
        , String includeMetaData
        , ComparableDataSetParamOption dataSetParam
        , BaseDir settingBaseDir
) implements Option {

    private static DataSourceType getSrcType(final DataSetLoadDto dto) {
        return dto.getSrcType() != null ? dto.getSrcType() : DataSourceType.csv;
    }

    public DataSetLoadOption(final String prefix, final DataSetLoadDto dto) {
        this(prefix, dto, false);
    }

    public DataSetLoadOption(final String prefix, final DataSetLoadDto dto, final boolean enableSrcTypeNone) {
        this(prefix, dto, enableSrcTypeNone, BaseDir.SETTING);
    }

    public DataSetLoadOption(final String prefix, final DataSetLoadDto dto, final boolean enableSrcTypeNone
            , final BaseDir settingBaseDir) {
        this(prefix
                , enableSrcTypeNone
                , DataSetLoadOption.getSrcType(dto)
                , DataSetLoadOption.getSrcType(dto) != DataSourceType.none && Strings.isNotEmpty(dto.getSrc())
                        ? dto.getSrc()
                        : null
                , dto.getSetting()
                , dto.getSettingEncoding()
                , Strings.isNotEmpty(dto.getSettingTargetOnly()) ? dto.getSettingTargetOnly() : "false"
                , dto.getRegTableInclude()
                , dto.getRegTableExclude()
                , Strings.isNotEmpty(dto.getLoadData()) ? dto.getLoadData() : "true"
                , Strings.isNotEmpty(dto.getLoadMetaData()) ? dto.getLoadMetaData() : "false"
                , Strings.isNotEmpty(dto.getIncludeMetaData()) ? dto.getIncludeMetaData() : "false"
                , new DataSourceTypeOptionFactory().create(prefix, DataSetLoadOption.getSrcType(dto), dto)
                , settingBaseDir
        );
    }

    @Override
    public String settingEncoding() {
        return EncodingOption.orDefault(this.settingEncoding);
    }

    @Override
    public String getPrefix() {
        return this.prefix;
    }

    @Override
    public ParametersBuilder toParametersBuilder() {
        final ParametersBuilder result = new ParametersBuilder(this.getPrefix());
        result.put("-srcType", this.srcType, DataSourceType.class
                , this.enableSrcTypeNone ? Filter.any() : Filter.exclude(DataSourceType.none), false);
        if (this.srcType == null || this.srcType == DataSourceType.none) {
            return result;
        }
        return result.putFileOrDir("-src", this.src, true, this.srcBaseDir())
                .putAll(this.dataSetParam.toParameters())
                .putFile("-setting", this.setting, BaseDir.SETTING)
                .putWithDefault("-settingEncoding", this.settingEncoding, EncodingOption.defaultEncoding())
                .putFlag("-settingTargetOnly", this.settingTargetOnly)
                .put("-regTableInclude", this.regTableInclude)
                .put("-regTableExclude", this.regTableExclude)
                .putFlag("-loadData", this.loadData)
                .putFlag("-loadMetaData", this.loadMetaData)
                .putFlag("-includeMetaData", this.includeMetaData);
    }

    /**
     * 行を読むかどうかをコマンドが決める場合のパラメータ（-loadData・-loadMetaDataを出さない）
     */
    public ParametersBuilder toParametersBuilderWithoutLoadData() {
        return this.toParametersBuilder()
                .remove("-" + this.prefix + ".loadData")
                .remove("-" + this.prefix + ".loadMetaData");
    }

    /**
     * 読み込みが必須のコマンド用。画面の選択肢（{@link #toParametersBuilder()}）と同じくnoneを受け付けない
     */
    public List<Violation> validateSrcTypeIsNotNone() {
        if (this.srcType != DataSourceType.none) {
            return List.of();
        }
        return this.validateOneOf("-srcType", this.srcType.name()
                , Option.names(DataSourceType.values()).stream().filter(it -> !it.equals(DataSourceType.none.name())).toList());
    }

    /**
     * srcType=noneは読み込まないため検証しない。-srcは未指定ならカレントディレクトリを読むため必須にしない
     */
    @Override
    public List<Violation> validate() {
        if (this.srcType == null || this.srcType == DataSourceType.none) {
            return List.of();
        }
        return Option.concat(this.validateFileExists("-src", this.src, this.srcBaseDir())
                , this.validateFilesExist("-setting", this.setting, this.settingBaseDir)
                , this.validateEncoding("-settingEncoding", this.settingEncoding)
                , this.validateBoolean("-settingTargetOnly", this.settingTargetOnly)
                , this.validateRequiredByFlag("-settingTargetOnly", this.settingTargetOnly, "-setting", this.setting)
                , this.validatePattern("-regTableInclude", this.regTableInclude)
                , this.validatePattern("-regTableExclude", this.regTableExclude)
                , this.validateBoolean("-loadData", this.loadData)
                , this.validateBoolean("-loadMetaData", this.loadMetaData)
                , this.validateBoolean("-includeMetaData", this.includeMetaData)
                , this.dataSetParam.validate());
    }

    public ComparableDataSetParam.Builder getParam() {
        final File srcFile = Strings.isNotEmpty(this.src) ? this.srcBaseDir().search(this.src) : new File(".");
        if (this.srcType != DataSourceType.none) {
            this.assertFileExists(srcFile);
        }
        return this.dataSetParam.populate(ComparableDataSetParam
                .builder()
                .setSource(this.srcType)
                .setSrc(srcFile)
                .setTableSeparators(this.getTableSeparators())
                .setRegTableInclude(this.regTableInclude)
                .setRegTableExclude(this.regTableExclude)
                .setLoadData(Boolean.parseBoolean(this.loadData))
                .setDescriptor(Boolean.parseBoolean(this.loadMetaData) ? ComparableDdlMetaDataProducer::forSource : null)
                .setMapIncludeMetaData(Boolean.parseBoolean(this.includeMetaData))
        );
    }

    // sql/table/csvqの-srcはworkspaceのresources配下に置くリソースファイル。それ以外はデータセット
    private BaseDir srcBaseDir() {
        return switch (this.srcType) {
            case sql -> BaseDir.SQL;
            case table -> BaseDir.TABLE;
            case csvq -> BaseDir.CSVQ;
            case null, default -> BaseDir.DATASET;
        };
    }

    public void assertFileExists(final File file) {
        if (!file.exists()) {
            throw new AssertionError(file + " is not exist", new IllegalArgumentException(file.toString()));
        }
    }

    /**
     * -settingTargetOnly=trueなら設定の対象のテーブルだけを読み込む。
     * settingが無ければ絞らない（コマンド実行時はvalidateで弾くため、ここに来るのはプレビュー等でsettingを外して読む場合）
     */
    public TableSeparators getTableSeparators() {
        try {
            final TableSeparators result = new FromJsonTableSeparatorsBuilder(this.settingEncoding()).build(this.setting, this.settingBaseDir);
            return this.isSettingTargetOnly() && Strings.isNotEmpty(this.setting) ? result.onlySettingTargets() : result;
        } catch (final IOException e) {
            throw new AssertionError(e);
        }
    }

    private boolean isSettingTargetOnly() {
        return Boolean.parseBoolean(this.settingTargetOnly);
    }

    public String getSetting() {
        return this.setting;
    }
}
