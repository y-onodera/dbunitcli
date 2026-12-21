package yo.dbunitcli.application.command.generate;

import org.stringtemplate.v4.ST;
import org.stringtemplate.v4.STGroup;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.ParameterUnit;
import yo.dbunitcli.dataset.DescriptorProducerFactory;
import yo.dbunitcli.resource.FileResources;
import yo.dbunitcli.resource.st4.TemplateRender;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * generateTypeごとの具体的な生成ロジック。GenerateType（commandパッケージ）の各定数が
 * 実装を1つ保持し、全メソッドを委譲する。default実装は汎用テキスト生成（txt）の振る舞い。
 * <p>
 * 設計4軸との対応: データロード=loadData()/useJdbcMetaData()、テンプレート差し替え可否=isFixedTemplate()、
 * unit=fixedUnit()、出力ファイル形状=resultPathTemplate()
 */
public interface GenerateStrategy {

    /** 組み込みテンプレートの.stg（classpath）。なければnull */
    default String stgPath() {
        return null;
    }

    /** 組み込みテンプレートの本体（classpath）。なければnull */
    default String templatePath() {
        return null;
    }

    /** 組み込みのstgはclasspathのUTF-8のファイル */
    default STGroup stGroup() {
        final String stgPath = this.stgPath();
        return stgPath != null
                ? new TemplateRender.Builder()
                        .setTemplateParameterAttribute(null)
                        .setEncoding(StandardCharsets.UTF_8.name())
                        .build()
                        .createSTGroup(stgPath)
                : null;
    }

    default String templateString(final GenerateContext option) {
        final String templatePath = this.templatePath();
        return templatePath != null ? FileResources.readClasspathResource(templatePath) : null;
    }

    /** unitSetting未指定時に使う組み込み設定（classpath）。なければnull */
    default String defaultSettingsPath() {
        return null;
    }

    default boolean isExcel() {
        return false;
    }

    default boolean isText() {
        return true;
    }

    /** 組み込みテンプレート専用（-template差し替え不可）か。fixedUnit()を持つ型がそう */
    default boolean isFixedTemplate() {
        return this.fixedUnit() != null;
    }

    /** 固定成果物型で強制するunit。-unitを選べる型はnull */
    default ParameterUnit fixedUnit() {
        return null;
    }

    default boolean loadData() {
        return true;
    }

    /** srcを読むか。falseならsrcの指定を使わず、srcなしで1回だけ出力する */
    default boolean usesSource(final XlsxTemplateType templateType) {
        return true;
    }

    default boolean useJdbcMetaData() {
        return false;
    }

    /** loadData()=falseの型が、行の代わりに読み込む記述子行の作り方。記述子行を使わなければnull */
    default DescriptorProducerFactory descriptor(final GenerateContext option) {
        return null;
    }

    default String resultPathTemplate(final GenerateContext option) {
        return option.resultPath();
    }

    /** generateType固有オプションの検証（GenerateOption.validate()が共通の検証に加えて呼ぶ） */
    default List<Option.Violation> validateOption(final GenerateContext option) {
        return List.of();
    }

    /** generateType固有オプションをパラメータに出す（GenerateOption.toParametersBuilder()が呼ぶ。出す項目と順序がフォームの表示になる） */
    default void putOptionParameters(final GenerateContext option, final Option.ParametersBuilder builder) {
    }

    /** -template.*のうちgenerateType固有の項目をパラメータに出す（isFixedTemplate()=falseの型でのみ呼ばれる） */
    default void putTemplateOptionParameters(final GenerateContext option, final Option.ParametersBuilder builder) {
    }

    /**
     * テンプレートの読込・コンパイルを1回だけ行い、出力処理を返す。戻り値は複数スレッドから同時に呼ばれうる
     */
    default GenerateWriter writer(final GenerateContext option) throws IOException {
        final TemplateRender render = option.templateOption().getTemplateRender();
        final ST template;
        try {
            template = render.compile(this.stGroup(), this.templateString(option));
        } catch (final TemplateRender.TemplateSyntaxException ex) {
            throw this.isFixedTemplate() ? ex : ex.in(option.getTemplatePath());
        }
        final String outputEncoding = option.outputEncoding();
        return (resultFile, param) -> render.write(template, param, resultFile, outputEncoding);
    }
}
