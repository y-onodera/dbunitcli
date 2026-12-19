package yo.dbunitcli.resource;

import yo.dbunitcli.Strings;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public record FileResources() {

    public static final String PROPERTY_WORKSPACE = "yo.dbunit.cli.workspace";
    public static final String PROPERTY_DATASET_BASE = "yo.dbunit.cli.dataset.base";
    public static final String PROPERTY_RESULT_BASE = "yo.dbunit.cli.result.base";
    public static final String PROPERTY_ENV = "yo.dbunit.cli.env";
    public static final String DEFAULT_ENV_PATH = "env.properties";
    public static final String RESOURCES_SETTING_PATH = "resources/setting";
    public static final String RESOURCES_TEMPLATE_PATH = "resources/template";
    public static final String RESOURCES_JDBC_PATH = "resources/jdbc";
    public static final String RESOURCES_XLSX_SCHEMA_PATH = "resources/xlsx-schema";
    public static final String RESOURCES_FIXED_COLUMN_DEF_PATH = "resources/fixed-column-def";
    public static final String RESOURCES_SQL_PATH = "resources/sql";
    public static final String RESOURCES_TABLE_PATH = "resources/table";
    public static final String RESOURCES_CSVQ_PATH = "resources/csvq";
    public static final String OPTION_PARAMETERIZE_TEMPLATE_PATH = "option/parameterize/template";
    public static final String OPTION_COMPARE_SETTING_PATH = "option/compare/setting";
    public static final String OPTION_GENERATE_SETTING_PATH = "option/generate/setting";

    private static final String[] PATH_ENVIRONMENT_VARIABLES = {"USERPROFILE", "HOME"};

    private static final ScopedValue<Context> CONTEXT = ScopedValue.newInstance();

    /**
     * コマンド実行中に参照するディレクトリ類。実行開始時点のシステムプロパティから作り、実行中は変わらない
     */
    public record Context(File baseDir, File datasetDir, File resultDir, File envFile) {

        public static Context fromSystemProperties() {
            final File baseDir = Optional.ofNullable(System.getProperty(PROPERTY_WORKSPACE))
                    .filter(it -> !it.isEmpty())
                    .map(FileResources::expandEnvironmentVariables)
                    .map(File::new)
                    .orElse(new File("."));
            final File datasetDir = Optional.ofNullable(System.getProperty(PROPERTY_DATASET_BASE))
                    .filter(it -> !it.isEmpty())
                    .map(FileResources::expandEnvironmentVariables)
                    .map(File::new)
                    .orElse(baseDir);
            final File resultDir = Optional.ofNullable(System.getProperty(PROPERTY_RESULT_BASE))
                    .filter(it -> !it.isEmpty())
                    .map(FileResources::expandEnvironmentVariables)
                    .map(File::new)
                    .orElse(baseDir);
            final String envPath = Optional.ofNullable(System.getProperty(PROPERTY_ENV))
                    .filter(it -> !it.isEmpty())
                    .map(FileResources::expandEnvironmentVariables)
                    .orElse(DEFAULT_ENV_PATH);
            final File envFile = new File(envPath).isAbsolute() ? new File(envPath) : new File(baseDir, envPath);
            return new Context(baseDir, datasetDir, resultDir, envFile);
        }
    }

    /**
     * 実行開始時点のContextを固定してactionを実行する。既にContext内で実行中なら（parameterizeから呼ばれたコマンド等）そのContextを引き継ぐ
     */
    public static void runInContext(final Runnable action) {
        if (CONTEXT.isBound()) {
            action.run();
        } else {
            ScopedValue.where(CONTEXT, Context.fromSystemProperties()).run(action);
        }
    }

    /**
     * 呼び出し元スレッドのContextを、別スレッドで実行されるactionへ引き継ぐ
     */
    public static Runnable propagateContext(final Runnable action) {
        final Context context = FileResources.context();
        return () -> ScopedValue.where(CONTEXT, context).run(action);
    }

    /**
     * Context内で実行中ならそのContext、そうでなければ現在のシステムプロパティから作ったContext
     */
    public static Context context() {
        return CONTEXT.isBound() ? CONTEXT.get() : Context.fromSystemProperties();
    }

    public static String readClasspathResource(final String aURL) {
        return FileResources.readClasspathResource(aURL, StandardCharsets.UTF_8);
    }

    public static String readClasspathResource(final String aURL, final Charset aCharset) {
        try (final InputStream inputStream = FileResources.class.getClassLoader().getResourceAsStream(aURL);
             final BufferedReader reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(inputStream), aCharset))) {
            return reader.lines().collect(Collectors.joining(System.lineSeparator()));
        } catch (final IOException e) {
            throw new AssertionError(e);
        }
    }

    public static String read(final File aFile, final String aEncoding) {
        try {
            return java.nio.file.Files.readString(aFile.toPath(), Charset.forName(aEncoding));
        } catch (final IOException e) {
            throw new AssertionError(e);
        }
    }

    public static File searchWorkspace(final String path) {
        return FileResources.searchInOrder(path, baseDir().toPath().normalize().toString(), File::new);
    }

    public static File searchDatasetBase(final String path) {
        return FileResources.searchInOrder(path, datasetDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    public static File searchSetting(final String settingPath) {
        return FileResources.searchInOrder(settingPath, settingDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    /**
     * compareの-new.setting・-old.settingは-settingから値を引き継ぐため、compareの設定ディレクトリも探す
     */
    public static File searchCompareDatasetSetting(final String settingPath) {
        return FileResources.searchInOrder(settingPath, settingDir().toPath().normalize().toString()
                , FileResources::searchCompareSetting);
    }

    public static File searchCompareSetting(final String settingPath) {
        return FileResources.searchInOrder(settingPath, compareSettingDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    public static File searchGenerateSetting(final String settingPath) {
        return FileResources.searchInOrder(settingPath, generateSettingDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    // 設定ファイルのimport先は、絶対パス→取り込み元の設定ファイルのディレクトリ→カレントディレクトリの順に探す
    public static File searchImportSetting(final String importPath, final File importer) {
        return FileResources.searchInOrder(importPath, importer.getParent(), File::new);
    }

    public static File searchTemplate(final String templatePath) {
        if (Strings.isEmpty(templatePath)) {
            return null;
        }
        return FileResources.searchInOrder(templatePath, templateFileDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    public static File searchParameterizeTemplate(final String templatePath) {
        if (Strings.isEmpty(templatePath)) {
            return null;
        }
        return FileResources.searchInOrder(templatePath, parameterizeTemplateDir().toPath().normalize().toString(), FileResources::searchTemplate);
    }

    public static File searchJdbc(final String jdbcPath) {
        return FileResources.searchInOrder(jdbcPath, jdbcPropDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    public static File searchXlsxSchema(final String xlsxSchemaPath) {
        if (Strings.isEmpty(xlsxSchemaPath)) {
            return null;
        }
        return FileResources.searchInOrder(xlsxSchemaPath, xlsxSchemaDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    // datasetディレクトリに置いたsrcも解決できるようにする
    public static File searchSql(final String path) {
        return FileResources.searchInOrder(path, sqlDir().toPath().normalize().toString(), FileResources::searchDatasetBase);
    }

    public static File searchTable(final String path) {
        return FileResources.searchInOrder(path, tableDir().toPath().normalize().toString(), FileResources::searchDatasetBase);
    }

    public static File searchCsvq(final String path) {
        return FileResources.searchInOrder(path, csvqDir().toPath().normalize().toString(), FileResources::searchDatasetBase);
    }

    public static File fixedColumnDefDir() {
        return new File(baseDir(), RESOURCES_FIXED_COLUMN_DEF_PATH);
    }

    public static File searchFixedColumnDef(final String path) {
        if (Strings.isEmpty(path)) {
            return null;
        }
        return FileResources.searchInOrder(path, fixedColumnDefDir().toPath().normalize().toString(), FileResources::searchWorkspace);
    }

    public static String expandEnvironmentVariables(final String path) {
        if (Strings.isEmpty(path)) {
            return path;
        }
        String expandedPath = path;
        for (final String varName : PATH_ENVIRONMENT_VARIABLES) {
            final String placeholder = "%" + varName + "%";
            if (expandedPath.contains(placeholder)) {
                final String value = System.getenv(varName);
                if (Strings.isNotEmpty(value)) {
                    expandedPath = expandedPath.replace(placeholder, value);
                }
            }
        }
        return expandedPath;
    }

    /**
     * expandEnvironmentVariablesで戻せるよう、環境変数の値で始まる絶対パスの先頭を%変数名%にする
     */
    public static String abbreviateEnvironmentVariables(final String path) {
        return abbreviateEnvironmentVariables(path, System.getenv());
    }

    static String abbreviateEnvironmentVariables(final String path, final Map<String, String> env) {
        if (Strings.isEmpty(path)) {
            return path;
        }
        final String target = path.replace('\\', '/');
        String matchedVar = null;
        String matchedValue = "";
        for (final String varName : PATH_ENVIRONMENT_VARIABLES) {
            final String value = trimTrailingSeparator(Optional.ofNullable(env.get(varName)).orElse("").replace('\\', '/'));
            // ルートだけの値はどのパスにも一致してしまうため対象外
            if (value.isEmpty() || value.length() <= matchedValue.length() || value.endsWith(":")) {
                continue;
            }
            // Windowsのパスは大文字小文字を区別しないため合わせる。ディレクトリ名の途中では切らない
            if (target.regionMatches(true, 0, value, 0, value.length())
                    && (target.length() == value.length() || target.charAt(value.length()) == '/')) {
                matchedVar = varName;
                matchedValue = value;
            }
        }
        if (matchedVar == null) {
            return path;
        }
        return "%" + matchedVar + "%" + target.substring(matchedValue.length());
    }

    private static String trimTrailingSeparator(final String path) {
        String result = path;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static File searchInOrder(final String path, final String parent, final Function<String, File> next) {
        final String expandedPath = expandEnvironmentVariables(path);
        if (new File(expandedPath).isAbsolute()) {
            return new File(expandedPath);
        }
        if (Strings.isNotEmpty(parent)) {
            final File candidate = new File(parent, expandedPath);
            if (candidate.exists()) {
                return candidate;
            }
        }
        return next.apply(expandedPath);
    }

    public static File resultDir(final String path) {
        if (Strings.isEmpty(path)) {
            return FileResources.resultDir();
        }
        final String expandedPath = expandEnvironmentVariables(path);
        if (new File(expandedPath).isAbsolute()) {
            return new File(expandedPath);
        }
        return new File(FileResources.resultDir(), expandedPath);
    }

    public static File resultDir() {
        return FileResources.context().resultDir();
    }

    public static File datasetDir() {
        return FileResources.context().datasetDir();
    }

    public static File baseDir() {
        return FileResources.context().baseDir();
    }

    public static File envFile() {
        return FileResources.context().envFile();
    }

    public static File settingDir() {
        return new File(baseDir(), RESOURCES_SETTING_PATH);
    }

    public static File templateFileDir() {
        return new File(baseDir(), RESOURCES_TEMPLATE_PATH);
    }

    public static File jdbcPropDir() {
        return new File(baseDir(), RESOURCES_JDBC_PATH);
    }

    public static File xlsxSchemaDir() {
        return new File(baseDir(), RESOURCES_XLSX_SCHEMA_PATH);
    }

    public static File sqlDir() {
        return new File(baseDir(), RESOURCES_SQL_PATH);
    }

    public static File tableDir() {
        return new File(baseDir(), RESOURCES_TABLE_PATH);
    }

    public static File csvqDir() {
        return new File(baseDir(), RESOURCES_CSVQ_PATH);
    }

    public static File parameterizeTemplateDir() {
        return new File(baseDir(), OPTION_PARAMETERIZE_TEMPLATE_PATH);
    }

    public static File compareSettingDir() {
        return new File(baseDir(), OPTION_COMPARE_SETTING_PATH);
    }

    public static File generateSettingDir() {
        return new File(baseDir(), OPTION_GENERATE_SETTING_PATH);
    }

}
