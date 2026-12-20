package yo.dbunitcli.application.command;

import org.apache.tools.ant.Project;
import org.apache.tools.ant.taskdefs.Copy;
import org.apache.tools.ant.taskdefs.Delete;
import org.apache.tools.ant.types.FileSet;
import org.junit.jupiter.api.*;
import yo.dbunitcli.common.Parameter;
import yo.dbunitcli.resource.FileResources;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.stream.Stream;

public class ParameterizeTest {

    private static final Project PROJECT = new Project();
    private static final Properties backup = new Properties();
    private static final String PARAMETER_DIR = "src/test/resources/yo/dbunitcli/application/workspace/option";
    private static final String RESOURCES_DIR = "src/test/resources/yo/dbunitcli/application";
    private static final String TEMP_DIR = "target/test-temp/parameterize";
    private static final String ENV_FILE = "src/test/resources/yo/dbunitcli/application/workspace/resources/env/test.properties";
    private static String baseDir;

    private static void copy(final String from, final String to) {
        final Copy copy = new Copy();
        copy.setProject(ParameterizeTest.PROJECT);
        final FileSet src = new FileSet();
        src.setDir(new File(from));
        copy.addFileset(src);
        copy.setTodir(new File(to));
        copy.execute();
    }

    private static void clean(final String target) {
        final Delete delete = new Delete();
        delete.setProject(ParameterizeTest.PROJECT);
        delete.setDir(new File(target));
        delete.execute();
    }

    @BeforeAll
    public static void setUp() throws UnsupportedEncodingException {
        ParameterizeTest.baseDir = URLDecoder.decode(Objects.requireNonNull(ParameterizeTest.class.getResource(".")).getPath(), StandardCharsets.UTF_8)
                .replace("target/test-classes", "src/test/resources")
                                             .replace("/command", "");
        ParameterizeTest.PROJECT.setName("parameterizeTest");
        ParameterizeTest.PROJECT.setBaseDir(new File("."));
        ParameterizeTest.PROJECT.setProperty("java.io.tmpdir", System.getProperty("java.io.tmpdir"));
        ParameterizeTest.backup.putAll(System.getProperties());
    }

    abstract static class TestCase {
        @AfterAll
        static void restore() {
            System.setProperties(backup);
        }

        @Test
        public void testDataDrivenExport() {
            Parameterize.main(new String[]{"@" + PARAMETER_DIR + "/parameterize/paramDataDrivenExport.txt"});
        }

        @Test
        public void testDataDrivenExecute() {
            Parameterize.main(new String[]{"@" + PARAMETER_DIR + "/parameterize/paramDataDrivenExecute.txt"});
        }

        @Test
        public void testSpaceContainsPathAsSrcParameter() {
            Parameterize.main(new String[]{"-param.src=" + baseDir + "src/format/csv/has space"
                    , "-param.srcType=file"
                    , "-cmd=convert"
                    , "-template=" + baseDir + "/workspace/option/parameterize/template/param/convertTemplate.txt"});
        }

        @Test
        public void testTemplateVarStartStopConflictWithRenderingDelimiter() {
            Parameterize.main(new String[]{"-param.src=" + baseDir + "src/format/csv/has space"
                    , "-cmd=convert"
                    , "-template=" + baseDir + "/workspace/option/parameterize/template/param/conflictDelimiterTemplate.txt"});
        }

        @Test
        public void testExecCommandNoneParameter() {
            Parameterize.main(new String[]{
                    "-cmd=$param.inputParam.cmdName$"
                    , "-cmdParam=$param.inputParam.templateName$"
                    , "-arg=-result=target/test-classes/yo/dbunitcli/application/command/param/csv2xlsx/result"
                    , "-P=cmdName=convert"
                    , "-PtemplateName=" + PARAMETER_DIR + "/convert/paramConvertCsvToXlsx.txt"
            });
            Parameterize.main(new String[]{
                    "-cmd=compare"
                    , "-template=" + PARAMETER_DIR + "/compare/paramCompareXlsAndXlsx.txt"
                    , "-arg=-setting=" + RESOURCES_DIR + "/workspace/resources/setting/csv2xlsx/setting_replacelineseparator.json"
                    , "-arg=-new.src=target/test-classes/yo/dbunitcli/application/command/param/csv2xlsx/result"
                    , "-arg=-result=target/test-classes/yo/dbunitcli/application/command/param/csv2xlsx/compare/result"
            });
        }

        @Test
        public void testExecCommandNoTemplate() throws Exception {
            Parameterize.main(new String[]{
                    "-cmd=generate"
                    , "-arg=-setting=" + RESOURCES_DIR + "/workspace/resources/setting/generate/with_metadata/settings.json"
                    , "-arg=-src=" + RESOURCES_DIR + "/src/command/generate/with_metadata/source/csv"
                    , "-A=-encoding=UTF-8"
                    , "-A-resultPath=target/test-classes/yo/dbunitcli/application/param/generate/result/settings.json"
                    , "-A-generateType=settings"
            });
            final String expect = Files.readString(new File(RESOURCES_DIR + "/expect/generate/settings/expect/txt", "settings.json").toPath(), StandardCharsets.UTF_8);
            final String actual = Files.readString(new File(this.getResult(), "settings.json").toPath(), StandardCharsets.UTF_8);
            Assertions.assertEquals(expect, actual);
        }

        @Test
        public void testCmdRun() {
            // antの出力先の相対パスは、build.xmlを探すのと同じデータセットの基準ディレクトリから解決される
            final String datasetBase = System.getProperty(FileResources.PROPERTY_DATASET_BASE
                    , System.getProperty(FileResources.PROPERTY_WORKSPACE, "."));
            final File result = new File(datasetBase, "target/test-classes/yo/dbunitcli/application/ant/copy/no-property.txt");
            ParameterizeTest.clean(result.getParent());
            Parameterize.main(new String[]{
                    "-param.srcType=none"
                    , "-cmd=run"
                    , "-cmdParam=" + PARAMETER_DIR + "/run/paramRunAntNoProperty.txt"});
            Assertions.assertTrue(result.exists());
        }

        /**
         * 外側は1回だけ実行し、内側のparameterizeがパラメータの行ごとにconvertを繰り返す
         */
        @Test
        public void testCmdParameterize() {
            ParameterizeTest.clean(this.paramResult("nested").getPath());
            Parameterize.main(new String[]{
                    "-param.srcType=none"
                    , "-cmd=parameterize"
                    , "-cmdParam=" + PARAMETER_DIR + "/parameterize/template/param/nestedParameterize.txt"});
            Assertions.assertEquals(List.of("a", "b"), this.listParamResult("nested"));
        }

        @Test
        public void testUnitRecord() {
            this.parameterize("unit/record", "unitRecord.txt", "/unit", "-unit=record");
            Assertions.assertEquals(List.of("a", "b", "c"), this.listParamResult("unit/record"));
        }

        @Test
        public void testUnitTable() {
            this.parameterize("unit/table", "unitTable.txt", "/unit", "-unit=table");
            Assertions.assertEquals(List.of("first_2", "second_1"), this.listParamResult("unit/table"));
        }

        @Test
        public void testUnitDataset() {
            this.parameterize("unit/dataset", "unitDataset.txt", "/unit", "-unit=dataset");
            Assertions.assertEquals(List.of("first_second"), this.listParamResult("unit/dataset"));
        }

        @Test
        public void testParamSettingOutputFilter() {
            this.parameterize("setting/outputFilter", "settingOutputFilter.txt", "/unit", "-unit=record"
                    , "-param.setting=" + RESOURCES_DIR + "/workspace/resources/setting/outputfilter/param_second.json");
            Assertions.assertEquals(List.of("c"), this.listParamResult("setting/outputFilter"));
        }

        @Test
        public void testNoParameterize() {
            this.parameterize("noParameterize", "noParameterize.txt", "/unit/first.csv", "-parameterize=false");
            Assertions.assertEquals(List.of("$param.name$"), this.listParamResult("noParameterize"));
        }

        @Test
        public void testTemplateEncoding() {
            this.parameterize("templateEncoding", "templateEncodingMs932.txt", "/unit/first.csv", "-template.encoding=MS932");
            Assertions.assertEquals(List.of("日本語_a", "日本語_b"), this.listParamResult("templateEncoding"));
        }

        @Test
        public void testTemplateGroup() {
            this.parameterize("templateGroup", "templateGroup.txt", "/unit/first.csv"
                    , "-template.templateGroup=" + RESOURCES_DIR + "/workspace/resources/template/parameterize/templateGroup.stg");
            Assertions.assertEquals(List.of("grouped_a", "grouped_b"), this.listParamResult("templateGroup"));
        }

        @Test
        public void testEnvReplace() throws Throwable {
            ParameterizeTest.clean(this.paramResult("env").getPath());
            this.withEnv(() -> Parameterize.main(new String[]{
                    "-param.src=${env.commandSrcDir}/parameterize/unit"
                    , "-param.srcType=${env.csv}"
                    , "-cmd=${env.convert}"
                    , "-template=${env.parameterizeTemplateDir}/envRecord.txt"
                    , "-unit=${env.record}"
                    , "-P=dir=${env.record}"}));
            Assertions.assertEquals(List.of("a", "b", "c"), this.listParamResult("env/record"));
        }

        @Test
        public void testEnvReplaceParamSrcTypeNone() throws Throwable {
            ParameterizeTest.clean(this.paramResult("env/none").getPath());
            this.withEnv(() -> Parameterize.main(new String[]{
                    "-param.srcType=${env.none}"
                    , "-cmd=${env.convert}"
                    , "-cmdParam=" + PARAMETER_DIR + "/convert/paramConvertCsvToXlsx.txt"
                    , "-arg=-result=target/test-classes/yo/dbunitcli/application/command/param/env/none"}));
            Assertions.assertTrue(this.paramResult("env/none").isDirectory());
        }

        /**
         * ${env.…}の置換元に、workspaceからの相対パスでテスト用のenvファイルを指定して実行する
         */
        private void withEnv(final org.junit.jupiter.api.function.Executable test) throws Throwable {
            System.setProperty(FileResources.PROPERTY_ENV, ENV_FILE);
            try {
                test.execute();
            } finally {
                System.clearProperty(FileResources.PROPERTY_ENV);
            }
        }

        /**
         * 出力先を空にしてから、src/command/parameterize配下のパラメータでconvertを繰り返す
         */
        private void parameterize(final String resultDir, final String template, final String paramSrc, final String... options) {
            ParameterizeTest.clean(this.paramResult(resultDir).getPath());
            Parameterize.main(Stream.concat(Stream.of(
                                                    "-param.src=" + RESOURCES_DIR + "/src/command/parameterize" + paramSrc
                                                    , "-param.srcType=csv"
                                                    , "-cmd=convert"
                                                    , "-template=" + PARAMETER_DIR + "/parameterize/template/param/" + template)
                                            , Arrays.stream(options))
                                    .toArray(String[]::new));
        }

        private List<String> listParamResult(final String resultDir) {
            return Arrays.stream(Objects.requireNonNull(this.paramResult(resultDir).list())).sorted().toList();
        }

        private File paramResult(final String resultDir) {
            return new File(this.getResultBase(), "target/test-classes/yo/dbunitcli/application/command/param/" + resultDir);
        }

        /**
         * -resultの相対パスの基準ディレクトリ
         */
        protected String getResultBase() {
            return ".";
        }

        protected String getResult() {
            return "target/test-classes/yo/dbunitcli/application/param/generate/result";
        }
    }

    @Nested
    class NoSystemPropertyTest extends ParameterizeTest.TestCase {
    }

    @Nested
    class AllSystemPropertyTest extends ParameterizeTest.TestCase {

        private static final String TOP_DIR = TEMP_DIR + "/all/";

        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ParameterizeTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TOP_DIR + "base");
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TOP_DIR + "result");
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TOP_DIR + "dataset");
            System.setProperties(newProperty);
            ParameterizeTest.clean(TEMP_DIR + "/all");
            ParameterizeTest.copy(RESOURCES_DIR + "/workspace", TOP_DIR + "base/" + RESOURCES_DIR + "/workspace");
            ParameterizeTest.copy(RESOURCES_DIR + "/src", TOP_DIR + "dataset/" + RESOURCES_DIR + "/src");
        }

        @Override
        protected String getResult() {
            return super.getResult().replace("/target/", "/" + TOP_DIR + "result/target/");
        }

        @Override
        protected String getResultBase() {
            return TOP_DIR + "result";
        }
    }

    @Nested
    class ChangeWorkSpaceTest extends ParameterizeTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ParameterizeTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TEMP_DIR + "/base");
            System.setProperties(newProperty);
            ParameterizeTest.clean(TEMP_DIR + "/base");
            ParameterizeTest.copy(RESOURCES_DIR, TEMP_DIR + "/base/" + RESOURCES_DIR);
        }

        @Override
        protected String getResult() {
            return super.getResult().replace("/target/", "/" + TEMP_DIR + "/base/target/");
        }

        @Override
        protected String getResultBase() {
            return TEMP_DIR + "/base";
        }
    }

    @Nested
    class ChangeResultBaseTest extends ParameterizeTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ParameterizeTest.backup);
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TEMP_DIR + "/result");
            System.setProperties(newProperty);
            ParameterizeTest.clean(TEMP_DIR + "/result");
        }

        @Test
        public void testResultDirIsResultBase() {
            Assertions.assertEquals(new File(TEMP_DIR + "/result").getAbsolutePath()
                    , new Parameterize().resultDir("test", new String[]{"-cmd=convert"}, Parameter.none()));
        }

        @Override
        protected String getResult() {
            return super.getResult().replace("/target/", "/" + TEMP_DIR + "/result/target/");
        }

        @Override
        protected String getResultBase() {
            return TEMP_DIR + "/result";
        }
    }

    @Nested
    class ChangeDataSetBaseTest extends ParameterizeTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ParameterizeTest.backup);
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TEMP_DIR + "/dataset");
            System.setProperties(newProperty);
            ParameterizeTest.clean(TEMP_DIR + "/dataset");
            ParameterizeTest.copy(RESOURCES_DIR + "/src", TEMP_DIR + "/dataset/" + RESOURCES_DIR + "/src");
        }

    }
}