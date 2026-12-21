package yo.dbunitcli.application.command;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.ConditionalFormatting;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.SheetConditionalFormatting;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.taskdefs.Copy;
import org.apache.tools.ant.taskdefs.Delete;
import org.apache.tools.ant.types.FileSet;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import yo.dbunitcli.application.json.FromJsonXlsxSchemaBuilder;
import yo.dbunitcli.resource.FileResources;
import yo.dbunitcli.resource.poi.XlsxSchema;

import java.io.File;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class GenerateTest {
    private static final Project PROJECT = new Project();
    private static final Properties backup = new Properties();
    private static final String RESOURCES_DIR = "src/test/resources/yo/dbunitcli/application";
    private static final String PARAMETER_DIR = "src/test/resources/yo/dbunitcli/application/workspace/option";
    private static final String TEMP_DIR = "target/test-temp/generate";
    private static final String ENV_FILE = "src/test/resources/yo/dbunitcli/application/workspace/resources/env/test.properties";
    private static String testResourcesDir;
    private static String baseDir;
    private static String subDirectory;

    private static void copy(final String from, final String to) {
        final Copy copy = new Copy();
        copy.setProject(GenerateTest.PROJECT);
        final FileSet src = new FileSet();
        src.setDir(new File(from));
        copy.addFileset(src);
        copy.setTodir(new File(to));
        copy.execute();
    }

    private static void clean(final String target) {
        final Delete delete = new Delete();
        delete.setProject(GenerateTest.PROJECT);
        delete.setDir(new File(target));
        delete.execute();
    }

    @BeforeAll
    public static void setUp() throws UnsupportedEncodingException {
        GenerateTest.baseDir = URLDecoder.decode(Objects.requireNonNull(GenerateTest.class.getResource(".")).getPath(),
                                                 StandardCharsets.UTF_8)
                                         .replace("/command", "");
        GenerateTest.testResourcesDir = GenerateTest.baseDir.replace("target/test-classes", "src/test/resources");
        GenerateTest.PROJECT.setName("generateTest");
        GenerateTest.PROJECT.setBaseDir(new File("."));
        GenerateTest.PROJECT.setProperty("java.io.tmpdir", System.getProperty("java.io.tmpdir"));
        GenerateTest.backup.putAll(System.getProperties());
    }

    abstract static class TestCase {

        @AfterAll
        static void restore() {
            System.setProperties(backup);
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateXlsx(boolean formulaProcess) throws Exception {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";
            String compareResultSuffix = formulaProcess ? "" : "WithoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateXlsx.txt"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table/result/xlsx/$param.tableName$.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateXlsx.txt"
                        , "-formulaProcess=false"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table/result/xlsx/$param.tableName$_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "@" + GenerateTest.testResourcesDir + "/expect/generate/table/expect/xlsx/compareResult" + compareResultSuffix + ".txt"
                    , "-old.src=" + GenerateTest.testResourcesDir + "/expect/generate/table/expect/Test1"
                    , "-new.src=" + this.getBaseDir() + "/generate/table/result/xlsx/Test1" + resultSuffix + ".xlsx"
                    , "-result=" + this.getBaseDir() + "/generate/table/result/xlsx/Test1" + compareResultSuffix
            });
            this.assertConditionalFormat("/generate/table/result/xlsx/Test1" + resultSuffix + ".xlsx");
        }

        @Test
        public void testGenerateXls() throws IOException {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateXls.txt"});
            Compare.main(new String[]{
                    "@" + GenerateTest.testResourcesDir + "/expect/generate/table/expect/xls/compareResult.txt"
                    , "-old.src=" + GenerateTest.testResourcesDir + "/expect/generate/table/expect/Test1"
                    , "-new.src=" + this.getBaseDir() + "/generate/table/result/xls/Test1.xls"
                    , "-result=" + this.getBaseDir() + "/generate/table/result/xls/Test1"
            });
            this.assertConditionalFormat("/generate/table/result/xls/Test1.xls");
        }

        @ParameterizedTest
        @CsvSource({"xlsx,true", "xlsx,false", "xls,true"})
        public void testGenerateLayoutTemplate(final String generateType, final boolean formulaProcess) throws IOException {
            this.generateLayout("layout", generateType, formulaProcess);
            Assertions.assertEquals("""
                    merged A1:C1,B3:C3,B4:C4,B5:C5,B6:C6
                    cf B4:C6 "String"
                    cf A4:A6 $B4="Number"
                    A1=Layout
                    A2=2026/12/21 [yyyy/mm/dd]
                    A3=name B3=type D3=kind E3=no
                    A4=alpha B4=String D4=文字列 E4=0.00 [#,##0.00]
                    A5=beta B5=Number D5=1.00 [#,##0.00]
                    A6=gamma B6=String D6=文字列 E6=2.00 [#,##0.00]
                    A7=行あり
                    """, this.describeLayout("layout", "Layout", generateType, formulaProcess));
            Assertions.assertEquals("""
                    merged A1:C1,B3:C3
                    A1=Empty
                    A2=2026/12/21 [yyyy/mm/dd]
                    A3=name B3=type D3=kind E3=no
                    A4=行なし
                    """, this.describeLayout("layout", "Empty", generateType, formulaProcess));
        }

        @ParameterizedTest
        @ValueSource(strings = {"xlsx", "xls"})
        public void testGenerateMergeCellsTemplate(final String generateType) throws IOException {
            this.generateLayout("merge_cells", generateType, true);
            Assertions.assertEquals("""
                    merged A5:C5,B2:C2,B3:C3,B4:C4
                    A1=Layout
                    A2=alpha B2=String
                    A3=beta B3=Number
                    A4=gamma B4=String
                    A5=Layout計
                    """, this.describeLayout("merge_cells", "Layout", generateType, true));
            Assertions.assertEquals("""
                    merged A2:C2
                    A1=Empty
                    A2=Empty計
                    """, this.describeLayout("merge_cells", "Empty", generateType, true));
        }

        @Test
        public void testGenerateTxt() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateTxt.txt"});
            GenerateTest.subDirectory = "generate/row";
            this.assertGenerateFileEquals("SomeClassTest.txt", "MS932");
            this.assertGenerateFileEquals("OtherClassTest.txt", "MS932");
            this.assertGenerateFileEquals("AnotherClassTest.txt", "MS932");
        }

        @Test
        public void testGenerateFromJoinRightFilePath() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSettingJoinRightFilePath.txt"});
            GenerateTest.subDirectory = "generate/settingjson";
            this.assertGenerateFileEquals("order_with_customer.txt", "UTF-8");
            this.assertGenerateFileEquals("order.txt", "UTF-8");
            this.assertGenerateFileEquals("customer.txt", "UTF-8");
        }

        @Test
        public void testGenerateTxtPerTable() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateTxtPerTable.txt"});
            GenerateTest.subDirectory = "generate/table";
            this.assertGenerateFileEquals("Test1.txt", "UTF-8");
            this.assertGenerateFileEquals("Test2.txt", "UTF-8");
            this.assertGenerateFileEquals("Test3.txt", "UTF-8");
        }

        /**
         * 同じ内容（sampleテーブル：ID,NAME＝1,a／2,b）の各形式のsrcから、同じ結果が出る
         */
        @ParameterizedTest
        @ValueSource(strings = {"Csvq", "Xls", "Fixed", "Reg"})
        public void testGenerateFromSrcType(final String srcType) throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSrcType" + srcType + ".txt"});
            Assertions.assertEquals("sample\n1,a\n2,b\n", this.readSrcTypeResult(srcType.toLowerCase() + "/sample.txt"));
        }

        @Test
        public void testGenerateFromSrcTypeFile() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSrcTypeFile.txt"});
            Assertions.assertEquals("csv.csv\ntest.txt\n", this.readSrcTypeResult("file/file.txt"));
        }

        /**
         * -srcに指定したフォルダ自身も1行になる
         */
        @Test
        public void testGenerateFromSrcTypeDir() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSrcTypeDir.txt"});
            Assertions.assertEquals("file\nsub\n", this.readSrcTypeResult("dir/file.txt"));
        }

        /**
         * srcを読まず、テンプレートを1回だけ描画する
         */
        @Test
        public void testGenerateFromSrcTypeNone() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSrcTypeNone.txt"});
            Assertions.assertEquals("no source:generate\n", this.readSrcTypeResult("none/none.txt"));
        }

        private String readSrcTypeResult(final String path) throws IOException {
            return Files.readString(new File(this.getBaseDir() + "/generate/srctype", path).toPath(), StandardCharsets.UTF_8)
                        .replace("\r\n", "\n");
        }

        @Test
        public void testGenerateTxtPerTableWithDataSetShape() throws Exception {
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                    , "-encoding=MS932"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_table_with_separate.json"
                    , "-generateType=txt"
                    , "-unit=table"
                    , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/table_dataset_shape/template.txt"
                    , "-templateParameterAttribute="
                    , "-outputEncoding=UTF-8"
                    , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table_dataset_shape/result/$tableName$.txt"
            });
            GenerateTest.subDirectory = "generate/table_dataset_shape";
            this.assertGenerateFileEqualsIgnoringRowOrder("merge.txt", "UTF-8");
            this.assertGenerateFileEqualsIgnoringRowOrder("dataType.txt", "UTF-8");
        }

        @Test
        public void testGenerateTxtPerTableSrcSettingThenUnitSetting() throws Exception {
            // unit=tableでは、srcのsetting適用後のテーブル（サブテーブル含む）にunitSettingを重ねて適用する
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv"
                    , "-encoding=UTF-8"
                    , "-regTableInclude=Test1"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/table_src_unit/src.json"
                    , "-unitSetting=src/test/resources/yo/dbunitcli/application/workspace/option/generate/setting/generate/table_src_unit/unit.json"
                    , "-generateType=txt"
                    , "-unit=table"
                    , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/table_src_unit/template.txt"
                    , "-templateParameterAttribute="
                    , "-outputEncoding=UTF-8"
                    , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table_src_unit/result/$tableName$.txt"
            });
            GenerateTest.subDirectory = "generate/table_src_unit";
            this.assertGenerateFileEquals("Test1.txt", "UTF-8");
            this.assertGenerateFileEquals("SUB.txt", "UTF-8");
        }

        @Test
        public void testGenerateTxtPerTableSrcOrderDistinctThenUnitSetting() throws Exception {
            // srcのorder/distinctは、unitSettingで列を追加した後も有効
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table_src_unit_order/csv"
                    , "-encoding=UTF-8"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/table_src_unit_order/src.json"
                    , "-unitSetting=src/test/resources/yo/dbunitcli/application/workspace/option/generate/setting/generate/table_src_unit_order/unit.json"
                    , "-generateType=txt"
                    , "-unit=table"
                    , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/table_src_unit_order/template.txt"
                    , "-templateParameterAttribute="
                    , "-outputEncoding=UTF-8"
                    , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table_src_unit_order/result/$tableName$.txt"
            });
            GenerateTest.subDirectory = "generate/table_src_unit_order";
            this.assertGenerateFileEquals("T.txt", "UTF-8");
        }

        @Test
        public void testGenerateTxtPerTableSrcSplitWithSuffixThenUnitSetting() throws Exception {
            // srcのsplitはsuffix/prefixでテーブル名を分ければunit=tableでも使え、unitSettingは分割後のテーブルごとに適用される
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table_src_unit_order/csv"
                    , "-encoding=UTF-8"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/table_src_unit_order/src_split.json"
                    , "-unitSetting=src/test/resources/yo/dbunitcli/application/workspace/option/generate/setting/generate/table_src_unit_order/unit.json"
                    , "-generateType=txt"
                    , "-unit=table"
                    , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/table_src_unit_order/template_split.txt"
                    , "-templateParameterAttribute="
                    , "-outputEncoding=UTF-8"
                    , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table_src_unit_split/result/$tableName$.txt"
            });
            GenerateTest.subDirectory = "generate/table_src_unit_split";
            this.assertGenerateFileEquals("T_0.txt", "UTF-8");
            this.assertGenerateFileEquals("T_1.txt", "UTF-8");
        }

        @Test
        public void testGenerateTxtWithMetaData() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateTxtWithMetaData.txt"});
            GenerateTest.subDirectory = "generate/with_metadata";
            this.assertGenerateFileEquals("Test1.txt", "UTF-8");
            this.assertGenerateFileEquals("Test2.txt", "UTF-8");
            this.assertGenerateFileEquals("Test3.txt", "UTF-8");
        }

        @Test
        public void testGenerateSettings() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSettings.txt"});
            GenerateTest.subDirectory = "generate/settings";
            this.assertGenerateFileEquals("settings.json", "UTF-8");
        }

        @Test
        public void testEnvReplaceTxtPerTable() throws Throwable {
            this.withEnv(() -> Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateEnvTxtPerTable.txt"}));
            GenerateTest.subDirectory = "generate/table";
            this.assertGenerateFileEquals("Test1.txt", "UTF-8");
            this.assertGenerateFileEquals("Test2.txt", "UTF-8");
            this.assertGenerateFileEquals("Test3.txt", "UTF-8");
        }

        @Test
        public void testEnvReplaceGenerateType() throws Throwable {
            this.withEnv(() -> Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateEnvSettings.txt"}));
            GenerateTest.subDirectory = "generate/settings";
            this.assertGenerateFileEquals("settings.json", "UTF-8");
        }

        @Test
        public void testEnvReplaceTemplateType() throws Throwable {
            final String resultDir = "target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result";
            this.withEnv(() -> Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv"
                    , "-encoding=UTF-8"
                    , "-generateType=${env.xlsxTemplate}"
                    , "-templateType=${env.compare}"
                    , "-oldTable=Test3"
                    , "-newTable=Test2"
                    , "-keys=PrimaryKey"
                    , "-resultPath=" + resultDir + "/envCompareTemplate.xlsx"
            }));
            try (final Workbook workbook = WorkbookFactory.create(new File(this.getBaseDir() + "/generate/xlsxTemplate/result/envCompareTemplate.xlsx"))) {
                Assertions.assertEquals(java.util.List.of("Test3", "Test2", "compare")
                        , java.util.List.of(workbook.getSheetName(0), workbook.getSheetName(1), workbook.getSheetName(2)));
            }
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

        @Test
        public void testGenerateSettingsWithIncludeAllColumns() throws Exception {
            Generate.main(
                    new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSettingsWithIncludeAllColumns.txt"});
            GenerateTest.subDirectory = "generate/settings";
            this.assertGenerateFileEquals("settings_with_include.json", "UTF-8");
        }

        @Test
        public void testGenerateSettingsIfNoKeyUseAllColumns() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateSettingsNoKeys.txt"});
            GenerateTest.subDirectory = "generate/settings";
            this.assertGenerateFileEquals("settings_no_keys.json", "UTF-8");
        }

        @Test
        public void testGenerateXlsxSchema() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateXlsxSchema.txt"});
            GenerateTest.subDirectory = "generate/xlsxSchema";
            this.assertGenerateFileEquals("Test1.json", "UTF-8");
            this.assertGenerateFileEquals("Test2.json", "UTF-8");
            this.assertGenerateFileEquals("Test3.json", "UTF-8");
            for (final String tableName : new String[]{"Test1", "Test2", "Test3"}) {
                final XlsxSchema schema = new FromJsonXlsxSchemaBuilder()
                        .build(new File(this.getResult(), tableName + ".json"), "UTF-8");
                Assertions.assertTrue(schema.contains(tableName));
            }
        }

        @Test
        public void testGenerateFixedColumnDef() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateFixedColumnDef.txt"});
            GenerateTest.subDirectory = "generate/fixedColumnDef";
            this.assertGenerateFileEquals("Test1.json", "UTF-8");
            this.assertGenerateFileEquals("Test2.json", "UTF-8");
            this.assertGenerateFileEquals("Test3.json", "UTF-8");
        }

        @Test
        public void testGenerateDdl() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateDdl.txt"});
            GenerateTest.subDirectory = "generate/ddl";
            this.assertGenerateFileEquals("EMPLOYEE.sql", "UTF-8");
        }

        @Test
        public void testGenerateJavaBean() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateJavaBean.txt"});
            GenerateTest.subDirectory = "generate/javabean";
            this.assertGenerateFileEquals("Employee.java", "UTF-8");
        }

        @Test
        public void testGenerateDdlFromSourceMetaData() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateDdlFromSource.txt"});
            GenerateTest.subDirectory = "generate/ddl";
            this.assertGenerateFileEquals("Test1.sql", "UTF-8");
            this.assertGenerateFileEquals("Test3.sql", "UTF-8");
        }

        @Test
        public void testGenerateJavaBeanFromSourceMetaData() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateJavaBeanFromSource.txt"});
            GenerateTest.subDirectory = "generate/javabean";
            this.assertGenerateFileEquals("Test1.java", "UTF-8");
        }

        @Test
        public void testGenerateDdlFromDbMetaData() throws Exception {
            final String url = "jdbc:h2:mem:generateddl;DB_CLOSE_DELAY=-1";
            try (final java.sql.Connection conn = java.sql.DriverManager.getConnection(url, "sa", "sa")) {
                GenerateTest.createPersonTable(conn);
                Generate.main(new String[]{
                        "-generateType=ddl"
                        , "-srcType=table"
                        , "-src=" + GenerateTest.RESOURCES_DIR + "/workspace/resources/table/generate"
                        , "-jdbcUrl=" + url
                        , "-jdbcUser=sa"
                        , "-jdbcPass=sa"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/ddl/db/result"
                });
                GenerateTest.subDirectory = "generate/ddl/db";
                final String ddl = Files.readString(new File(this.getResult(), "PERSON.sql").toPath(),
                                                    StandardCharsets.UTF_8);
                Assertions.assertTrue(ddl.contains("CREATE TABLE PERSON ("), ddl);
                Assertions.assertTrue(ddl.contains("VARYING(50) NOT NULL"), ddl);
                Assertions.assertTrue(ddl.contains("VARYING(100)\n") || ddl.contains("VARYING(100)\r\n"), ddl);
                Assertions.assertTrue(ddl.contains("CONSTRAINT PK_PERSON PRIMARY KEY (ID)"), ddl);
                Assertions.assertTrue(ddl.contains("COMMENT ON TABLE PERSON IS 'people table';"), ddl);
                Assertions.assertTrue(ddl.contains("COMMENT ON COLUMN PERSON.NAME IS 'person name';"), ddl);
            }
        }

        @Test
        public void testGenerateTxtWithLoadMetaDataAppliesUnitSettingToDescriptorRows() throws Exception {
            final String url = "jdbc:h2:mem:generatetxtmetadata;DB_CLOSE_DELAY=-1";
            final String resultDir = "target/test-classes/yo/dbunitcli/application/generate/ddl/loadMetaData";
            try (final java.sql.Connection conn = java.sql.DriverManager.getConnection(url, "sa", "sa")) {
                GenerateTest.createPersonTable(conn);
                final java.util.List<String> src = java.util.List.of(
                        "-srcType=table"
                        , "-src=" + GenerateTest.RESOURCES_DIR + "/workspace/resources/table/generate"
                        , "-jdbcUrl=" + url
                        , "-jdbcUser=sa"
                        , "-jdbcPass=sa");
                Generate.main(java.util.stream.Stream.concat(src.stream(), java.util.stream.Stream.of(
                        "-generateType=ddl"
                        , "-resultPath=" + resultDir + "/builtin")).toArray(String[]::new));
                // 組み込みddlと同じテンプレート・unitSettingを、記述子行（-src.loadMetaData）に対して使う
                Generate.main(java.util.stream.Stream.concat(src.stream(), java.util.stream.Stream.of(
                        "-generateType=txt"
                        , "-unit=table"
                        , "-src.useJdbcMetaData=true"
                        , "-src.loadData=false"
                        , "-src.loadMetaData=true"
                        , "-template=src/main/resources/sql/ddlTemplate.txt"
                        , "-template.templateGroup=src/main/resources/sql/ddlTemplate.stg"
                        , "-unitSetting=src/main/resources/sql/ddlSettings.json"
                        , "-resultPath=" + resultDir + "/txt/$param.tableName$.sql")).toArray(String[]::new));
                GenerateTest.subDirectory = "generate/ddl/loadMetaData";
                final String builtin = Files.readString(new File(this.getBaseDir() + "/generate/ddl/loadMetaData/builtin", "PERSON.sql").toPath(), StandardCharsets.UTF_8);
                Assertions.assertTrue(builtin.contains("CONSTRAINT PK_PERSON PRIMARY KEY (ID)"), builtin);
                Assertions.assertEquals(builtin
                        , Files.readString(new File(this.getBaseDir() + "/generate/ddl/loadMetaData/txt", "PERSON.sql").toPath(), StandardCharsets.UTF_8));
            }
        }

        @Test
        public void testGenerateDdlWithMapping() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateDdlWithMapping.txt"});
            GenerateTest.subDirectory = "generate/ddl";
            this.assertGenerateFileEquals("EMPLOYEE.sql", "UTF-8");
        }

        @Test
        public void testGenerateJavaBeanWithMapping() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateJavaBeanWithMapping.txt"});
            GenerateTest.subDirectory = "generate/javabean";
            this.assertGenerateFileEquals("Employee.java", "UTF-8");
        }

        @Test
        public void testGenerateInsert() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateInsert.txt"});
            GenerateTest.subDirectory = "generate/sql/insert";
            this.assertGenerateFileEquals("Test1.sql", "UTF-8");
            this.assertGenerateFileEquals("Test2.sql", "UTF-8");
            this.assertGenerateFileEquals("Test3.sql", "UTF-8");
        }

        @Test
        public void testGenerateInsertNoCommit() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateInsertNoCommit.txt"});
            GenerateTest.subDirectory = "generate/sql/no-commit";
            this.assertGenerateFileEquals("Insert_Test1_NoCommit.sql", "UTF-8");
            this.assertGenerateFileEquals("Insert_Test2_NoCommit.sql", "UTF-8");
            this.assertGenerateFileEquals("Insert_Test3_NoCommit.sql", "UTF-8");
        }

        @Test
        public void testGenerateDelete() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateDelete.txt"});
            GenerateTest.subDirectory = "generate/sql/delete";
            this.assertGenerateFileEquals("Test1.sql", "UTF-8");
            this.assertGenerateFileEquals("Test2.sql", "UTF-8");
            this.assertGenerateFileEquals("Test3.sql", "UTF-8");
        }

        @Test
        public void testGenerateDeleteNoCommit() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateDeleteNoCommit.txt"});
            GenerateTest.subDirectory = "generate/sql/no-commit";
            this.assertGenerateFileEquals("Delete_Test1_NoCommit.sql", "UTF-8");
            this.assertGenerateFileEquals("Delete_Test2_NoCommit.sql", "UTF-8");
            this.assertGenerateFileEquals("Delete_Test3_NoCommit.sql", "UTF-8");
        }

        @Test
        public void testGenerateCleanInsert() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateCleanInsert.txt"});
            GenerateTest.subDirectory = "generate/sql/clean-insert";
            this.assertGenerateFileEquals("Test1.sql", "UTF-8");
            this.assertGenerateFileEquals("Test2.sql", "UTF-8");
            this.assertGenerateFileEquals("Test3.sql", "UTF-8");
        }

        @Test
        public void testGenerateRefresh() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateRefresh.txt"});
            GenerateTest.subDirectory = "generate/sql/refresh";
            this.assertGenerateFileEquals("Test1.sql", "UTF-8");
            this.assertGenerateFileEquals("Test2.sql", "UTF-8");
            this.assertGenerateFileEquals("Test3.sql", "UTF-8");
        }

        @Test
        public void testGenerateUpdate() throws Exception {
            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateUpdate.txt"});
            GenerateTest.subDirectory = "generate/sql/update";
            this.assertGenerateFileEquals("Test1.sql", "UTF-8");
            this.assertGenerateFileEquals("Test2.sql", "UTF-8");
            this.assertGenerateFileEquals("Test3.sql", "UTF-8");
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateUserFormulas(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";
            final String resultPath = "generate/table/user_formula" + resultSuffix + ".xlsx";
            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/csv/multi/multi1.csv"
                        , "-encoding=UTF-8"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata"
                                + "/user_formula.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/" + resultPath
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/csv/multi/multi1.csv"
                        , "-encoding=UTF-8"
                        , "-formulaProcess=false"
                        , "-forceFormulaRecalc=true"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata"
                                + "/user_formula.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/" + resultPath
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/expect/generate/table/user_formula.xlsx"
                    , "-old.srcType=xlsx"
                    , "-new.src=" + this.getBaseDir() + resultPath
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/table/compare_user_formula.json"
                    , "-settingEncoding=UTF-8"
                    ,
                    "-result=target/test-classes/yo/dbunitcli/application/command/generate/result" +
                            "/compare_user_formula" + resultSuffix
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromJoinTable(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=xlsx"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/xlsx/withschema/ComplexLayout.xlsx"
                        , "-xlsxSchema=src/test/resources/yo/dbunitcli/application/workspace/resources/xlsx-schema/xlsxwithschema/ComplexSchemaAddFileInfo.json"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/xlsxwithschema/setting_fileInfo_join.json"
                        , "-settingEncoding=MS932"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/join_table.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_join_table.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=xlsx"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/xlsx/withschema/ComplexLayout.xlsx"
                        , "-xlsxSchema=src/test/resources/yo/dbunitcli/application/workspace/resources/xlsx-schema/xlsxwithschema/ComplexSchemaAddFileInfo.json"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/xlsxwithschema/setting_fileInfo_join.json"
                        , "-settingEncoding=MS932"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/join_table.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_join_table_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/join.xlsx"
                    , "-old.srcType=xlsx"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_join_table" + resultSuffix + ".xlsx"
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_merge.json"
                    , "-settingEncoding=UTF-8"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_join" + resultSuffix
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromJoinTableDirectionRight(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=xlsx"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/xlsx/withschema/ComplexLayout.xlsx"
                        , "-xlsxSchema=src/test/resources/yo/dbunitcli/application/workspace/resources/xlsx-schema/xlsxwithschema/ComplexSchemaAddFileInfo.json"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/xlsxwithschema/setting_fileInfo_join.json"
                        , "-settingEncoding=MS932"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/join_table_direction_right.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_join_table_direction_right.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=xlsx"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/xlsx/withschema/ComplexLayout.xlsx"
                        , "-xlsxSchema=src/test/resources/yo/dbunitcli/application/workspace/resources/xlsx-schema/xlsxwithschema/ComplexSchemaAddFileInfo.json"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/xlsxwithschema/setting_fileInfo_join.json"
                        , "-settingEncoding=MS932"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/join_table_direction_right.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_join_table_direction_right_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/direction_right/join.csv"
                    , "-headerName=header,row1,row2,row3,row4,row5"
                    , "-startRow=1"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_join_table_direction_right" + resultSuffix + ".xlsx"
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_direction_right.json"
                    , "-settingEncoding=UTF-8"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_direction_right" + resultSuffix
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromMergeTable(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_table_with_separate.json"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/merge_table.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_merge_table.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_table_with_separate.json"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/merge_table.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_merge_table_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/separate"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_merge_table" + resultSuffix + ".xlsx"
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_merge.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/merge_compare" + resultSuffix
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromMergeTableWithUnitTable(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_table.json"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/merge_table_unit_table.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_merge_table_unit_table.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_table.json"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/merge_table_unit_table.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_merge_table_unit_table_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/merge"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_merge_table_unit_table" + resultSuffix + ".xlsx"
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_merge.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_unit_table" + resultSuffix
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromMergeAfterJoin(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_after_join.json"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/merge_after_join.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_merge_after_join.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_after_join.json"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/merge_after_join.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_merge_after_join_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/merge_after_join"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_merge_after_join" + resultSuffix + ".xlsx"
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_merge_after_join.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_merge_after_join" + resultSuffix
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromSplitAfterJoin(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/split_after_join.json"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-lazyLoad=false"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/split_after_join.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_split_after_join/$param.tableName$.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/split_after_join.json"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-lazyLoad=false"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/split_after_join.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_split_after_join_withoutFormulaProcess/$param.tableName$.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-old.src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/split_after_join"
                    , "-srcType=xlsx"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_split_after_join" + resultSuffix
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_split_after_join.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_split_after_join" + resultSuffix
            });
        }

        /**
         * lazyLoadでもlazyLoadなしと同じテーブル（join後に分割したテーブルだけ）を出力する
         */
        @Test
        public void testGenerateFromSplitAfterJoinWithLazyLoad() {
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                    , "-encoding=MS932"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/split_after_join.json"
                    , "-addFileInfo=true"
                    , "-generateType=xlsx"
                    , "-unit=table"
                    , "-lazyLoad=true"
                    , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/split_after_join.xlsx"
                    , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_split_after_join_lazyLoad/$param.tableName$.xlsx"
            });
            Compare.main(new String[]{
                    "-old.src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/split_after_join"
                    , "-srcType=xlsx"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_split_after_join_lazyLoad"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_split_after_join.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_split_after_join_lazyLoad"
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromMetaData(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_table_with_separate.json"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/metadata.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_from_metadata/$param.tableName$.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/table/source/csv"
                        , "-encoding=MS932"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/merge_table_with_separate.json"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/metadata.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/generated_from_metadata_withoutFormulaProcess/$param.tableName$.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-old.src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/generated_from_metadata/tablename.csv"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_from_metadata" + resultSuffix
                    , "-new.srcType=xlsx"
                    , "-new.xlsxSchema=src/test/resources/yo/dbunitcli/application/workspace/resources/xlsx-schema/generate/with_metadata/FromMedadataSchema.json"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_from_metadata.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_generated_from_metadata" + resultSuffix + "_1"
            });
            Compare.main(new String[]{
                    "-old.src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/generated_from_metadata"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-old.regExclude=table"
                    , "-new.src=" + this.getBaseDir() + "generate/with_metadata/result/generated_from_metadata" + resultSuffix
                    , "-new.srcType=xlsx"
                    , "-new.startRow=2"
                    , "-new.setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/compare_from_metadata_target.json"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_from_metadata.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/compare_generated_from_metadata" + resultSuffix + "_2"
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateFromSeparateAfterJoin(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=xlsx"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/xlsx/withschema/ComplexLayout.xlsx"
                        , "-xlsxSchema=src/test/resources/yo/dbunitcli/application/workspace/resources/xlsx-schema/xlsxwithschema/ComplexSchemaAddFileInfo.json"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/separate_after_join.json"
                        , "-settingEncoding=MS932"
                        , "-addFileInfo=true"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/separate_after_join.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/separate_after_join.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=xlsx"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/xlsx/withschema/ComplexLayout.xlsx"
                        , "-xlsxSchema=src/test/resources/yo/dbunitcli/application/workspace/resources/xlsx-schema/xlsxwithschema/ComplexSchemaAddFileInfo.json"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/separate_after_join.json"
                        , "-settingEncoding=MS932"
                        , "-addFileInfo=true"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/separate_after_join.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/with_metadata/result/separate_after_join_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/expect/generate/with_metadata/separate_after_join"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-new.src=" + this.getBaseDir() + "/generate/with_metadata/result/separate_after_join" + resultSuffix + ".xlsx"
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/option/compare/setting/generate/with_metadata/compare_separate_after_join.json"
                    , "-result=target/test-classes/yo/dbunitcli/application/command/generate/with_metadata/result" +
                            "/separate_after_join" + resultSuffix
            });
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateXlsxNotDeleteBlankCell(boolean formulaProcess) throws IOException {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/csv/multi/multi1.csv"
                        , "-encoding=UTF-8"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/template.xlsx"
                        , "-deleteBlankCells=false"
                        ,
                        "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table/NotDeleteBlankCell" +
                                ".xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/csv/multi/multi1.csv"
                        , "-encoding=UTF-8"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata/template.xlsx"
                        , "-deleteBlankCells=false"
                        ,
                        "-resultPath=target/test-classes/yo/dbunitcli/application/generate/table" +
                                "/NotDeleteBlankCell_withoutFormulaProcess.xlsx"
                });
            }
            try (Workbook workbook = new XSSFWorkbook(
                    this.getBaseDir() + "/generate/table/NotDeleteBlankCell" + resultSuffix + ".xlsx")) {
                Sheet resultSheet = workbook.getSheet("multi");
                Row resultRow3 = resultSheet.getRow(3);
                Assertions.assertEquals("3", resultRow3.getCell(0).getStringCellValue());
                Assertions.assertEquals("", resultRow3.getCell(1).getStringCellValue());
                Assertions.assertEquals("", resultRow3.getCell(2).getStringCellValue());
                Assertions.assertEquals("", resultRow3.getCell(3).getStringCellValue());
                Assertions.assertEquals("", resultRow3.getCell(4).getStringCellValue());
            }
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateXlsxDeleteBlankCell(boolean formulaProcess) throws IOException {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";
            final String resultPath = "generate/table/DeleteBlankCell" + resultSuffix + ".xlsx";

            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/csv/multi/multi1.csv"
                        , "-encoding=UTF-8"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        ,
                        "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata" +
                                "/template.xlsx"
                        , "-deleteBlankCells=true"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/" + resultPath
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/format/csv/multi/multi1.csv"
                        , "-encoding=UTF-8"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=table"
                        , "-template=src/test/resources/yo/dbunitcli/application/workspace/resources/template/generate/with_metadata" +
                                "/template.xlsx"
                        , "-deleteBlankCells=true"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/" + resultPath
                });
            }
            try (Workbook workbook = new XSSFWorkbook(this.getBaseDir() + resultPath)) {
                Sheet resultSheet = workbook.getSheet("multi");
                Row resultRow3 = resultSheet.getRow(3);
                Assertions.assertEquals("3", resultRow3.getCell(0).getStringCellValue());
                Assertions.assertNull(resultRow3.getCell(1));
                Assertions.assertNull(resultRow3.getCell(2));
                Assertions.assertEquals("", resultRow3.getCell(3).getStringCellValue());
                Assertions.assertNull(resultRow3.getCell(4));
            }
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        public void testGenerateXlsxTemplate(boolean formulaProcess) {
            String resultSuffix = formulaProcess ? "" : "_withoutFormulaProcess";
            String compareResultSuffix = formulaProcess ? "" : "WithoutFormulaProcess";

            Generate.main(new String[]{"@" + GenerateTest.PARAMETER_DIR + "/generate/paramGenerateXlsxTemplate.txt"});
            if (formulaProcess) {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv"
                        , "-encoding=UTF-8"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/settings.json"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=" + this.getBaseDir() + "/generate/xlsxTemplate/result/template.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result/generated.xlsx"
                });
            } else {
                Generate.main(new String[]{
                        "-srcType=csv"
                        , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv"
                        , "-encoding=UTF-8"
                        , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/settings.json"
                        , "-formulaProcess=false"
                        , "-generateType=xlsx"
                        , "-unit=dataset"
                        , "-template=" + this.getBaseDir() + "/generate/xlsxTemplate/result/template.xlsx"
                        , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result/generated_withoutFormulaProcess.xlsx"
                });
            }
            Compare.main(new String[]{
                    "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv"
                    , "-old.srcType=csv"
                    , "-old.encoding=UTF-8"
                    , "-new.src=" + this.getBaseDir() + "/generate/xlsxTemplate/result/generated" + resultSuffix + ".xlsx"
                    , "-new.srcType=xlsx"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/generate/with_metadata/settings.json"
                    ,
                    "-result=target/test-classes/yo/dbunitcli/application/command/generate/xlsxTemplate/result" +
                            "/compare" + compareResultSuffix
            });
        }

        @Test
        public void testGenerateXlsxCompareTemplate() throws IOException {
            final String resultDir = "target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result";
            final String src = "src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv";
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=" + src
                    , "-encoding=UTF-8"
                    , "-generateType=xlsxTemplate"
                    , "-templateType=compare"
                    , "-oldTable=Test3"
                    , "-newTable=Test2"
                    , "-keys=PrimaryKey"
                    , "-resultPath=" + resultDir + "/compareTemplate.xlsx"
            });
            try (final Workbook workbook = WorkbookFactory.create(new File(resultDir + "/compareTemplate.xlsx"))) {
                Assertions.assertEquals(3, workbook.getNumberOfSheets());
                Assertions.assertEquals(java.util.List.of("Test3", "Test2", "compare")
                        , java.util.List.of(workbook.getSheetName(0), workbook.getSheetName(1), workbook.getSheetName(2)));
                final Row header = workbook.getSheet("compare").getRow(2);
                Assertions.assertEquals(java.util.List.of("KEY", "Test2 row", "STATUS"
                                , "ColumnA(Test3)", "ColumnA(Test2)", "ColumnA diff"
                                , "ColumnB(Test3)", "ColumnB(Test2)", "ColumnB diff")
                        , java.util.stream.StreamSupport.stream(header.spliterator(), false).map(it -> it.getStringCellValue()).toList());
            }
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=" + src
                    , "-encoding=UTF-8"
                    , "-generateType=xlsx"
                    , "-unit=dataset"
                    , "-template=" + this.getBaseDir() + "/generate/xlsxTemplate/result/compareTemplate.xlsx"
                    , "-resultPath=" + resultDir + "/compareGenerated.xlsx"
            });
            try (final Workbook workbook = WorkbookFactory.create(new File(resultDir + "/compareGenerated.xlsx"))) {
                final Sheet compare = workbook.getSheet("compare");
                final org.apache.poi.ss.usermodel.FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
                final org.apache.poi.ss.usermodel.DataFormatter formatter = new org.apache.poi.ss.usermodel.DataFormatter();
                // 集計行・×件数行・見出し行の後にTest3の3行。PrimaryKey=1はTest2の1行目と突合する
                Assertions.assertEquals(5, compare.getLastRowNum());
                Assertions.assertEquals(java.util.List.of("1", "1", "29")
                        , java.util.stream.IntStream.rangeClosed(3, 5)
                                .mapToObj(i -> formatter.formatCellValue(compare.getRow(i).getCell(0), evaluator)).toList());
                Assertions.assertEquals(java.util.List.of("0", "2", "0")
                        , java.util.stream.IntStream.rangeClosed(3, 5)
                                .mapToObj(i -> formatter.formatCellValue(compare.getRow(i).getCell(2), evaluator)).toList());
            }
        }

        @Test
        public void testGenerateXlsxMetaDataTemplate() throws Exception {
            final String resultDir = "target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result/metadata";
            GenerateTest.generateMetaDataTemplate(resultDir);
            final String url = "jdbc:h2:mem:generatexlsxmetadata;DB_CLOSE_DELAY=-1";
            try (final java.sql.Connection conn = java.sql.DriverManager.getConnection(url, "sa", "sa")) {
                GenerateTest.createPersonTable(conn);
                for (final boolean lazyLoad : new boolean[]{true, false}) {
                    Generate.main(new String[]{
                            "-generateType=xlsx"
                            , "-unit=table"
                            , "-lazyLoad=" + lazyLoad
                            , "-template=" + this.getBaseDir() + "/generate/xlsxTemplate/result/metadata/metadataTemplate.xlsx"
                            , "-srcType=table"
                            , "-src=" + GenerateTest.RESOURCES_DIR + "/workspace/resources/table/generate"
                            , "-jdbcUrl=" + url
                            , "-jdbcUser=sa"
                            , "-jdbcPass=sa"
                            , "-src.useJdbcMetaData=true"
                            , "-src.loadData=false"
                            , "-src.loadMetaData=true"
                            , "-resultPath=" + resultDir + "/lazyLoad_" + lazyLoad + "/$param.tableName$.xlsx"
                    });
                    Assertions.assertEquals(java.util.List.of(
                                    java.util.List.of("テーブル名", "PERSON")
                                    , java.util.List.of("コメント", "people table")
                                    , java.util.List.of()
                                    , java.util.List.of("No", "カラム名", "型", "桁", "小数", "NOT NULL", "PK", "コメント")
                                    , java.util.List.of("1", "ID", "INTEGER", "32", "", "○", "○", "")
                                    , java.util.List.of("2", "NAME", "CHARACTER VARYING", "50", "", "○", "", "person name")
                                    , java.util.List.of("3", "MEMO", "CHARACTER VARYING", "100", "", "", "", ""))
                            , GenerateTest.readSheet(new File(resultDir + "/lazyLoad_" + lazyLoad + "/PERSON.xlsx")));
                }
            }
        }

        @Test
        public void testGenerateXlsxMetaDataTemplateFromCsv() throws Exception {
            final String resultDir = "target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result/metadataCsv";
            GenerateTest.generateMetaDataTemplate(resultDir);
            Generate.main(new String[]{
                    "-generateType=xlsx"
                    , "-unit=table"
                    , "-template=" + this.getBaseDir() + "/generate/xlsxTemplate/result/metadataCsv/metadataTemplate.xlsx"
                    , "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv"
                    , "-encoding=UTF-8"
                    , "-src.loadData=false"
                    , "-src.loadMetaData=true"
                    , "-resultPath=" + resultDir + "/$param.tableName$.xlsx"
            });
            final java.util.List<java.util.List<String>> rows = GenerateTest.readSheet(new File(resultDir + "/Test2.xlsx"));
            Assertions.assertEquals(java.util.List.of("テーブル名", "Test2"), rows.get(0));
            Assertions.assertEquals("PrimaryKey", rows.get(4).get(1));
            Assertions.assertEquals(java.util.List.of("1", "2", "3")
                    , rows.subList(4, rows.size()).stream().map(it -> it.get(0)).toList());
        }

        @Test
        public void testGenerateXlsxCompareTemplateTableNotFound() {
            Assertions.assertThrows(Throwable.class, () -> Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv"
                    , "-encoding=UTF-8"
                    , "-generateType=xlsxTemplate"
                    , "-templateType=compare"
                    , "-oldTable=Test2"
                    , "-newTable=Unknown"
                    , "-keys=PrimaryKey"
                    , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result/compareTemplateNotFound.xlsx"
            }));
        }

        @Test
        public void testGenerateXlsxCompareTemplateWithCompares() throws IOException {
            final File generated = this.generateFromCompareTemplate("comparesSameName", "-compares=ColumnB");
            try (final Workbook workbook = WorkbookFactory.create(generated)) {
                final Sheet compare = workbook.getSheet("compare");
                Assertions.assertEquals(java.util.List.of("KEY", "Test2 row", "STATUS"
                        , "ColumnB(Test3)", "ColumnB(Test2)", "ColumnB diff"), this.headerOf(compare));
                // ColumnAが違うPrimaryKey=1の2行目も、ColumnBの差だけを数える
                Assertions.assertEquals(java.util.List.of("0", "1", "0"), this.columnValues(workbook, compare, 2));
            }
        }

        @Test
        public void testGenerateXlsxCompareTemplateWithComparesPair() throws IOException {
            final File generated = this.generateFromCompareTemplate("comparesPair", "-compares=ColumnA:ColumnB");
            try (final Workbook workbook = WorkbookFactory.create(generated)) {
                final Sheet compare = workbook.getSheet("compare");
                Assertions.assertEquals(java.util.List.of("KEY", "Test2 row", "STATUS"
                        , "ColumnA(Test3)", "ColumnB(Test2)", "ColumnA diff"), this.headerOf(compare));
                Assertions.assertEquals(java.util.List.of("ああ", "テスト", ""), this.columnValues(workbook, compare, 3));
                Assertions.assertEquals(java.util.List.of("10000", "10000", ""), this.columnValues(workbook, compare, 4));
                Assertions.assertEquals(java.util.List.of("1", "1", "0"), this.columnValues(workbook, compare, 2));
            }
        }

        @Test
        public void testGenerateXlsxCompareTemplateWithCompareSheetName() throws IOException {
            final File generated = this.generateFromCompareTemplate("compareSheetName", "-compareSheetName=diff");
            try (final Workbook workbook = WorkbookFactory.create(generated)) {
                Assertions.assertEquals(java.util.List.of("Test3", "Test2", "diff")
                        , java.util.List.of(workbook.getSheetName(0), workbook.getSheetName(1), workbook.getSheetName(2)));
                Assertions.assertNull(workbook.getSheet("compare"));
                final Sheet diff = workbook.getSheet("diff");
                Assertions.assertEquals(java.util.List.of("1", "1", "29"), this.columnValues(workbook, diff, 0));
                Assertions.assertEquals(java.util.List.of("0", "2", "0"), this.columnValues(workbook, diff, 2));
                final org.apache.poi.ss.usermodel.FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
                // ×の件数行のSTATUS列は、差のある行の数
                Assertions.assertEquals("1", new org.apache.poi.ss.usermodel.DataFormatter()
                        .formatCellValue(diff.getRow(1).getCell(2), evaluator));
            }
        }

        /**
         * Test3をTest2とPrimaryKeyで突合する比較テンプレートを作り、そのテンプレートで同じcsvからxlsxを生成する
         */
        private File generateFromCompareTemplate(final String name, final String... options) {
            final String resultDir = "target/test-classes/yo/dbunitcli/application/generate/xlsxTemplate/result";
            final String src = "src/test/resources/yo/dbunitcli/application/src/command/generate/with_metadata/source/csv";
            Generate.main(Stream.concat(Stream.of(
                            "-srcType=csv"
                            , "-src=" + src
                            , "-encoding=UTF-8"
                            , "-generateType=xlsxTemplate"
                            , "-templateType=compare"
                            , "-oldTable=Test3"
                            , "-newTable=Test2"
                            , "-keys=PrimaryKey"
                            , "-resultPath=" + resultDir + "/" + name + "Template.xlsx")
                    , Stream.of(options)).toArray(String[]::new));
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=" + src
                    , "-encoding=UTF-8"
                    , "-generateType=xlsx"
                    , "-unit=dataset"
                    , "-template=" + this.getBaseDir() + "/generate/xlsxTemplate/result/" + name + "Template.xlsx"
                    , "-resultPath=" + resultDir + "/" + name + "Generated.xlsx"
            });
            return new File(resultDir, name + "Generated.xlsx");
        }

        private java.util.List<String> headerOf(final Sheet compare) {
            return java.util.stream.StreamSupport.stream(compare.getRow(2).spliterator(), false)
                    .map(it -> it.getStringCellValue()).toList();
        }

        /** 比較シートのデータ行（4行目以降）の指定列を、表示される文字列で返す */
        private java.util.List<String> columnValues(final Workbook workbook, final Sheet compare, final int column) {
            final org.apache.poi.ss.usermodel.FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            final org.apache.poi.ss.usermodel.DataFormatter formatter = new org.apache.poi.ss.usermodel.DataFormatter();
            return java.util.stream.IntStream.rangeClosed(3, compare.getLastRowNum())
                    .mapToObj(i -> formatter.formatCellValue(compare.getRow(i).getCell(column), evaluator)).toList();
        }

        private void assertGenerateFileEquals(final String target, final String encode) throws IOException {
            final Charset charset = Charset.forName(encode);
            final String expect = Files.readString(new File(GenerateTest.testResourcesDir + "expect/" + GenerateTest.subDirectory + "/expect/txt", target).toPath(), charset).replace("\r\n", "\n").replace("\r", "\n");
            final String actual = Files.readString(new File(this.getResult(), target).toPath(), charset).replace("\r\n", "\n").replace("\r", "\n");
            Assertions.assertEquals(expect, actual);
        }

        // row order depends on source file listing order (Files.walk) and TableSeparators' internal HashSet iteration,
        // neither of which is stable across OS/filesystem or JVM runs
        private void assertGenerateFileEqualsIgnoringRowOrder(final String target, final String encode) throws IOException {
            final Charset charset = Charset.forName(encode);
            final String expect = Files.readString(new File(GenerateTest.testResourcesDir + "expect/" + GenerateTest.subDirectory + "/expect/txt", target).toPath(), charset).replace("\r\n", "\n").replace("\r", "\n");
            final String actual = Files.readString(new File(this.getResult(), target).toPath(), charset).replace("\r\n", "\n").replace("\r", "\n");
            Assertions.assertEquals(this.sortRowTokens(expect), this.sortRowTokens(actual));
        }

        private String sortRowTokens(final String content) {
            return Arrays.stream(content.split("\n"))
                    .map(line -> {
                        final int separatorIndex = line.indexOf('=');
                        if (separatorIndex < 0) {
                            return line;
                        }
                        final String key = line.substring(0, separatorIndex + 1);
                        final String value = line.substring(separatorIndex + 1);
                        return key + Arrays.stream(value.split(",")).sorted().collect(Collectors.joining(","));
                    })
                    .collect(Collectors.joining("\n"));
        }

        @Test
        public void testGenerateTxtWithUnitSettingEncoding() throws Exception {
            Generate.main(this.templateOptionArgs("unit_setting.txt", "unitSettingEncoding.txt"
                    , "-unitSetting=" + RESOURCES_DIR + "/workspace/option/generate/setting/generate/template_option/unit_ms932.json"
                    , "-unitSettingEncoding=MS932"));
            Assertions.assertEquals("1=あ様,2=い様,3=う様\n", this.readTemplateOptionResult("unitSettingEncoding.txt"));
        }

        @Test
        public void testGenerateTxtWithTemplateVarDelimiter() throws Exception {
            Generate.main(this.templateOptionArgs("var_delimiter.txt", "varDelimiter.txt"
                    , "-templateVarStart=<"
                    , "-templateVarStop=>"));
            Assertions.assertEquals("""
                    table=items
                    rows=1=あ,2=い,3=う
                    price=$100
                    """, this.readTemplateOptionResult("varDelimiter.txt"));
        }

        @Test
        public void testGenerateXlsxEvaluateFormulas() throws Exception {
            final FormulaCell count = this.generateCountFormula("evaluateFormulas.xlsx");
            Assertions.assertEquals(new FormulaCell("COUNTA(B2:B4)", true, 3.0), count);
        }

        @Test
        public void testGenerateXlsxNotEvaluateFormulas() throws Exception {
            final FormulaCell count = this.generateCountFormula("notEvaluateFormulas.xlsx", "-evaluateFormulas=false");
            Assertions.assertEquals("COUNTA(B2:B4)", count.formula());
            Assertions.assertFalse(count.hasCachedValue());
        }

        @Test
        public void testGenerateXlsxFastFormulaProcess() throws Exception {
            final FormulaCell count = this.generateCountFormula("fastFormulaProcess.xlsx", "-fastFormulaProcess=true");
            Assertions.assertEquals(new FormulaCell("COUNTA(B2:B4)", true, 3.0), count);
        }

        private String[] templateOptionArgs(final String template, final String result, final String... options) {
            return Stream.concat(Stream.of(
                                         "-srcType=csv"
                                         , "-src=" + RESOURCES_DIR + "/src/command/generate/template_option/items.csv"
                                         , "-encoding=UTF-8"
                                         , "-generateType=txt"
                                         , "-unit=table"
                                         , "-template=" + RESOURCES_DIR + "/workspace/resources/template/generate/template_option/" + template
                                         , "-templateParameterAttribute="
                                         , "-outputEncoding=UTF-8"
                                         , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/template_option/" + result)
                                 , Arrays.stream(options))
                         .toArray(String[]::new);
        }

        private String readTemplateOptionResult(final String result) throws IOException {
            return Files.readString(new File(this.getBaseDir() + "generate/template_option", result).toPath(), StandardCharsets.UTF_8)
                        .replace("\r\n", "\n");
        }

        /**
         * jx:eachの直下にCOUNTA(B2)を置いたテンプレートで出力し、数式のセルを返す
         */
        private FormulaCell generateCountFormula(final String result, final String... options) throws IOException {
            Generate.main(Stream.concat(Stream.of(
                                                "-srcType=csv"
                                                , "-src=" + RESOURCES_DIR + "/src/command/generate/template_option/items.csv"
                                                , "-encoding=UTF-8"
                                                , "-generateType=xlsx"
                                                , "-unit=table"
                                                , "-template=" + RESOURCES_DIR + "/workspace/resources/template/generate/formula/count.xlsx"
                                                , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/formula/" + result)
                                        , Arrays.stream(options))
                                .toArray(String[]::new));
            try (final XSSFWorkbook workbook = new XSSFWorkbook(new File(this.getBaseDir() + "generate/formula", result))) {
                final XSSFCell cell = workbook.getSheet("items").getRow(4).getCell(1);
                return new FormulaCell(cell.getCellFormula(), cell.getCTCell().isSetV(), cell.getNumericCellValue());
            } catch (final org.apache.poi.openxml4j.exceptions.InvalidFormatException e) {
                throw new IOException(e);
            }
        }

        private record FormulaCell(String formula, boolean hasCachedValue, double value) {
        }

        /**
         * src/command/generate/layout の Layout（3行）と Empty（0行）を、結果ファイル名に template 名と formulaProcess を付けて出力する
         */
        private void generateLayout(final String template, final String generateType, final boolean formulaProcess) {
            Generate.main(new String[]{
                    "-srcType=csv"
                    , "-src=" + RESOURCES_DIR + "/src/command/generate/layout"
                    , "-encoding=UTF-8"
                    , "-generateType=" + generateType
                    , "-unit=table"
                    , "-formulaProcess=" + formulaProcess
                    , "-template=" + RESOURCES_DIR + "/workspace/resources/template/generate/layout/" + template + "." + generateType
                    , "-resultPath=target/test-classes/yo/dbunitcli/application/generate/layout/" + template + "/$param.tableName$_" + formulaProcess + "." + generateType
            });
        }

        private String describeLayout(final String template, final String tableName, final String generateType, final boolean formulaProcess) throws IOException {
            final File file = new File(this.getBaseDir() + "generate/layout/" + template, tableName + "_" + formulaProcess + "." + generateType);
            try (final Workbook workbook = WorkbookFactory.create(file)) {
                final Sheet sheet = workbook.getSheetAt(0);
                final StringBuilder result = new StringBuilder();
                result.append("merged ").append(sheet.getMergedRegions().stream()
                                                     .map(CellRangeAddress::formatAsString)
                                                     .sorted()
                                                     .collect(Collectors.joining(","))).append("\n");
                final SheetConditionalFormatting formatting = sheet.getSheetConditionalFormatting();
                for (int i = 0; i < formatting.getNumConditionalFormattings(); i++) {
                    final ConditionalFormatting format = formatting.getConditionalFormattingAt(i);
                    result.append("cf ").append(Arrays.stream(format.getFormattingRanges())
                                                      .map(CellRangeAddress::formatAsString)
                                                      .collect(Collectors.joining(" ")))
                          .append(" ").append(format.getRule(0).getFormula1()).append("\n");
                }
                final DataFormatter formatter = new DataFormatter();
                for (final Row row : sheet) {
                    final String cells = Stream.iterate(0, i -> i < row.getLastCellNum(), i -> i + 1)
                                               .map(row::getCell)
                                               .filter(cell -> cell != null && cell.getCellType() != CellType.BLANK)
                                               .map(cell -> cell.getAddress() + "=" + formatter.formatCellValue(cell)
                                                       + ("General".equals(cell.getCellStyle().getDataFormatString()) ? "" : " [" + cell.getCellStyle().getDataFormatString() + "]"))
                                               .collect(Collectors.joining(" "));
                    if (!cells.isEmpty()) {
                        result.append(cells).append("\n");
                    }
                }
                return result.toString();
            }
        }

        protected String getResult() {
            return this.getBaseDir() + GenerateTest.subDirectory + "/result";
        }

        protected String getBaseDir() {
            return GenerateTest.baseDir;
        }

        private void assertConditionalFormat(final String fileName) throws IOException {
            try (final Workbook workbook = WorkbookFactory.create(new File(this.getBaseDir() + fileName))) {
                final Sheet sheet2 = workbook.getSheet("シート2");
                final SheetConditionalFormatting formatting = sheet2.getSheetConditionalFormatting();
                Assertions.assertEquals(List.of("D4:D8 F4:F8", "A4:C8", "E4:E8"), IntStream.range(0, formatting.getNumConditionalFormattings())
                                                                                           .mapToObj(i -> Arrays.stream(formatting.getConditionalFormattingAt(i).getFormattingRanges())
                                                                                                                .map(CellRangeAddress::formatAsString)
                                                                                                                .collect(Collectors.joining(" ")))
                                                                                           .toList());
            }
        }

    }

    @Nested
    class NoSystemPropertyTest extends GenerateTest.TestCase {
    }

    @Nested
    class AllSystemPropertyTest extends GenerateTest.TestCase {

        private static final String TOP_DIR = TEMP_DIR + "/all/";

        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(GenerateTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TOP_DIR + "base");
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TOP_DIR + "result");
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TOP_DIR + "dataset");
            System.setProperties(newProperty);
            GenerateTest.clean(TOP_DIR);
            GenerateTest.copy(RESOURCES_DIR + "/workspace", TOP_DIR + "base/" + RESOURCES_DIR + "/workspace");
            GenerateTest.copy(RESOURCES_DIR + "/src", TOP_DIR + "dataset/" + RESOURCES_DIR + "/src");
            GenerateTest.copy(RESOURCES_DIR + "/expect", TOP_DIR + "dataset/" + RESOURCES_DIR + "/expect");
        }

        protected String getBaseDir() {
            return GenerateTest.baseDir.replace("/target/", "/" + TOP_DIR + "result/target/");
        }
    }

    @Nested
    class ChangeWorkSpaceTest extends GenerateTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(GenerateTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TEMP_DIR + "/base");
            System.setProperties(newProperty);
            GenerateTest.clean(TEMP_DIR + "/base");
            GenerateTest.copy(RESOURCES_DIR, TEMP_DIR + "/base/" + RESOURCES_DIR);
        }

        @Override
        protected String getBaseDir() {
            return super.getBaseDir().replace("/target/", "/" + TEMP_DIR + "/base/target/");
        }
    }

    @Nested
    class ChangeResultBaseTest extends GenerateTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(GenerateTest.backup);
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TEMP_DIR + "/result");
            System.setProperties(newProperty);
            GenerateTest.clean(TEMP_DIR + "/result");
        }

        @Override
        protected String getBaseDir() {
            return super.getBaseDir().replace("/target/", "/" + TEMP_DIR + "/result/target/");
        }
    }

    @Nested
    class ChangeDataSetBaseTest extends GenerateTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(GenerateTest.backup);
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TEMP_DIR + "/dataset");
            System.setProperties(newProperty);
            GenerateTest.clean(TEMP_DIR + "/dataset");
            GenerateTest.copy(RESOURCES_DIR + "/src", TEMP_DIR + "/dataset/" + RESOURCES_DIR + "/src");
        }

    }


    private static void generateMetaDataTemplate(final String resultDir) {
        Generate.main(new String[]{
                "-generateType=xlsxTemplate"
                , "-templateType=metadata"
                , "-resultPath=" + resultDir + "/metadataTemplate.xlsx"
        });
    }

    private static void createPersonTable(final java.sql.Connection conn) throws java.sql.SQLException {
        try (final java.sql.Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS PERSON");
            st.execute("CREATE TABLE PERSON (ID INT NOT NULL, NAME VARCHAR(50) NOT NULL, MEMO VARCHAR(100)"
                    + ", CONSTRAINT PK_PERSON PRIMARY KEY (ID))");
            st.execute("COMMENT ON TABLE PERSON IS 'people table'");
            st.execute("COMMENT ON COLUMN PERSON.NAME IS 'person name'");
        }
    }

    private static java.util.List<java.util.List<String>> readSheet(final File file) throws IOException {
        final org.apache.poi.ss.usermodel.DataFormatter formatter = new org.apache.poi.ss.usermodel.DataFormatter();
        try (final Workbook workbook = WorkbookFactory.create(file)) {
            final Sheet sheet = workbook.getSheetAt(0);
            return java.util.stream.IntStream.rangeClosed(0, sheet.getLastRowNum())
                    .mapToObj(sheet::getRow)
                    .map(row -> row == null ? java.util.List.<String>of()
                            : java.util.stream.StreamSupport.stream(row.spliterator(), false).map(formatter::formatCellValue).toList())
                    .toList();
        }
    }
}
