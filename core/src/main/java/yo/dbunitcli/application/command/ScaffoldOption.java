package yo.dbunitcli.application.command;

import org.dbunit.dataset.Column;
import org.dbunit.dataset.ITable;
import yo.dbunitcli.Strings;
import yo.dbunitcli.application.ArgumentMapper;
import yo.dbunitcli.application.CommandLineOption;
import yo.dbunitcli.application.CommandParameters;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.command.generate.DescriptorOption;
import yo.dbunitcli.application.ParameterUnit;
import yo.dbunitcli.application.option.DataSetConverterOption;
import yo.dbunitcli.application.option.DataSetLoadOption;
import yo.dbunitcli.common.Parameter;
import yo.dbunitcli.dataset.ComparableDataSetProducer;
import yo.dbunitcli.dataset.DataSetConverterParam;
import yo.dbunitcli.dataset.DataSourceType;
import yo.dbunitcli.dataset.IDataSetConverter;
import yo.dbunitcli.dataset.ResultType;
import yo.dbunitcli.dataset.converter.DataSetConverterLoader;
import yo.dbunitcli.dataset.producer.ComparableDataSetLoader;
import yo.dbunitcli.dataset.producer.ComparableFixedColumnDefMetaDataProducer;
import yo.dbunitcli.resource.FileResources;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record ScaffoldOption(
        Parameter parameter
        , String resultDir
        , String target
        , String unitSettingName
        , String templateName
        , String parameterName
        , String commandType
        , String[] commandInput
        , DataSetLoadOption dataset
        , ResultType datasetType
        , String datasetEncoding
        , String fixedLength
        , String defaultLength
        , String align
) implements CommandLineOption<ScaffoldDto>, DescriptorOption {

    private static final String COMMAND_INPUT_PREFIX = "-commandInput.";
    private static final String DATASET_SRC_DIR = "src";
    private static final Filter<ResultType> DATASET_TYPE_FILTER = Filter.exclude(ResultType.format);
    private static final List<String> DATASET_TYPES = Arrays.stream(ResultType.values())
                                                            .filter(DATASET_TYPE_FILTER)
                                                            .map(Enum::name)
                                                            .toList();
    private static final List<String> SCAFFOLD_TARGETS = Arrays.stream(ScaffoldTarget.values())
                                                               .map(Enum::name)
                                                               .toList();

    /** 雛型を出力できるtarget名（ScaffoldTargetの定数。parameterは含まない） */
    public static List<String> scaffoldTargets() {
        return SCAFFOLD_TARGETS;
    }

    public ScaffoldOption(final String resultFile, final ScaffoldDto dto, final Parameter param) {
        this(param
                , Strings.isNotEmpty(dto.getResultDir()) ? dto.getResultDir() : resultFile
                , Strings.isNotEmpty(dto.getTarget()) ? dto.getTarget() : ""
                , Strings.isNotEmpty(dto.getUnitSettingName()) ? dto.getUnitSettingName() : ""
                , Strings.isNotEmpty(dto.getTemplateName()) ? dto.getTemplateName() : ""
                , Strings.isNotEmpty(dto.getParameterName()) ? dto.getParameterName() : ""
                , Strings.isNotEmpty(dto.getCommandType()) ? dto.getCommandType() : ""
                , dto.getCommandInput()
                , new DataSetLoadOption("dataset", dto.getDatasetDto(), true)
                , dto.getDatasetType() != null ? dto.getDatasetType() : ResultType.csv
                , dto.getDatasetEncoding()
                , Strings.isNotEmpty(dto.getFixedLength()) ? dto.getFixedLength() : ""
                , dto.getDefaultLength()
                , dto.getAlign()
        );
    }

    @Override
    public String datasetEncoding() {
        return Strings.orDefault(this.datasetEncoding, DataSetConverterOption.DEFAULT_OUTPUT_ENCODING);
    }

    public static ScaffoldDto toDto(final String[] args) {
        final ScaffoldDto dto = new ScaffoldDto();
        new ArgumentMapper("", CommandLineOption.ARGUMENT_FUNCTION, CommandLineOption.ARGUMENT_FILTER)
                .populate(args, dto);
        dto.setCommandInput(Arrays.stream(args)
                                  .filter(it -> it.startsWith(COMMAND_INPUT_PREFIX))
                                  .map(it -> "-" + it.substring(COMMAND_INPUT_PREFIX.length()))
                                  .toArray(String[]::new));
        final String[] datasetArgs = Arrays.stream(args)
                                              .filter(it -> it.startsWith("-dataset."))
                                              .toArray(String[]::new);
        new ArgumentMapper("dataset").populate(datasetArgs, dto.getDatasetDto());
        return dto;
    }

    public void execute() throws IOException {
        final File baseDir = FileResources.resultDir(this.resultDir);
        final ScaffoldTarget scaffoldTarget = ScaffoldTarget.fromString(this.target);
        if (scaffoldTarget != null) {
            this.executeTarget(scaffoldTarget, baseDir);
        }
        if ("parameter".equals(this.target) && Strings.isNotEmpty(this.commandType)) {
            final File paramDir = new File(baseDir, "option");
            if (paramDir.mkdirs() || paramDir.isDirectory()) {
                final String[] shrunkArgs = new CommandParameters(Type.valueOf(this.commandType), this.commandInput)
                        .shrink().args();
                Files.write(new File(paramDir, this.commandType + ".param").toPath(),
                            Arrays.asList(shrunkArgs), StandardCharsets.UTF_8);
            }
        }
    }

    // 4target共通フロー: unitSetting/template/dataset/parameterの各雛型を、対応オプションが
    // 明示指定された時のみ独立に出力する（dataset雛型のみ-dataset.src/-dataset.srcTypeの指定が条件）
    private void executeTarget(final ScaffoldTarget scaffoldTarget, final File baseDir) throws IOException {
        if (Strings.isNotEmpty(this.unitSettingName)) {
            final File settingDir = new File(baseDir, FileResources.OPTION_GENERATE_SETTING_PATH);
            if (settingDir.mkdirs() || settingDir.isDirectory()) {
                this.copyClasspathResource(scaffoldTarget.sampleUnitSettingPath(),
                                           new File(settingDir, this.unitSettingName + ".json"));
            }
        }
        if (Strings.isNotEmpty(this.templateName)) {
            final File templateDir = new File(baseDir, FileResources.RESOURCES_TEMPLATE_PATH);
            if (templateDir.mkdirs() || templateDir.isDirectory()) {
                this.copyClasspathResource(scaffoldTarget.stgPath(), new File(templateDir, this.templateName + ".stg"));
                this.copyClasspathResource(scaffoldTarget.templatePath(), new File(templateDir, this.templateName + ".txt"));
            }
        }
        if (this.hasDataset()) {
            this.writeDescriptorSrcFiles(new File(baseDir, DATASET_SRC_DIR), scaffoldTarget);
        }
        if (Strings.isNotEmpty(this.parameterName)) {
            final File paramDir = new File(baseDir, "option");
            if (paramDir.mkdirs() || paramDir.isDirectory()) {
                this.writeParamFile(paramDir, scaffoldTarget);
            }
        }
    }

    public File getResultDir() {
        return FileResources.resultDir(this.resultDir);
    }

    /**
     * -targetは未指定なら何もしない。dataset（-datasetType・-datasetEncodingを含む）は-dataset.src/-dataset.srcTypeを指定したときだけ使う
     */
    @Override
    public List<Violation> validate() {
        return Option.concat(this.hasDataset() ? Option.concat(this.dataset.validate()
                        , this.validateOneOf("-datasetType", this.datasetType.name(), DATASET_TYPES)
                        , this.validateEncoding("-datasetEncoding", this.datasetEncoding)) : List.of()
                , this.validateOneOf("-commandType", this.commandType, Type.values())
                , ScaffoldTarget.fixedColumnDef.name().equals(this.target)
                        ? this.validateFixedColumnDef(this.fixedLength, this.defaultLength, this.align)
                        : List.of());
    }

    @Override
    public ScaffoldDto toDto() {
        return ScaffoldOption.toDto(this.toArgs(true));
    }

    @Override
    public ParametersBuilder toParametersBuilder() {
        final ParametersBuilder result = new ParametersBuilder();
        result.putDir("-result", this.resultDir, BaseDir.RESULT)
              .put("-target", this.target, new Attribute(ParamType.ENUM, ScaffoldOption.targetSelectOption(), true));
        result.put("-unitSetting", this.unitSettingName)
              .put("-template", this.templateName)
              .put("-parameter", this.parameterName);
        result.put("-commandType", this.commandType);
        if (ScaffoldTarget.fixedColumnDef.name().equals(this.target)) {
            result.put("-fixedLength", this.fixedLength)
                  .putWithDefault("-defaultLength", this.defaultLength
                                  , ComparableFixedColumnDefMetaDataProducer.DEFAULT_LENGTH)
                  .putWithDefault("-align", this.align, ComparableFixedColumnDefMetaDataProducer.DEFAULT_ALIGN);
        }
        Arrays.stream(this.commandInput)
              .filter(arg -> arg.startsWith("-"))
              .forEach(arg -> {
                  final int eqIdx = arg.indexOf('=');
                  final String key = COMMAND_INPUT_PREFIX + arg.substring(1, eqIdx > 0 ? eqIdx : arg.length());
                  result.put(key, eqIdx > 0 ? arg.substring(eqIdx + 1) : "true");
              });
        result.put("-datasetType", this.datasetType, ResultType.class, DATASET_TYPE_FILTER, false);
        result.putWithDefault("-datasetEncoding", this.datasetEncoding, DataSetConverterOption.DEFAULT_OUTPUT_ENCODING);
        if (this.dataset != null) {
            result.addComponent("dataset", this.datasetParameters());
        }
        return result;
    }

    // 行は読まずtargetごとの記述子行を合成するため、-dataset.loadData・-dataset.loadMetaDataは扱わない
    private Parameters datasetParameters() {
        return this.dataset.toParametersBuilderWithoutLoadData().build();
    }

    private static ArrayList<String> targetSelectOption() {
        return Stream.concat(SCAFFOLD_TARGETS.stream(), Stream.of("parameter"))
                     .collect(Collectors.toCollection(ArrayList::new));
    }

    private boolean hasDataset() {
        return this.dataset != null
                && this.dataset.srcType() != null
                && this.dataset.srcType() != DataSourceType.none
                && Strings.isNotEmpty(this.dataset.src());
    }

    private boolean isHeaderlessDataset() {
        return this.datasetType == ResultType.fixed;
    }

    private boolean usesDatasetEncoding() {
        return this.datasetType == ResultType.csv || this.datasetType == ResultType.fixed;
    }

    private void writeDescriptorSrcFiles(final File srcDir, final ScaffoldTarget scaffoldTarget) throws IOException {
        try (final ComparableDataSetProducer descriptor = this.descriptorProducer(scaffoldTarget)) {
            this.writeConverted(srcDir, Arrays.asList(descriptor.loadDataSet().getTables()));
        }
    }

    private void writeConverted(final File srcDir, final Iterable<? extends ITable> tables) throws IOException {
        if (!srcDir.mkdirs() && !srcDir.isDirectory()) {
            return;
        }
        try (final IDataSetConverter converter = this.createSrcConverter(srcDir)) {
            converter.startDataSet();
            for (final ITable table : tables) {
                converter.convert(table);
            }
            converter.endDataSet();
        }
    }

    private ComparableDataSetProducer descriptorProducer(final ScaffoldTarget scaffoldTarget) {
        return new ComparableDataSetLoader(this.parameter).getComparableDataSetProducer(this.dataset.getParam()
                .setLoadData(false)
                .setDescriptor(scaffoldTarget.descriptor(this))
                .build());
    }

    private IDataSetConverter createSrcConverter(final File srcDir) {
        final DataSetConverterParam converterParam = DataSetConverterParam.builder()
                .setResultType(this.datasetType)
                .setResultDir(srcDir)
                .setExportEmptyTable(true)
                .setSkipHeader(!this.isHeaderlessDataset())
                .setOutputEncoding(this.datasetEncoding())
                .build();
        return new DataSetConverterLoader().get(converterParam);
    }

    private void writeParamFile(final File paramDir, final ScaffoldTarget scaffoldTarget) throws IOException {
        final ParametersBuilder builder = new ParametersBuilder();
        if (Strings.isNotEmpty(this.templateName)) {
            this.putTxtDrivenParams(builder, scaffoldTarget, true);
        } else {
            // 組み込みgenerateTypeはloadData()=falseで元ソースのメタデータから記述子行を合成するため、
            // -settingを書くと変換ルールが合成前の元ソース列に対して評価されてしまう（unitSettingのみ有効）
            builder.put("-generateType", scaffoldTarget.generateType().name(), false);
            scaffoldTarget.putBuiltinExtraParams(this, builder);
            this.putUnitSettingParam(builder);
            builder.putDir("-result", this.resultDir, BaseDir.RESULT);
            if (this.hasDataset()) {
                this.addOriginalDatasetSrcParams(builder);
            }
        }
        Files.write(new File(paramDir, this.parameterName + ".param").toPath(),
                    builder.build().toList(false), StandardCharsets.UTF_8);
    }

    /**
     * カスタムテンプレート（generateType=txt）駆動のgenerateパラメータ（-resultを除く）。
     * -targetが4target以外、または-template未指定の場合は組み立てられない
     */
    public Parameters txtDrivenGenerateParams() {
        final ScaffoldTarget scaffoldTarget = ScaffoldTarget.fromString(this.target);
        if (scaffoldTarget == null || Strings.isEmpty(this.templateName)) {
            throw new AssertionError("txt driven generate params require -target="
                                             + String.join(", ", SCAFFOLD_TARGETS) + " and -template",
                                     new IllegalStateException(
                                             "target=" + this.target + ", template=" + this.templateName));
        }
        final ParametersBuilder builder = new ParametersBuilder();
        this.putTxtDrivenParams(builder, scaffoldTarget, false);
        return builder.build();
    }

    // カスタムテンプレートはgenerateType=txt＋unitSettingで駆動し、組み込みテンプレートが
    // 読むのと同じrows/tableName/subTable.PK属性を再現する（入力はscaffoldが書き出した記述子dataset）。
    // withResult=trueは.param書き出し用（既存.paramの出力順を維持して-resultを挿入する）
    private void putTxtDrivenParams(final ParametersBuilder builder, final ScaffoldTarget scaffoldTarget,
                                    final boolean withResult) {
        this.putTemplateGenerationParams(builder, this.templateName);
        builder.put("-resultPath", scaffoldTarget.customTemplateResultPath());
        this.putUnitSettingParam(builder);
        if (withResult) {
            builder.putDir("-result", this.resultDir, BaseDir.RESULT);
        }
        if (this.hasDataset()) {
            this.addDatasetSrcParams(builder);
            if (this.isHeaderlessDataset()) {
                builder.put("-headerName", ScaffoldOption.headerNames(scaffoldTarget.datasetSchema()));
            }
        }
    }

    private void putUnitSettingParam(final ParametersBuilder builder) {
        if (Strings.isNotEmpty(this.unitSettingName)) {
            builder.put("-unitSetting", FileResources.OPTION_GENERATE_SETTING_PATH + "/" + this.unitSettingName + ".json");
        }
    }

    // 組み込みgenerateTypeで駆動する.paramは、scaffoldが書き出した記述子datasetではなく
    // 元の-dataset.*をsrc.*として再現する（組み込み型は元ソースから記述子行を合成するため）。
    // .paramは別workspaceでも実行されるため-src.srcは絶対パスへ解決して書き出す
    private void addOriginalDatasetSrcParams(final ParametersBuilder builder) {
        this.datasetParameters().toList(false).forEach(line -> {
            final int eqIdx = line.indexOf('=');
            builder.put(line.substring(0, eqIdx).replaceFirst("^-dataset\\.", "-src."), line.substring(eqIdx + 1));
        });
        builder.put("-src.src",
                    FileResources.searchDatasetBase(this.dataset.src()).getAbsolutePath().replace('\\', '/'));
    }

    private void putTemplateGenerationParams(final ParametersBuilder builder, final String templateFileName) {
        builder.put("-generateType", GenerateType.txt.name(), false);
        builder.put("-unit", ParameterUnit.table.name(), false);
        builder.put("-template", "resources/template/" + templateFileName + ".txt");
        builder.put("-template.templateGroup", "resources/template/" + templateFileName + ".stg");
    }

    private void addDatasetSrcParams(final ParametersBuilder builder) {
        builder.put("-src.src", DATASET_SRC_DIR);
        builder.put("-src.srcType", this.datasetType.toDataSourceType().name());
        if (this.usesDatasetEncoding()) {
            builder.put("-src.encoding", this.datasetEncoding());
        }
    }

    private void copyClasspathResource(final String resource, final File dest) throws IOException {
        try (final InputStream is = ScaffoldOption.class.getClassLoader().getResourceAsStream(resource)) {
            Files.copy(is, dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String headerNames(final Column[] columns) {
        return Arrays.stream(columns)
                .map(Column::getColumnName)
                .collect(Collectors.joining(","));
    }
}
