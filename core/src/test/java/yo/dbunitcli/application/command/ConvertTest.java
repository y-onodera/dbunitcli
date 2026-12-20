package yo.dbunitcli.application.command;

import org.apache.tools.ant.Project;
import org.apache.tools.ant.taskdefs.Copy;
import org.apache.tools.ant.taskdefs.Delete;
import org.apache.tools.ant.types.FileSet;
import org.dbunit.dataset.Column;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.ITable;
import org.junit.jupiter.api.*;
import yo.dbunitcli.application.json.FromJsonXlsxSchemaBuilder;
import yo.dbunitcli.application.command.Compare;
import yo.dbunitcli.dataset.ComparableDataSet;
import yo.dbunitcli.dataset.ComparableDataSetParam;
import yo.dbunitcli.dataset.ComparableTable;
import yo.dbunitcli.dataset.DataSourceType;
import yo.dbunitcli.dataset.producer.ComparableCsvDataSetProducer;
import yo.dbunitcli.dataset.producer.ComparableXlsDataSetProducer;
import yo.dbunitcli.dataset.producer.ComparableXlsxDataSetProducer;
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
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class ConvertTest {

    private static final Project PROJECT = new Project();
    private static final Properties backup = new Properties();
    private static final String PARAMETER_DIR = "src/test/resources/yo/dbunitcli/application/workspace/option";
    private static final String RESOURCES_DIR = "src/test/resources/yo/dbunitcli/application";
    private static final String TEMP_DIR = "target/test-temp/convert";
    private static final String ENV_FILE = "src/test/resources/yo/dbunitcli/application/workspace/resources/env/test.properties";

    private static String testResourceDir;
    private static String baseDir;

    private static String[] getColumnNames(final ITable split1) throws DataSetException {
        return Arrays.stream(split1.getTableMetaData().getColumns())
                .map(Column::getColumnName)
                .toArray(String[]::new);
    }

    private static List<String> keys(final ITable table) {
        return IntStream.range(0, table.getRowCount())
                        .mapToObj(row -> {
                            try {
                                return String.valueOf(table.getValue(row, "key"));
                            } catch (final DataSetException e) {
                                throw new AssertionError(e);
                            }
                        })
                        .toList();
    }

    private static long distinctKeys(final ITable table) {
        return ConvertTest.keys(table).stream().distinct().count();
    }

    private static void copy(final String from, final String to) {
        final Copy copy = new Copy();
        copy.setProject(ConvertTest.PROJECT);
        final FileSet src = new FileSet();
        src.setDir(new File(from));
        copy.addFileset(src);
        copy.setTodir(new File(to));
        copy.execute();
    }

    private static void clean(final String target) {
        final Delete delete = new Delete();
        delete.setProject(ConvertTest.PROJECT);
        delete.setDir(new File(target));
        delete.execute();
    }

    @BeforeAll
    public static void setUp() throws UnsupportedEncodingException {
        ConvertTest.baseDir = URLDecoder.decode(Objects.requireNonNull(ConvertTest.class.getResource(".")).getPath(), StandardCharsets.UTF_8);
        ConvertTest.testResourceDir = ConvertTest.baseDir.replace("target/test-classes", "src/test/resources").replace("/application/command/", "/application/workspace/option/");
        ConvertTest.PROJECT.setName("convertTest");
        ConvertTest.PROJECT.setBaseDir(new File("."));
        ConvertTest.PROJECT.setProperty("java.io.tmpdir", System.getProperty("java.io.tmpdir"));
        ConvertTest.backup.putAll(System.getProperties());
    }

    abstract static class TestCase {

        ComparableDataSet loadXlsx(final String resultDir) {
            return new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(new File(this.getBaseDir() + resultDir))
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
        }
        @AfterAll
        static void restore() {
            System.setProperties(backup);
        }

        @Test
        public void testFromRegexToXlsx() {
            Convert.main(this.getArgs("/convert/paramConvertRegexToXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/regex2xlsx/result/regexToXlsx/paramConvertRegexToXlsx.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("dirty", actual.getTableNames()[0]);
        }

        @Test
        public void testNoSetting() {
            Convert.main(this.getArgs("/convert/paramConvertRegexToXlsxNoSetting.txt"));
            final File src = new File(this.getBaseDir() + "/convert/regex2xlsx/result/regexToXlsxNoSetting/paramConvertRegexToXlsxNoSetting.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("dirty", actual.getTableNames()[0]);
        }

        @Test
        public void testFromCsvToXlsx() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xlsx/result/paramConvertCsvToXlsx.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .build()).loadDataSet();
            Assertions.assertEquals(2, actual.getTableNames().length);
            Assertions.assertEquals("multi1", actual.getTableNames()[0]);
            Assertions.assertEquals("multi2", actual.getTableNames()[1]);
        }

        @Test
        public void testFromCsvToCsvWithoutHeader() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToCsvWithoutHeader.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xlsx/result_without_header/csvToCsvWithoutHeader/multi1.csv");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setHeaderName("key,col1,col2,col3")
                            .setEncoding("MS932")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("multi1", actual.getTableNames()[0]);
            final ComparableTable multi1 = actual.getTable("multi1");
            Assertions.assertEquals(3, multi1.rows().size());
        }

        @Test
        public void testFromCsvInputCrlfToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputCrlfToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1","col2"
                    "1","a","b"
                    "2","multi
                    line","c"
                    """, this.readResult("csv_input/crlf/crlf.csv"));
        }

        @Test
        public void testFromCsvInputCrToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputCrToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1","col2"
                    "1","a","b"
                    "2","multi
                    line","c"
                    """, this.readResult("csv_input/cr/cr.csv"));
        }

        @Test
        public void testFromCsvInputHeaderOnlyToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputHeaderOnlyToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1","col2"
                    """, this.readResult("csv_input/header_only/header_only.csv"));
        }

        @Test
        public void testFromCsvInputValuesToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputValuesToCsv.txt"));
            Assertions.assertEquals("""
                    "key","decimal","negative","zero","date"
                    "1","1.50","-3","007","2026/01/02"
                    "2","0.0","-0.5","000","2026-12-31"
                    """, this.readResult("csv_input/values/values.csv"));
        }

        @Test
        public void testFromCsvInputBomToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputBomToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1"
                    "1","あ"
                    """, this.readResult("csv_input/bom/bom.csv"));
        }

        @Test
        public void testFromCsvInputUtf16ToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputUtf16ToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1"
                    "1","あ"
                    """, this.readResult("csv_input/utf16/utf16.csv"));
        }

        @Test
        public void testFromCsvInputSpaceToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputSpaceToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1","col2","col3","col4"
                    "1"," a b ","  ","x","  "
                    "2","\t","q","c\t"," y "
                    """, this.readResult("csv_input/space/space.csv"));
        }

        @Test
        public void testFromCsvInputEmptyWithHeaderToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputEmptyWithHeaderToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1","col2"
                    """, this.readResult("csv_input/emptyWithHeader/empty.csv"));
        }

        @Test
        public void testFromCsvInputEmptyToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertCsvInputEmptyToCsv.txt"));
            Assertions.assertFalse(new File(this.getBaseDir() + "/convert/csv_input/empty/empty.csv").exists());
        }

        @Test
        public void testFromRegexEmptyWithHeaderToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertRegexEmptyWithHeaderToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1","col2"
                    """, this.readResult("regex2csv/emptyWithHeader/empty.csv"));
        }

        @Test
        public void testFromFixedEmptyToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertFixedEmptyToCsv.txt"));
            Assertions.assertEquals("""
                    "key","col1","col2"
                    """, this.readResult("fixed2csv/empty/empty.csv"));
        }

        @Test
        public void testFromXlsxCellValuesToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsxCellValuesToCsv.txt"));
            Assertions.assertEquals("""
                    "key","decimal","float_error","rounded","bool","error","integer","text_number","blank"
                    "1","1.5","0.3","1.23","TRUE","#DIV/0!","10","007",""
                    "2","-0.25","3.3","2.50","FALSE","#N/A","0","abc",""
                    """, this.readResult("xlsx2csv/cell_values/cell_values.csv"));
        }

        @Test
        public void testFromXlsCellValuesToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsCellValuesToCsv.txt"));
            Assertions.assertEquals("""
                    "key","decimal","float_error","rounded","bool","error","integer","text_number","blank"
                    "1","1.5","0.3","1.23","TRUE","#DIV/0!","10","007",""
                    "2","-0.25","3.3","2.50","FALSE","#N/A","0","abc",""
                    """, this.readResult("xls2csv/cell_values/cell_values.csv"));
        }

        // 出力の行区切りはOSの改行コードになるため、CRLFだけLFにそろえて比較する（単独のCRは残して入力のCRが分割されたことを確かめる）
        private String readResult(final String path) throws Exception {
            return Files.readString(new File(this.getBaseDir() + "/convert", path).toPath(), StandardCharsets.UTF_8)
                    .replace("\r\n", "\n");
        }

        @Test
        public void testFromCsvToXlsxWithoutHeader() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToXlsxWithoutHeader.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xlsx/result_without_header/csvToXlsxWithoutHeader/paramConvertCsvToXlsxWithoutHeader.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setXlsxSchema(new FromJsonXlsxSchemaBuilder().build("""
                                    {
                                      "rows": [
                                        {
                                          "tableName": "マルチ1",
                                          "sheetName": "multi1",
                                          "header": [
                                            "キー",
                                            "項目1",
                                            "項目2",
                                            "項目3"
                                          ],
                                          "dataStart": 0,
                                          "columnIndex": [
                                            0,
                                            1,
                                            2,
                                            3
                                          ],
                                          "breakKey": [
                                            "キー"
                                          ]
                                        }
                                      ]
                                    }
                                    """)).build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("マルチ1", actual.getTableNames()[0]);
        }

        @Test
        public void testFromCsvToXlsWithoutHeader() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToXlsWithoutHeader.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xlsx/result_without_header/csvToXlsWithoutHeader/paramConvertCsvToXlsWithoutHeader.xls");
            final ComparableDataSet actual = new ComparableXlsDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setXlsxSchema(new FromJsonXlsxSchemaBuilder().build("""
                                    {
                                      "rows": [
                                        {
                                          "tableName": "マルチ1",
                                          "sheetName": "multi1",
                                          "header": [
                                            "キー",
                                            "項目1",
                                            "項目2",
                                            "項目3"
                                          ],
                                          "dataStart": 0,
                                          "columnIndex": [
                                            0,
                                            1,
                                            2,
                                            3
                                          ],
                                          "breakKey": [
                                            "キー"
                                          ]
                                        }
                                      ]
                                    }
                                    """)).build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("マルチ1", actual.getTableNames()[0]);
        }

        @Test
        public void testFromCsvIgnoreQuoteToXlsx() {
            Convert.main(this.getArgs("/convert/paramConvertCsvIgnoreQuotedToXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xlsx/quoted/result/paramConvertCsvIgnoreQuotedToXlsx.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            final ComparableTable table = actual.getTable("quoted");
            Assertions.assertEquals(3, table.getRowCount());
            Assertions.assertEquals("\"1\"", table.getValue(0, "\"key\""));
            Assertions.assertEquals("\"\"2\"\"", table.getValue(0, "\"column1\""));
            Assertions.assertEquals("\"3\"", table.getValue(0, "\"column2\""));
            Assertions.assertEquals("\"4\"", table.getValue(0, "\"column3\""));
        }

        @Test
        public void testFromCsvToMultiXlsx() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToMultiXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xlsx/resultmultixlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.xlsx)
                            .setSrc(src)
                            .build()).loadDataSet();
            Assertions.assertEquals(2, actual.getTableNames().length);
            Assertions.assertEquals("multi1", actual.getTableNames()[0]);
            Assertions.assertEquals("multi2", actual.getTableNames()[1]);
        }

        @Test
        public void testFromCsvToMultiXls() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToMultiXls.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xls/resultmultixls");
            final ComparableDataSet actual = new ComparableXlsDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.xls)
                            .setSrc(src)
                            .build()).loadDataSet();
            Assertions.assertEquals(2, actual.getTableNames().length);
            Assertions.assertEquals("multi1", actual.getTableNames()[0]);
            Assertions.assertEquals("multi2", actual.getTableNames()[1]);
        }

        @Test
        public void testFromFixedFileToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertFixedFileToCsv.txt"));
            final File src = new File(this.getBaseDir() + "/convert/fixed2csv/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("固定長ファイル", actual.getTableNames()[0]);
            final ComparableTable table = actual.getTable("固定長ファイル");
            Assertions.assertEquals(4, table.getRowCount());
            Assertions.assertEquals("a1a", table.getValue(0, "半角"));
            Assertions.assertEquals("a  ", table.getValue(1, "半角"));
            Assertions.assertEquals("   ", table.getValue(2, "半角"));
            Assertions.assertEquals("   ", table.getValue(3, "半角"));
            Assertions.assertEquals("123                                               ", table.getValue(0, "数値"));
            Assertions.assertEquals("                                                  ", table.getValue(1, "数値"));
            Assertions.assertEquals("123                                               ", table.getValue(2, "数値"));
            Assertions.assertEquals("                                                  ", table.getValue(3, "数値"));
            Assertions.assertEquals("あさぼらけ", table.getValue(0, "全角"));
            Assertions.assertEquals("      有明の", table.getValue(1, "全角"));
            Assertions.assertEquals("              1", table.getValue(2, "全角"));
            Assertions.assertEquals("         月と", table.getValue(3, "全角"));
        }

        @Test
        public void testEnvReplaceCsvqToCsv() throws Throwable {
            this.withEnv(() -> Convert.main(this.getArgs("/convert/paramConvertEnvCsvqToCsv.txt")));
            Assertions.assertEquals("""
                    "ID","NAME"
                    "1","a"
                    """, this.readResult("env/csvq/items.csv"));
        }

        @Test
        public void testEnvReplaceToMultiXlsx() throws Throwable {
            this.withEnv(() -> Convert.main(this.getArgs("/convert/paramConvertEnvToMultiXlsx.txt")));
            Assertions.assertEquals(List.of("multi1.xlsx", "multi2.xlsx")
                    , Arrays.stream(Objects.requireNonNull(new File(this.getBaseDir() + "/convert/env/multixlsx").list())).sorted().toList());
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
        public void testFromCsvqToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertCsvqToCsv.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csvq2csv/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("Shift-Jis")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("joinQuery", actual.getTableNames()[0]);
            final ComparableTable result = actual.getTable("joinQuery");
            Assertions.assertEquals(3, result.getRowCount());
            Assertions.assertEquals(7, result.getNumberOfColumns());
            Assertions.assertEquals("3", result.getValue(0, "KEYCOLUMN"));
            Assertions.assertEquals("", result.getValue(0, "COLUMN1"));
            Assertions.assertEquals("", result.getValue(0, "COLUMN2"));
            Assertions.assertEquals("", result.getValue(0, "COLUMN3"));
            Assertions.assertEquals("", result.getValue(0, "COLUMNA"));
            Assertions.assertEquals("", result.getValue(0, "COLUMNB"));
            Assertions.assertEquals("", result.getValue(0, "COLUMNC"));
            Assertions.assertEquals("2", result.getValue(1, "KEYCOLUMN"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(1, "COLUMN1"));
            Assertions.assertEquals("test", result.getValue(1, "COLUMN2"));
            Assertions.assertEquals("5", result.getValue(1, "COLUMN3"));
            Assertions.assertEquals("あ\nいうえ", result.getValue(1, "COLUMNA"));
            Assertions.assertEquals("test", result.getValue(1, "COLUMNB"));
            Assertions.assertEquals("5", result.getValue(1, "COLUMNC"));
            Assertions.assertEquals("1", result.getValue(2, "KEYCOLUMN"));
            Assertions.assertEquals("2", result.getValue(2, "COLUMN1"));
            Assertions.assertEquals("3", result.getValue(2, "COLUMN2"));
            Assertions.assertEquals("4", result.getValue(2, "COLUMN3"));
            Assertions.assertEquals("2", result.getValue(2, "COLUMNA"));
            Assertions.assertEquals("3", result.getValue(2, "COLUMNB"));
            Assertions.assertEquals("4", result.getValue(2, "COLUMNC"));
        }

        @Test
        public void testFromCsvqWithHeaderToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertCsvqWithHeaderToCsv.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csvq-with-header-2csv/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("Shift-Jis")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("joinQuery", actual.getTableNames()[0]);
            final ComparableTable result = actual.getTable("joinQuery");
            Assertions.assertEquals(3, result.getRowCount());
            Assertions.assertEquals(7, result.getNumberOfColumns());
            Assertions.assertEquals("3", result.getValue(0, "(key)"));
            Assertions.assertEquals("", result.getValue(0, "col1"));
            Assertions.assertEquals("", result.getValue(0, "col2"));
            Assertions.assertEquals("", result.getValue(0, "(col3)"));
            Assertions.assertEquals("", result.getValue(0, "\"A\""));
            Assertions.assertEquals("", result.getValue(0, "b"));
            Assertions.assertEquals("", result.getValue(0, "c"));
            Assertions.assertEquals("2", result.getValue(1, "(key)"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(1, "col1"));
            Assertions.assertEquals("test", result.getValue(1, "col2"));
            Assertions.assertEquals("5", result.getValue(1, "(col3)"));
            Assertions.assertEquals("あ\nいうえ", result.getValue(1, "\"A\""));
            Assertions.assertEquals("test", result.getValue(1, "b"));
            Assertions.assertEquals("5", result.getValue(1, "c"));
            Assertions.assertEquals("1", result.getValue(2, "(key)"));
            Assertions.assertEquals("2", result.getValue(2, "col1"));
            Assertions.assertEquals("3", result.getValue(2, "col2"));
            Assertions.assertEquals("4", result.getValue(2, "(col3)"));
            Assertions.assertEquals("2", result.getValue(2, "\"A\""));
            Assertions.assertEquals("3", result.getValue(2, "b"));
            Assertions.assertEquals("4", result.getValue(2, "c"));
        }

        @Test
        public void testFromXlsxWithSchemaUsePatternToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertXlsxWithSchemaUsePatternToCsv.txt"));
        }

        @Test
        public void testFromXlsxWithSchemaToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertXlsxWithSchemaToCsv.txt"));
            final File src = new File(this.getBaseDir() + "convert/xlsxwithschema2csv/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("Shift-Jis")
                            .build()).loadDataSet();
            Assertions.assertEquals(4, actual.getTableNames().length);
            Assertions.assertEquals("テーブル一覧", actual.getTableNames()[0]);
            Assertions.assertEquals("ユーザマスタ", actual.getTableNames()[1]);
            Assertions.assertEquals("ユーザマスタ概要", actual.getTableNames()[2]);
            Assertions.assertEquals("業務ドメイン", actual.getTableNames()[3]);
        }

        @Test
        public void testFromXlsWithSchemaToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertXlsWithSchemaToCsv.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xlswithschema2csv/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("Shift-Jis")
                            .build()).loadDataSet();
            Assertions.assertEquals(4, actual.getTableNames().length);
            Assertions.assertEquals("テーブル一覧", actual.getTableNames()[0]);
            Assertions.assertEquals("ユーザマスタ", actual.getTableNames()[1]);
            Assertions.assertEquals("ユーザマスタ概要", actual.getTableNames()[2]);
            Assertions.assertEquals("業務ドメイン", actual.getTableNames()[3]);
        }

        @Test
        public void testTableNameMap() {
            Convert.main(this.getArgs("/convert/paramConvertMultiCsvTableNameMap.txt"));
            final File src = new File(this.getBaseDir() + "/convert/tablenamemap/result/paramConvertMultiCsvTableNameMap.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            final ComparableTable merged = actual.getTable("merge");
            Assertions.assertEquals(4, merged.getNumberOfColumns());
            Assertions.assertEquals(6, merged.getRowCount());
            Assertions.assertEquals("1", merged.getValue(0, "key"));
            Assertions.assertEquals("2", merged.getValue(0, "columna"));
            Assertions.assertEquals("2", merged.getValue(1, "key"));
            Assertions.assertEquals("test", merged.getValue(1, "columnb"));
            Assertions.assertEquals("3", merged.getValue(2, "key"));
            Assertions.assertEquals("10", merged.getValue(3, "key"));
            Assertions.assertEquals("column3:4", merged.getValue(3, "columnc"));
            Assertions.assertEquals("20", merged.getValue(4, "key"));
            Assertions.assertEquals("30", merged.getValue(5, "key"));
        }

        @Test
        public void testTableNameMapNoSortToCsv() {
            Convert.main(this.getArgs("/convert/paramConvertMultiCsvTableNameMapNoSortToCsv.txt"));
            final File src = new File(this.getBaseDir() + "/convert/tablenamemap/NoSortCsv/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            final ComparableTable merged = actual.getTable("merge");
            Assertions.assertEquals(4, merged.getNumberOfColumns());
            Assertions.assertEquals(6, merged.getRowCount());
            Assertions.assertEquals("10", merged.getValue(0, "key"));
            Assertions.assertEquals("column3:4", merged.getValue(0, "columnc"));
            Assertions.assertEquals("20", merged.getValue(1, "key"));
            Assertions.assertEquals("30", merged.getValue(2, "key"));
            Assertions.assertEquals("1", merged.getValue(3, "key"));
            Assertions.assertEquals("2", merged.getValue(3, "columna"));
            Assertions.assertEquals("2", merged.getValue(4, "key"));
            Assertions.assertEquals("test", merged.getValue(4, "columnb"));
            Assertions.assertEquals("3", merged.getValue(5, "key"));
        }

        @Test
        public void testTableNameMapNoSortToXls() {
            Convert.main(this.getArgs("/convert/paramConvertMultiCsvTableNameMapNoSortToXls.txt"));
            final File src = new File(this.getBaseDir() + "/convert/tablenamemap/NoSortXls/result");
            final ComparableDataSet actual = new ComparableXlsDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xls)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            final ComparableTable merged = actual.getTable("merge");
            Assertions.assertEquals(4, merged.getNumberOfColumns());
            Assertions.assertEquals(6, merged.getRowCount());
            Assertions.assertEquals("10", merged.getValue(0, "key"));
            Assertions.assertEquals("column3:4", merged.getValue(0, "columnc"));
            Assertions.assertEquals("20", merged.getValue(1, "key"));
            Assertions.assertEquals("30", merged.getValue(2, "key"));
            Assertions.assertEquals("1", merged.getValue(3, "key"));
            Assertions.assertEquals("2", merged.getValue(3, "columna"));
            Assertions.assertEquals("2", merged.getValue(4, "key"));
            Assertions.assertEquals("test", merged.getValue(4, "columnb"));
            Assertions.assertEquals("3", merged.getValue(5, "key"));
        }

        @Test
        public void testTableNameMapNoSortToXlsx() {
            Convert.main(this.getArgs("/convert/paramConvertMultiCsvTableNameMapNoSortToXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/tablenamemap/NoSortXlsx/result");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            final ComparableTable merged = actual.getTable("merge");
            Assertions.assertEquals(4, merged.getNumberOfColumns());
            Assertions.assertEquals(6, merged.getRowCount());
            Assertions.assertEquals("10", merged.getValue(0, "key"));
            Assertions.assertEquals("column3:4", merged.getValue(0, "columnc"));
            Assertions.assertEquals("20", merged.getValue(1, "key"));
            Assertions.assertEquals("30", merged.getValue(2, "key"));
            Assertions.assertEquals("1", merged.getValue(3, "key"));
            Assertions.assertEquals("2", merged.getValue(3, "columna"));
            Assertions.assertEquals("2", merged.getValue(4, "key"));
            Assertions.assertEquals("test", merged.getValue(4, "columnb"));
            Assertions.assertEquals("3", merged.getValue(5, "key"));
        }

        @Test
        public void testTableNameMapNoSortToXlsPerTable() {
            Convert.main(this.getArgs("/convert/paramConvertMultiCsvTableNameMapNoSortToXlsPerTable.txt"));
            final File src = new File(this.getBaseDir() + "/convert/tablenamemap/NoSortXlsBook/result");
            final ComparableDataSet actual = new ComparableXlsDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xls)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            final ComparableTable merged = actual.getTable("merge");
            Assertions.assertEquals(4, merged.getNumberOfColumns());
            Assertions.assertEquals(6, merged.getRowCount());
            Assertions.assertEquals("10", merged.getValue(0, "key"));
            Assertions.assertEquals("column3:4", merged.getValue(0, "columnc"));
            Assertions.assertEquals("20", merged.getValue(1, "key"));
            Assertions.assertEquals("30", merged.getValue(2, "key"));
            Assertions.assertEquals("1", merged.getValue(3, "key"));
            Assertions.assertEquals("2", merged.getValue(3, "columna"));
            Assertions.assertEquals("2", merged.getValue(4, "key"));
            Assertions.assertEquals("test", merged.getValue(4, "columnb"));
            Assertions.assertEquals("3", merged.getValue(5, "key"));
        }

        @Test
        public void testTableNameMapNoSortToXlsxPerTable() {
            Convert.main(this.getArgs("/convert/paramConvertMultiCsvTableNameMapNoSortToXlsxPerTable.txt"));
            final File src = new File(this.getBaseDir() + "/convert/tablenamemap/NoSortXlsxBook/result");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            final ComparableTable merged = actual.getTable("merge");
            Assertions.assertEquals(4, merged.getNumberOfColumns());
            Assertions.assertEquals(6, merged.getRowCount());
            Assertions.assertEquals("10", merged.getValue(0, "key"));
            Assertions.assertEquals("column3:4", merged.getValue(0, "columnc"));
            Assertions.assertEquals("20", merged.getValue(1, "key"));
            Assertions.assertEquals("30", merged.getValue(2, "key"));
            Assertions.assertEquals("1", merged.getValue(3, "key"));
            Assertions.assertEquals("2", merged.getValue(3, "columna"));
            Assertions.assertEquals("2", merged.getValue(4, "key"));
            Assertions.assertEquals("test", merged.getValue(4, "columnb"));
            Assertions.assertEquals("3", merged.getValue(5, "key"));
        }

        @Test
        public void testFromCsvToSplitMultiXlsx() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvSplitMultiXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/split/result");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            Assertions.assertEquals(8, actual.getTableNames().length);
            final ITable split1 = actual.getTables()[0];
            Assertions.assertEquals("0000_multi1", split1.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "column1", "column2", "column3"}, ConvertTest.getColumnNames(split1));
            Assertions.assertEquals(2, split1.getRowCount());
            Assertions.assertEquals("1", split1.getValue(0, "key"));
            Assertions.assertEquals("2", split1.getValue(1, "key"));
            final ITable split2 = actual.getTables()[1];
            Assertions.assertEquals("0000_multi2", split2.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "columna", "columnb", "columnc"}, ConvertTest.getColumnNames(split2));
            Assertions.assertEquals(2, split2.getRowCount());
            Assertions.assertEquals("1", split2.getValue(0, "key"));
            Assertions.assertEquals("2", split2.getValue(1, "key"));
            final ITable split3 = actual.getTables()[2];
            Assertions.assertEquals("0000_rename", split3.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "column1", "column2", "column3"}, ConvertTest.getColumnNames(split3));
            Assertions.assertEquals(2, split3.getRowCount());
            Assertions.assertEquals("1", split3.getValue(0, "key"));
            Assertions.assertEquals("2", split3.getValue(1, "key"));
            final ITable split4 = actual.getTables()[3];
            Assertions.assertEquals("0001_rename", split4.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "column1", "column2", "column3"}, ConvertTest.getColumnNames(split4));
            Assertions.assertEquals(1, split4.getRowCount());
            Assertions.assertEquals("3", split4.getValue(0, "key"));
            final ITable split5 = actual.getTables()[4];
            Assertions.assertEquals("multi1_00", split5.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "column1", "column2", "column3"}, ConvertTest.getColumnNames(split5));
            Assertions.assertEquals(1, split5.getRowCount());
            Assertions.assertEquals("2", split5.getValue(0, "key"));
            final ITable split6 = actual.getTables()[5];
            Assertions.assertEquals("multi1_01", split6.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "column1", "column2", "column3"}, ConvertTest.getColumnNames(split6));
            Assertions.assertEquals(1, split6.getRowCount());
            Assertions.assertEquals("3", split6.getValue(0, "key"));
            final ITable split7 = actual.getTables()[6];
            Assertions.assertEquals("multi2_00", split7.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "columna", "columnb", "columnc"}, ConvertTest.getColumnNames(split7));
            Assertions.assertEquals(1, split7.getRowCount());
            Assertions.assertEquals("2", split7.getValue(0, "key"));
            final ITable split8 = actual.getTables()[7];
            Assertions.assertEquals("multi2_01", split8.getTableMetaData().getTableName());
            Assertions.assertArrayEquals(new String[]{"key", "columna", "columnb", "columnc"}, ConvertTest.getColumnNames(split8));
            Assertions.assertEquals(1, split8.getRowCount());
            Assertions.assertEquals("3", split8.getValue(0, "key"));
        }

        @Test
        public void testFromCsvToSplitByColumnMultiXlsx() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvSplitByColumnMultiXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/split/keysplit_result");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            Assertions.assertEquals(3, actual.getTableNames().length);
            final ITable split1 = actual.getTables()[0];
            Assertions.assertEquals("0000_break_key1", split1.getTableMetaData().getTableName());
            Assertions.assertEquals(4, split1.getRowCount());
            Assertions.assertEquals("1", split1.getValue(0, "key1"));
            Assertions.assertEquals("4", split1.getValue(0, "key2"));
            Assertions.assertEquals("number", split1.getValue(0, "col1"));
            Assertions.assertEquals("2", split1.getValue(1, "key1"));
            Assertions.assertEquals("3", split1.getValue(1, "key2"));
            Assertions.assertEquals("number", split1.getValue(1, "col1"));
            Assertions.assertEquals("A", split1.getValue(2, "key1"));
            Assertions.assertEquals("1", split1.getValue(2, "key2"));
            Assertions.assertEquals("test", split1.getValue(2, "col1"));
            Assertions.assertEquals("A", split1.getValue(3, "key1"));
            Assertions.assertEquals("2", split1.getValue(3, "key2"));
            Assertions.assertEquals("test", split1.getValue(3, "col1"));
            final ITable split2 = actual.getTables()[1];
            Assertions.assertEquals("0001_break_key1", split2.getTableMetaData().getTableName());
            Assertions.assertEquals("A", split2.getValue(0, "key1"));
            Assertions.assertEquals("3", split2.getValue(0, "key2"));
            Assertions.assertEquals("test3", split2.getValue(0, "col1"));
            Assertions.assertEquals("B", split2.getValue(1, "key1"));
            Assertions.assertEquals("3", split2.getValue(1, "key2"));
            Assertions.assertEquals("", split2.getValue(1, "col1"));
            Assertions.assertEquals("B", split2.getValue(2, "key1"));
            Assertions.assertEquals("4", split2.getValue(2, "key2"));
            Assertions.assertEquals("", split2.getValue(2, "col1"));
            Assertions.assertEquals("C", split2.getValue(3, "key1"));
            Assertions.assertEquals("10", split2.getValue(3, "key2"));
            Assertions.assertEquals("", split2.getValue(3, "col1"));
            final ITable split3 = actual.getTables()[2];
            Assertions.assertEquals("0002_break_key1", split3.getTableMetaData().getTableName());
            Assertions.assertEquals(1, split3.getRowCount());
            Assertions.assertEquals("あ", split3.getValue(0, "key1"));
            Assertions.assertEquals("3", split3.getValue(0, "key2"));
            Assertions.assertEquals("", split3.getValue(0, "col1"));
        }

        /**
         * orderが無ければ行を保持せずに分割する。1行目のキーは分割の区切りに数えない（order有りと同じ数え方）
         */
        @Test
        public void testFromCsvToSplitByColumnWithoutOrderMultiXlsx() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvSplitByColumnNoOrderMultiXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/split/keysplit_noorder_result");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            Assertions.assertArrayEquals(new String[]{"0000_break_key1", "0001_break_key1", "0002_break_key1"}, actual.getTableNames());
            final ITable split1 = actual.getTables()[0];
            Assertions.assertEquals(4, split1.getRowCount());
            Assertions.assertEquals("A", split1.getValue(0, "key1"));
            Assertions.assertEquals("2", split1.getValue(0, "key2"));
            Assertions.assertEquals("A", split1.getValue(3, "key1"));
            Assertions.assertEquals("3", split1.getValue(3, "key2"));
            final ITable split2 = actual.getTables()[1];
            Assertions.assertEquals(4, split2.getRowCount());
            Assertions.assertEquals("B", split2.getValue(0, "key1"));
            Assertions.assertEquals("1", split2.getValue(3, "key1"));
            final ITable split3 = actual.getTables()[2];
            Assertions.assertEquals(1, split3.getRowCount());
            Assertions.assertEquals("2", split3.getValue(0, "key1"));
        }

        /**
         * 複数のソースを同じテーブルに分割する場合、行を流しながら分割してもソースをまたいで数え続ける（ソースの読込順は決まらない）
         */
        @Test
        public void testFromCsvToSplitMultiSourceXlsx() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvSplitMultiSourceXlsx.txt"));
            final ComparableDataSet actual = this.loadXlsx("/convert/split/stream_multisource_result");
            Assertions.assertArrayEquals(new String[]{"k_00", "k_01", "t_00", "t_01", "t_02"}, actual.getTableNames());
            Assertions.assertEquals(List.of(2L, 2L), Stream.of("k_00", "k_01").map(it -> ConvertTest.distinctKeys(actual.getTable(it))).toList());
            Assertions.assertEquals(List.of(2, 2, 2), Stream.of("t_00", "t_01", "t_02").map(it -> actual.getTable(it).getRowCount()).toList());
        }

        /**
         * 行を保持して並べ替えてから分割する場合も、ソースをまたいでまとめてから分割する
         */
        @Test
        public void testFromCsvToSplitMultiSourceWithOrderXlsx() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvSplitMultiSourceOrderXlsx.txt"));
            final ComparableDataSet actual = this.loadXlsx("/convert/split/order_multisource_result");
            Assertions.assertArrayEquals(new String[]{"k_00", "k_01", "t_00", "t_01", "t_02"}, actual.getTableNames());
            Assertions.assertEquals(List.of("1", "1", "2"), ConvertTest.keys(actual.getTable("k_00")));
            Assertions.assertEquals(List.of("3", "4"), ConvertTest.keys(actual.getTable("k_01")));
            Assertions.assertEquals(List.of("1", "2"), ConvertTest.keys(actual.getTable("t_00")));
            Assertions.assertEquals(List.of("3", "4"), ConvertTest.keys(actual.getTable("t_01")));
            Assertions.assertEquals(List.of("5", "6"), ConvertTest.keys(actual.getTable("t_02")));
        }

        @Test
        public void testFromCsvToSeparateMultiXlsx() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvSeparateMultiXlsx.txt"));
            final File src = new File(this.getBaseDir() + "/convert/separate/result");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            Assertions.assertEquals(3, actual.getTableNames().length);
            Assertions.assertEquals("multi2", actual.getTableNames()[0]);
            final ITable split1 = actual.getTables()[1];
            Assertions.assertEquals("split1", split1.getTableMetaData().getTableName());
            Assertions.assertEquals(2, split1.getRowCount());
            Assertions.assertEquals("1", split1.getValue(0, "key"));
            Assertions.assertEquals("2", split1.getValue(1, "key"));
            final ITable split2 = actual.getTables()[2];
            Assertions.assertEquals("split2", split2.getTableMetaData().getTableName());
            Assertions.assertEquals(2, split2.getRowCount());
            Assertions.assertEquals("2", split2.getValue(0, "key"));
            Assertions.assertEquals("3", split2.getValue(1, "key"));
        }

        @Test
        public void testFromFilePathToCsv() throws Exception {
            Convert.main(new String[]{"@" + ConvertTest.testResourceDir + "/convert/paramConvertFilePathToCsv.txt"
                    , "-result=" + this.getBaseDir() + "/convert/file2csv/recursive/result"
                    , "-recursive=true"});
            final File src = new File(this.getBaseDir() + "/convert/file2csv/recursive/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            final ITable result = actual.getTables()[0];
            Assertions.assertEquals(4, result.getRowCount());
            Assertions.assertEquals(Set.of("csv.csv", "test.txt", "sub.csv", "sub.txt"),
                    Set.of(result.getValue(0, "NAME")
                            , result.getValue(1, "NAME")
                            , result.getValue(2, "NAME")
                            , result.getValue(3, "NAME")
                    ));
        }

        @Test
        public void testFromDirPathToCsv() throws Exception {
            Convert.main(new String[]{"@" + ConvertTest.testResourceDir + "/convert/paramConvertDirPathToCsv.txt"
                    , "-result=" + this.getBaseDir() + "/convert/dir2csv/result"
                    , "-recursive=true"});
            final File src = new File(this.getBaseDir() + "/convert/dir2csv/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            final ITable result = actual.getTables()[0];
            Assertions.assertEquals(2, result.getRowCount());
            // -srcに指定したフォルダ自身も1行になる
            Assertions.assertEquals(Set.of("file", "sub"),
                    Set.of(result.getValue(0, "NAME"), result.getValue(1, "NAME")));
        }

        @Test
        public void testFromFilePathToCsvNotRecursive() throws Exception {
            Convert.main(new String[]{"@" + ConvertTest.testResourceDir + "/convert/paramConvertFilePathToCsv.txt"
                    , "-result=" + this.getBaseDir() + "/convert/file2csv/no-recursive/result"
                    , "-recursive=false"});
            final File src = new File(this.getBaseDir() + "/convert/file2csv/no-recursive/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            final ITable result = actual.getTables()[0];
            Assertions.assertEquals(2, result.getRowCount());
            Assertions.assertEquals(Set.of("csv.csv", "test.txt"),
                    Set.of(result.getValue(0, "NAME")
                            , result.getValue(1, "NAME")
                    ));
        }

        @Test
        public void testFromFilePathToCsvFilterExtension() throws Exception {
            Convert.main(new String[]{"@" + ConvertTest.testResourceDir + "/convert/paramConvertFilePathToCsv.txt"
                    , "-result=" + this.getBaseDir() + "/convert/file2csv/no-recursive/only-txt/result"
                    , "-recursive=true", "-extension=txt"});
            final File src = new File(this.getBaseDir() + "/convert/file2csv/no-recursive/only-txt/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            final ITable result = actual.getTables()[0];
            Assertions.assertEquals(2, result.getRowCount());
            Assertions.assertEquals(Set.of("test.txt", "sub.txt"),
                    Set.of(result.getValue(0, "NAME")
                            , result.getValue(1, "NAME")
                    ));
        }

        @Test
        public void testFromFilePathToCsvWithSetting() throws Exception {
            Files.writeString(new File(this.getBaseDir(), "testConvertFilePathToCsvWithSetting.json").toPath(), """
                    {
                      "commonSettings":[
                      {
                      "string":{"NO_EXTENSION":"get('NAME').substring(0,get('NAME').lastIndexOf('.'))","RELATIVE_PATH":"get('RELATIVE_PATH').replace('\\\\\\\\','/')"},
                      "filter":["NAME =$ '.txt'","RELATIVE_PATH !~ '.*/.*'"]
                      }
                      ]
                    }
                    """);
            Convert.main(new String[]{"@" + ConvertTest.testResourceDir + "/convert/paramConvertFilePathToCsv.txt"
                    , "-result=" + this.getBaseDir() + "/convert/file2csv/customize/result"
                    , "-setting=" + this.getBaseDir() + "/testConvertFilePathToCsvWithSetting.json"});
            final File src = new File(this.getBaseDir() + "/convert/file2csv/customize/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            final ITable result = actual.getTables()[0];
            Assertions.assertEquals(1, result.getRowCount());
            Assertions.assertEquals("test", result.getValue(0, "NO_EXTENSION"));
        }

        @Test
        public void testDistinctColumn() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertDistinctColumn.txt"));
            final File src = new File(this.getBaseDir() + "/convert/distinct/result");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ITable result = actual.getTable("combikey");
            Assertions.assertEquals(7, result.getRowCount());
            Assertions.assertEquals("A", result.getValue(0, "key1"));
            Assertions.assertEquals("test", result.getValue(0, "col1"));
            Assertions.assertEquals("C", result.getValue(1, "key1"));
            Assertions.assertEquals("", result.getValue(1, "col1"));
            Assertions.assertEquals("A", result.getValue(2, "key1"));
            Assertions.assertEquals("test3", result.getValue(2, "col1"));
            Assertions.assertEquals("B", result.getValue(3, "key1"));
            Assertions.assertEquals("", result.getValue(3, "col1"));
            Assertions.assertEquals("あ", result.getValue(4, "key1"));
            Assertions.assertEquals("", result.getValue(4, "col1"));
            Assertions.assertEquals("1", result.getValue(5, "key1"));
            Assertions.assertEquals("number", result.getValue(5, "col1"));
            Assertions.assertEquals("2", result.getValue(6, "key1"));
            Assertions.assertEquals("number", result.getValue(6, "col1"));
        }

        @Test
        public void testDistinctWithTableNameMap() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertDistinctWithTableNameMap.txt"));
            final File src = new File(this.getBaseDir() + "/convert/distinct/resultrename");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ITable result = actual.getTable("distinct");
            Assertions.assertEquals(7, result.getRowCount());
            Assertions.assertEquals("A", result.getValue(0, "key1"));
            Assertions.assertEquals("test", result.getValue(0, "col1"));
            Assertions.assertEquals("C", result.getValue(1, "key1"));
            Assertions.assertEquals("", result.getValue(1, "col1"));
            Assertions.assertEquals("A", result.getValue(2, "key1"));
            Assertions.assertEquals("test3", result.getValue(2, "col1"));
            Assertions.assertEquals("B", result.getValue(3, "key1"));
            Assertions.assertEquals("", result.getValue(3, "col1"));
            Assertions.assertEquals("あ", result.getValue(4, "key1"));
            Assertions.assertEquals("", result.getValue(4, "col1"));
            Assertions.assertEquals("1", result.getValue(5, "key1"));
            Assertions.assertEquals("number", result.getValue(5, "col1"));
            Assertions.assertEquals("2", result.getValue(6, "key1"));
            Assertions.assertEquals("number", result.getValue(6, "col1"));
        }

        @Test
        public void testDistinctWithMerge() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertDistinctWithMerge.txt"));
            final File src = new File(this.getBaseDir() + "/convert/distinct/resultmerge");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ITable result = actual.getTable("merge");
            Assertions.assertEquals(4, result.getRowCount());
            Assertions.assertEquals("2", result.getValue(0, "key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "columna"));
            Assertions.assertEquals("3", result.getValue(1, "key"));
            Assertions.assertEquals("", result.getValue(1, "columna"));
            Assertions.assertEquals("10", result.getValue(2, "key"));
            Assertions.assertEquals("column1:2", result.getValue(2, "columna"));
            Assertions.assertEquals("30", result.getValue(3, "key"));
            Assertions.assertEquals("column1:", result.getValue(3, "columna"));
        }

        @Test
        public void testOuterJoin() {
            Convert.main(this.getArgs("/convert/paramConvertOuterJoin.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/outerJoin/paramConvertOuterJoin.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ComparableTable result = actual.getTable("multi1_with_merge");
            Assertions.assertEquals(3, result.getRowCount());
            Assertions.assertEquals(8, result.getNumberOfColumns());
            Assertions.assertEquals("2", result.getValue(0, "multi1_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "multi1_columna"));
            Assertions.assertEquals("test", result.getValue(0, "multi1_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(0, "multi1_columnc"));
            Assertions.assertEquals("2", result.getValue(0, "merge_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "merge_columna"));
            Assertions.assertEquals("test", result.getValue(0, "merge_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(0, "merge_columnc"));
            Assertions.assertEquals("10", result.getValue(1, "multi1_key"));
            Assertions.assertEquals("column1:2", result.getValue(1, "multi1_columna"));
            Assertions.assertEquals("column2:3", result.getValue(1, "multi1_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(1, "multi1_columnc"));
            Assertions.assertEquals("10", result.getValue(1, "merge_key"));
            Assertions.assertEquals("column1:2", result.getValue(1, "merge_columna"));
            Assertions.assertEquals("column2:3", result.getValue(1, "merge_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(1, "merge_columnc"));
            Assertions.assertEquals("30", result.getValue(2, "multi1_key"));
            Assertions.assertEquals("column1:", result.getValue(2, "multi1_columna"));
            Assertions.assertEquals("column2:", result.getValue(2, "multi1_columnb"));
            Assertions.assertEquals("column3:", result.getValue(2, "multi1_columnc"));
            Assertions.assertEquals("", result.getValue(2, "merge_key"));
            Assertions.assertEquals("", result.getValue(2, "merge_columna"));
            Assertions.assertEquals("", result.getValue(2, "merge_columnb"));
            Assertions.assertEquals("", result.getValue(2, "merge_columnc"));
        }

        @Test
        public void testFullJoin() {
            Convert.main(this.getArgs("/convert/paramConvertFullJoin.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/fullJoin/paramConvertFullJoin.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ComparableTable result = actual.getTable("multi1_with_merge");
            Assertions.assertEquals(4, result.getRowCount());
            Assertions.assertEquals(8, result.getNumberOfColumns());
            Assertions.assertEquals("2", result.getValue(0, "multi1_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "multi1_columna"));
            Assertions.assertEquals("test", result.getValue(0, "multi1_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(0, "multi1_columnc"));
            Assertions.assertEquals("2", result.getValue(0, "merge_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "merge_columna"));
            Assertions.assertEquals("test", result.getValue(0, "merge_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(0, "merge_columnc"));
            Assertions.assertEquals("10", result.getValue(1, "multi1_key"));
            Assertions.assertEquals("column1:2", result.getValue(1, "multi1_columna"));
            Assertions.assertEquals("column2:3", result.getValue(1, "multi1_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(1, "multi1_columnc"));
            Assertions.assertEquals("10", result.getValue(1, "merge_key"));
            Assertions.assertEquals("column1:2", result.getValue(1, "merge_columna"));
            Assertions.assertEquals("column2:3", result.getValue(1, "merge_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(1, "merge_columnc"));
            Assertions.assertEquals("30", result.getValue(2, "multi1_key"));
            Assertions.assertEquals("column1:", result.getValue(2, "multi1_columna"));
            Assertions.assertEquals("column2:", result.getValue(2, "multi1_columnb"));
            Assertions.assertEquals("column3:", result.getValue(2, "multi1_columnc"));
            Assertions.assertEquals("", result.getValue(2, "merge_key"));
            Assertions.assertEquals("", result.getValue(2, "merge_columna"));
            Assertions.assertEquals("", result.getValue(2, "merge_columnb"));
            Assertions.assertEquals("", result.getValue(2, "merge_columnc"));
            Assertions.assertEquals("", result.getValue(3, "multi1_key"));
            Assertions.assertEquals("", result.getValue(3, "multi1_columna"));
            Assertions.assertEquals("", result.getValue(3, "multi1_columnb"));
            Assertions.assertEquals("", result.getValue(3, "multi1_columnc"));
            Assertions.assertEquals("3", result.getValue(3, "merge_key"));
            Assertions.assertEquals("", result.getValue(3, "merge_columna"));
            Assertions.assertEquals("", result.getValue(3, "merge_columnb"));
            Assertions.assertEquals("column3:", result.getValue(3, "merge_columnc"));
        }

        @Test
        public void testInnerJoin() {
            Convert.main(this.getArgs("/convert/paramConvertInnerJoin.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/innerJoin/paramConvertInnerJoin.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ComparableTable result = actual.getTable("multi1_with_merge");
            Assertions.assertEquals(2, result.getRowCount());
            Assertions.assertEquals(8, result.getNumberOfColumns());
            Assertions.assertEquals("10", result.getValue(0, "multi1_key"));
            Assertions.assertEquals("column1:2", result.getValue(0, "multi1_columna"));
            Assertions.assertEquals("column2:3", result.getValue(0, "multi1_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(0, "multi1_columnc"));
            Assertions.assertEquals("10", result.getValue(0, "merge_key"));
            Assertions.assertEquals("column1:2", result.getValue(0, "merge_columna"));
            Assertions.assertEquals("column2:3", result.getValue(0, "merge_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(0, "merge_columnc"));
            Assertions.assertEquals("2", result.getValue(1, "multi1_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(1, "multi1_columna"));
            Assertions.assertEquals("test", result.getValue(1, "multi1_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(1, "multi1_columnc"));
            Assertions.assertEquals("2", result.getValue(1, "merge_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(1, "merge_columna"));
            Assertions.assertEquals("test", result.getValue(1, "merge_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(1, "merge_columnc"));
        }

        @Test
        public void testInnerJoinByExpression() {
            Convert.main(this.getArgs("/convert/paramConvertInnerJoinByExpression.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/innerJoinByExpression/paramConvertInnerJoinByExpression.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ComparableTable result = actual.getTable("multi1_with_merge");
            Assertions.assertEquals(5, result.getRowCount());
            Assertions.assertEquals(8, result.getNumberOfColumns());
            Assertions.assertEquals("10", result.getValue(0, "multi1_key"));
            Assertions.assertEquals("column1:2", result.getValue(0, "multi1_columna"));
            Assertions.assertEquals("column2:3", result.getValue(0, "multi1_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(0, "multi1_columnc"));
            Assertions.assertEquals("2", result.getValue(0, "merge_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "merge_columna"));
            Assertions.assertEquals("test", result.getValue(0, "merge_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(0, "merge_columnc"));
            Assertions.assertEquals("10", result.getValue(1, "multi1_key"));
            Assertions.assertEquals("column1:2", result.getValue(1, "multi1_columna"));
            Assertions.assertEquals("column2:3", result.getValue(1, "multi1_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(1, "multi1_columnc"));
            Assertions.assertEquals("3", result.getValue(1, "merge_key"));
            Assertions.assertEquals("", result.getValue(1, "merge_columna"));
            Assertions.assertEquals("", result.getValue(1, "merge_columnb"));
            Assertions.assertEquals("column3:", result.getValue(1, "merge_columnc"));
            Assertions.assertEquals("30", result.getValue(2, "multi1_key"));
            Assertions.assertEquals("column1:", result.getValue(2, "multi1_columna"));
            Assertions.assertEquals("column2:", result.getValue(2, "multi1_columnb"));
            Assertions.assertEquals("column3:", result.getValue(2, "multi1_columnc"));
            Assertions.assertEquals("2", result.getValue(2, "merge_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(2, "merge_columna"));
            Assertions.assertEquals("test", result.getValue(2, "merge_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(2, "merge_columnc"));
            Assertions.assertEquals("30", result.getValue(3, "multi1_key"));
            Assertions.assertEquals("column1:", result.getValue(3, "multi1_columna"));
            Assertions.assertEquals("column2:", result.getValue(3, "multi1_columnb"));
            Assertions.assertEquals("column3:", result.getValue(3, "multi1_columnc"));
            Assertions.assertEquals("3", result.getValue(3, "merge_key"));
            Assertions.assertEquals("", result.getValue(3, "merge_columna"));
            Assertions.assertEquals("", result.getValue(3, "merge_columnb"));
            Assertions.assertEquals("column3:", result.getValue(3, "merge_columnc"));
            Assertions.assertEquals("30", result.getValue(4, "multi1_key"));
            Assertions.assertEquals("column1:", result.getValue(4, "multi1_columna"));
            Assertions.assertEquals("column2:", result.getValue(4, "multi1_columnb"));
            Assertions.assertEquals("column3:", result.getValue(4, "multi1_columnc"));
            Assertions.assertEquals("10", result.getValue(4, "merge_key"));
            Assertions.assertEquals("column1:2", result.getValue(4, "merge_columna"));
            Assertions.assertEquals("column2:3", result.getValue(4, "merge_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(4, "merge_columnc"));
        }

        @Test
        public void testInnerJoinWithSplit() {
            Convert.main(this.getArgs("/convert/paramConvertInnerJoinWithSplit.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/innerJoinWithSplit/paramConvertInnerJoinWithSplit.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            ComparableTable result = actual.getTable("split_00");
            Assertions.assertEquals(1, result.getRowCount());
            Assertions.assertEquals(4, result.getNumberOfColumns());
            Assertions.assertEquals("10", result.getValue(0, "key"));
            Assertions.assertEquals("column1:2column2:3", result.getValue(0, "columnab"));
            Assertions.assertEquals("column2:3column3:4", result.getValue(0, "columnbc"));
            Assertions.assertEquals("column3:4column1:2", result.getValue(0, "columnca"));
            result = actual.getTable("split_01");
            Assertions.assertEquals(1, result.getRowCount());
            Assertions.assertEquals(4, result.getNumberOfColumns());
            Assertions.assertEquals("2", result.getValue(0, "key"));
            Assertions.assertEquals("あ\nいうえおtest", result.getValue(0, "columnab"));
            Assertions.assertEquals("testcolumn3:5", result.getValue(0, "columnbc"));
            Assertions.assertEquals("column3:5あ\nいうえお", result.getValue(0, "columnca"));
        }

        @Test
        public void testInnerJoinWithSeparate() {
            Convert.main(this.getArgs("/convert/paramConvertInnerJoinWithSeparate.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/innerJoinWithSeparate/paramConvertInnerJoinWithSeparate.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            ComparableTable result = actual.getTable("separate");
            Assertions.assertEquals(3, result.getRowCount());
            Assertions.assertEquals(1, result.getNumberOfColumns());
            Assertions.assertEquals("0", result.getValue(0, "merge_key"));
            Assertions.assertEquals("2", result.getValue(1, "merge_key"));
            Assertions.assertEquals("10", result.getValue(2, "merge_key"));
            result = actual.getTable("over1");
            Assertions.assertEquals(3, result.getRowCount());
            Assertions.assertEquals(8, result.getNumberOfColumns());
            Assertions.assertEquals("2", result.getValue(0, "multi1_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "multi1_columna"));
            Assertions.assertEquals("test", result.getValue(0, "multi1_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(0, "multi1_columnc"));
            Assertions.assertEquals("2", result.getValue(0, "merge_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "merge_columna"));
            Assertions.assertEquals("test", result.getValue(0, "merge_columnb"));
            Assertions.assertEquals("column3:5", result.getValue(0, "merge_columnc"));
            Assertions.assertEquals("10", result.getValue(1, "multi1_key"));
            Assertions.assertEquals("column1:2", result.getValue(1, "multi1_columna"));
            Assertions.assertEquals("column2:3", result.getValue(1, "multi1_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(1, "multi1_columnc"));
            Assertions.assertEquals("10", result.getValue(1, "merge_key"));
            Assertions.assertEquals("column1:2", result.getValue(1, "merge_columna"));
            Assertions.assertEquals("column2:3", result.getValue(1, "merge_columnb"));
            Assertions.assertEquals("column3:4", result.getValue(1, "merge_columnc"));
            Assertions.assertEquals("", result.getValue(2, "multi1_key"));
            Assertions.assertEquals("", result.getValue(2, "multi1_columna"));
            Assertions.assertEquals("", result.getValue(2, "multi1_columnb"));
            Assertions.assertEquals("", result.getValue(2, "multi1_columnc"));
            Assertions.assertEquals("3", result.getValue(2, "merge_key"));
            Assertions.assertEquals("", result.getValue(2, "merge_columna"));
            Assertions.assertEquals("", result.getValue(2, "merge_columnb"));
            Assertions.assertEquals("column3:", result.getValue(2, "merge_columnc"));
        }

        @Test
        public void testInnerJoinWithRename() {
            Convert.main(this.getArgs("/convert/paramConvertInnerJoinWithRename.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/innerJoinWithRename/paramConvertInnerJoinWithRename.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            ComparableTable result = actual.getTable("under3");
            Assertions.assertEquals(1, result.getRowCount());
            Assertions.assertEquals(4, result.getNumberOfColumns());
            Assertions.assertEquals("2", result.getValue(0, "key"));
            Assertions.assertEquals("あ\nいうえおtest", result.getValue(0, "columnab"));
            Assertions.assertEquals("testcolumn3:5", result.getValue(0, "columnbc"));
            Assertions.assertEquals("column3:5あ\nいうえお", result.getValue(0, "columnca"));
            result = actual.getTable("over1");
            Assertions.assertEquals(2, result.getRowCount());
            Assertions.assertEquals(4, result.getNumberOfColumns());
            Assertions.assertEquals("10", result.getValue(0, "key"));
            Assertions.assertEquals("column1:2column2:3", result.getValue(0, "columnab"));
            Assertions.assertEquals("column2:3column3:4", result.getValue(0, "columnbc"));
            Assertions.assertEquals("column3:4column1:2", result.getValue(0, "columnca"));
            Assertions.assertEquals("2", result.getValue(1, "key"));
            Assertions.assertEquals("あ\nいうえおtest", result.getValue(1, "columnab"));
            Assertions.assertEquals("testcolumn3:5", result.getValue(1, "columnbc"));
            Assertions.assertEquals("column3:5あ\nいうえお", result.getValue(1, "columnca"));
        }

        @Test
        public void testJoinMultiple() {
            Convert.main(this.getArgs("/convert/paramConvertJoinMultiple.txt"));
            final File src = new File(this.getBaseDir() + "/convert/join/result/joinMultiple/paramConvertJoinMultiple.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ComparableTable result = actual.getTable("firstJoin_with_keyChange");
            Assertions.assertEquals(4, result.getRowCount());
            Assertions.assertEquals(12, result.getNumberOfColumns());
            Assertions.assertEquals("2", result.getValue(0, "firstJoin_multi1_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "firstJoin_multi1_column1"));
            Assertions.assertEquals("test", result.getValue(0, "firstJoin_multi1_column2"));
            Assertions.assertEquals("5", result.getValue(0, "firstJoin_multi1_column3"));
            Assertions.assertEquals("2", result.getValue(0, "firstJoin_multi2_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "firstJoin_multi2_columna"));
            Assertions.assertEquals("test", result.getValue(0, "firstJoin_multi2_columnb"));
            Assertions.assertEquals("5", result.getValue(0, "firstJoin_multi2_columnc"));
            Assertions.assertEquals("2", result.getValue(0, "keyChange_key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(0, "keyChange_column1"));
            Assertions.assertEquals("test", result.getValue(0, "keyChange_column2"));
            Assertions.assertEquals("5", result.getValue(0, "keyChange_column3"));
            Assertions.assertEquals("3", result.getValue(1, "firstJoin_multi1_key"));
            Assertions.assertEquals("", result.getValue(1, "firstJoin_multi1_column1"));
            Assertions.assertEquals("", result.getValue(1, "firstJoin_multi1_column2"));
            Assertions.assertEquals("", result.getValue(1, "firstJoin_multi1_column3"));
            Assertions.assertEquals("3", result.getValue(1, "firstJoin_multi2_key"));
            Assertions.assertEquals("", result.getValue(1, "firstJoin_multi2_columna"));
            Assertions.assertEquals("", result.getValue(1, "firstJoin_multi2_columnb"));
            Assertions.assertEquals("", result.getValue(1, "firstJoin_multi2_columnc"));
            Assertions.assertEquals("", result.getValue(1, "keyChange_key"));
            Assertions.assertEquals("", result.getValue(1, "keyChange_column1"));
            Assertions.assertEquals("", result.getValue(1, "keyChange_column2"));
            Assertions.assertEquals("", result.getValue(1, "keyChange_column3"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi1_key"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi1_column1"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi1_column2"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi1_column3"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi2_key"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi2_columna"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi2_columnb"));
            Assertions.assertEquals("", result.getValue(2, "firstJoin_multi2_columnc"));
            Assertions.assertEquals("10", result.getValue(2, "keyChange_key"));
            Assertions.assertEquals("2", result.getValue(2, "keyChange_column1"));
            Assertions.assertEquals("3", result.getValue(2, "keyChange_column2"));
            Assertions.assertEquals("4", result.getValue(2, "keyChange_column3"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi1_key"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi1_column1"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi1_column2"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi1_column3"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi2_key"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi2_columna"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi2_columnb"));
            Assertions.assertEquals("", result.getValue(3, "firstJoin_multi2_columnc"));
            Assertions.assertEquals("30", result.getValue(3, "keyChange_key"));
            Assertions.assertEquals("", result.getValue(3, "keyChange_column1"));
            Assertions.assertEquals("", result.getValue(3, "keyChange_column2"));
            Assertions.assertEquals("", result.getValue(3, "keyChange_column3"));
        }

        @Test
        public void testAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsxWithSchemaAndFileInfoJoin.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xlsxwithschema2xlsx/result/paramConvertXlsxWithSchemaAndFileInfoJoin.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            final ComparableTable result = actual.getTable("ユーザマスタ概要_with_ユーザマスタ");
            Assertions.assertEquals(5, result.getRowCount());
            Assertions.assertEquals(17, result.getNumberOfColumns());
            Assertions.assertArrayEquals(new String[]{"ユーザマスタ概要_論理名称", "ユーザマスタ概要_物理名称", "ユーザマスタ概要_システムID", "ユーザマスタ概要_システム名称", "ユーザマスタ概要_改訂日", "ユーザマスタ概要_改訂者", "ユーザマスタ_No", "ユーザマスタ_論理名称", "ユーザマスタ_物理名称", "ユーザマスタ_データ型", "ユーザマスタ_桁数", "ユーザマスタ_初期値", "ユーザマスタ_PK", "ユーザマスタ_IDX1", "ユーザマスタ_IDX2", "ユーザマスタ_NN", "ユーザマスタ_備考"}, ConvertTest.getColumnNames(result));
            Assertions.assertArrayEquals(new String[]{"ユーザマスタ", "MST_USER", "SUPER_FLEXIBLE_SYSTEM", "すごいシステム", "2020/01/01", "太郎", "1", "ユーザID", "ID", "NVARCHAR", "10", "", "1", "", "", "", ""}
                    , result.getRow(0));
            Assertions.assertArrayEquals(new String[]{"ユーザマスタ", "MST_USER", "SUPER_FLEXIBLE_SYSTEM", "すごいシステム", "2020/01/01", "太郎", "2", "パスワード", "PASSWORD", "NVARCHAR", "8", "", "", "", "", "", ""}
                    , result.getRow(1));
            Assertions.assertArrayEquals(new String[]{"ユーザマスタ", "MST_USER", "SUPER_FLEXIBLE_SYSTEM", "すごいシステム", "2020/01/01", "太郎", "3", "名称", "NAME", "NVARCHAR", "40", "", "", "", "", "○", ""}
                    , result.getRow(2));
            Assertions.assertArrayEquals(new String[]{"ユーザマスタ", "MST_USER", "SUPER_FLEXIBLE_SYSTEM", "すごいシステム", "2020/01/01", "太郎", "4", "電話番号", "TEL", "DECIMAL", "11,0", "", "", "", "", "", ""}
                    , result.getRow(3));
            Assertions.assertArrayEquals(new String[]{"ユーザマスタ", "MST_USER", "SUPER_FLEXIBLE_SYSTEM", "すごいシステム", "2020/01/01", "太郎", "5", "メールアドレス", "MAIL", "NVARCHAR", "40", "", "", "", "", "", ""}
                    , result.getRow(4));
        }

        @Test
        public void testFromXlsChangeHeaderNameToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsChangeHeaderNameToCsv.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xls/with-header/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("MS932")
                            .build()).loadDataSet();
            final ITable result = actual.getTables()[0];
            Assertions.assertEquals(3, result.getRowCount());
            Assertions.assertEquals("1", result.getValue(0, "key"));
            Assertions.assertEquals("2", result.getValue(0, "col1"));
            Assertions.assertEquals("3", result.getValue(0, "col2"));
            Assertions.assertEquals("4", result.getValue(0, "col3"));
            Assertions.assertEquals("2", result.getValue(1, "key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(1, "col1"));
            Assertions.assertEquals("test", result.getValue(1, "col2"));
            Assertions.assertEquals("5", result.getValue(1, "col3"));
            Assertions.assertEquals("3", result.getValue(2, "key"));
            Assertions.assertEquals("", result.getValue(2, "col1"));
            Assertions.assertEquals("", result.getValue(2, "col2"));
            Assertions.assertEquals("", result.getValue(2, "col3"));
        }

        @Test
        public void testFromXlsxChangeHeaderNameToCsv() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsxChangeHeaderNameToCsv.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xlsx/with-header/result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("MS932")
                            .build()).loadDataSet();
            final ITable result = actual.getTables()[0];
            Assertions.assertEquals(3, result.getRowCount());
            Assertions.assertEquals("1", result.getValue(0, "key"));
            Assertions.assertEquals("2", result.getValue(0, "col1"));
            Assertions.assertEquals("3", result.getValue(0, "col2"));
            Assertions.assertEquals("4", result.getValue(0, "col3"));
            Assertions.assertEquals("2", result.getValue(1, "key"));
            Assertions.assertEquals("あ\nいうえお", result.getValue(1, "col1"));
            Assertions.assertEquals("test", result.getValue(1, "col2"));
            Assertions.assertEquals("5", result.getValue(1, "col3"));
            Assertions.assertEquals("3", result.getValue(2, "key"));
            Assertions.assertEquals("", result.getValue(2, "col1"));
            Assertions.assertEquals("", result.getValue(2, "col2"));
            Assertions.assertEquals("", result.getValue(2, "col3"));
        }

        @Test
        public void testFromCsvToXlsxWithSourceFilterSettings() {
            Convert.main(this.getArgs("/convert/paramConvertWithSourceFilterSettings.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2xlsx/result_with_source_filter/paramConvertWithSourceFilterSettings.xlsx");
            final ComparableDataSet actual = new ComparableXlsxDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.xlsx)
                            .build()).loadDataSet();
            Assertions.assertEquals(2, actual.getTableNames().length);
            Assertions.assertEquals("match", actual.getTableNames()[0]);
            Assertions.assertEquals("multi2", actual.getTableNames()[1]);
        }

        @Test
        public void testFromCsvToCsvWithAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvToCsvWithAddFileInfo.txt"));
            final File src = new File(this.getBaseDir() + "/convert/csv2csv/add_file_info_result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(2, actual.getTableNames().length);
            Assertions.assertEquals("multi1", actual.getTableNames()[0]);
            Assertions.assertEquals("multi2", actual.getTableNames()[1]);
            final ComparableTable multi1 = actual.getTable("multi1");
            Assertions.assertEquals(3, multi1.getRowCount());
            Assertions.assertEquals(7, multi1.getNumberOfColumns());
            Assertions.assertArrayEquals(new String[]{"key", "column1", "column2", "column3", "$FILE_PATH", "$FILE_NAME", "$SHEET_NAME"}, ConvertTest.getColumnNames(multi1));
            Assertions.assertEquals("multi1.csv", multi1.getValue(0, "$FILE_NAME"));
            Assertions.assertTrue(multi1.getValue(0, "$FILE_PATH").toString().endsWith("multi1.csv"));
        }

        @Test
        public void testFromFixedToCsvWithAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertFixedToCsvWithAddFileInfo.txt"));
            final File src = new File(this.getBaseDir() + "/convert/fixed2csv/add_file_info_result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("固定長ファイル", actual.getTableNames()[0]);
            final ComparableTable table = actual.getTable("固定長ファイル");
            Assertions.assertEquals(4, table.getRowCount());
            Assertions.assertEquals(6, table.getNumberOfColumns());
            Assertions.assertArrayEquals(new String[]{"半角", "数値", "全角", "$FILE_PATH", "$FILE_NAME", "$SHEET_NAME"}, ConvertTest.getColumnNames(table));
            Assertions.assertEquals("固定長ファイル.txt", table.getValue(0, "$FILE_NAME"));
            Assertions.assertTrue(table.getValue(0, "$FILE_PATH").toString().endsWith("固定長ファイル.txt"));
        }

        @Test
        public void testFromRegexToCsvWithAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertRegexToCsvWithAddFileInfo.txt"));
            final File src = new File(this.getBaseDir() + "/convert/regex2csv/add_file_info_result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("dirty", actual.getTableNames()[0]);
            final ComparableTable table = actual.getTable("dirty");
            Assertions.assertTrue(table.getRowCount() > 0);
            Assertions.assertEquals(5, table.getNumberOfColumns());
            Assertions.assertArrayEquals(new String[]{"No,Contents", "Option", "$FILE_PATH", "$FILE_NAME", "$SHEET_NAME"}, ConvertTest.getColumnNames(table));
            Assertions.assertEquals("dirty.txt", table.getValue(0, "$FILE_NAME"));
            Assertions.assertTrue(table.getValue(0, "$FILE_PATH").toString().endsWith("dirty.txt"));
        }

        @Test
        public void testFromXlsToCsvWithAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsToCsvWithAddFileInfo.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xls2csv/add_file_info_result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("single", actual.getTableNames()[0]);
            final ComparableTable table = actual.getTable("single");
            Assertions.assertEquals(3, table.getRowCount());
            Assertions.assertEquals(7, table.getNumberOfColumns());
            Assertions.assertArrayEquals(new String[]{"key", "col1", "col2", "col3", "$FILE_PATH", "$FILE_NAME", "$SHEET_NAME"}, ConvertTest.getColumnNames(table));
            Assertions.assertEquals("single.xls", table.getValue(0, "$FILE_NAME"));
            Assertions.assertTrue(table.getValue(0, "$FILE_PATH").toString().endsWith("single.xls"));
            Assertions.assertEquals("single", table.getValue(0, "$SHEET_NAME"));
        }

        @Test
        public void testFromXlsxToCsvWithAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsxToCsvWithAddFileInfo.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xlsx2csv/add_file_info_result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(src)
                            .setSource(DataSourceType.csv)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(1, actual.getTableNames().length);
            Assertions.assertEquals("single", actual.getTableNames()[0]);
            final ComparableTable table = actual.getTable("single");
            Assertions.assertEquals(3, table.getRowCount());
            Assertions.assertEquals(7, table.getNumberOfColumns());
            Assertions.assertArrayEquals(new String[]{"key", "col1", "col2", "col3", "$FILE_PATH", "$FILE_NAME", "$SHEET_NAME"}, ConvertTest.getColumnNames(table));
            Assertions.assertEquals("single.xlsx", table.getValue(0, "$FILE_NAME"));
            Assertions.assertTrue(table.getValue(0, "$FILE_PATH").toString().endsWith("single.xlsx"));
            Assertions.assertEquals("single", table.getValue(0, "$SHEET_NAME"));
        }

        @Test
        public void testFromCsvToFixedFileByChar() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToFixedFileByChar.txt"));
            Compare.main(new String[]{
                    "-old.src=src/test/resources/yo/dbunitcli/application/src/format/fixed/fixed_char_expected",
                    "-new.src=" + this.getBaseDir() + "/convert/csv2fixedfile/char/result/fixed_char.txt",
                    "-srcType=fixed",
                    "-headerName=key,value",
                    "-fixedLength=5,10",
                    "-fixedLengthType=char",
                    "-encoding=UTF-8",
                    "-result=" + this.getBaseDir() + "/convert/csv2fixedfile/char/compare/result"
            });
        }

        @Test
        public void testFromCsvToFixedFileByByte() {
            Convert.main(this.getArgs("/convert/paramConvertCsvToFixedFileByByte.txt"));
            Compare.main(new String[]{
                    "-old.src=src/test/resources/yo/dbunitcli/application/src/format/fixed/fixed_byte_expected",
                    "-new.src=" + this.getBaseDir() + "/convert/csv2fixedfile/byte/result/fixed_byte.txt",
                    "-srcType=fixed",
                    "-headerName=key,value",
                    "-fixedLength=10,10",
                    "-fixedLengthType=byte",
                    "-encoding=UTF-8",
                    "-result=" + this.getBaseDir() + "/convert/csv2fixedfile/byte/compare/result"
            });
        }

        @Test
        public void testFromXlsWithSchemaToCsvWithAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsWithSchemaToCsvWithAddFileInfo.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xlswithschema2csv/add_file_info_result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(4, actual.getTableNames().length);
            Assertions.assertEquals("テーブル一覧", actual.getTableNames()[0]);
            Assertions.assertEquals("ユーザマスタ", actual.getTableNames()[1]);
            Assertions.assertEquals("ユーザマスタ概要", actual.getTableNames()[2]);
            Assertions.assertEquals("業務ドメイン", actual.getTableNames()[3]);
            final ComparableTable userMaster = actual.getTable("ユーザマスタ");
            Assertions.assertTrue(userMaster.getNumberOfColumns() >= 8); // 元のカラム + 3つのファイル情報カラム
            final String[] columnNames = ConvertTest.getColumnNames(userMaster);
            Assertions.assertTrue(Arrays.asList(columnNames).contains("$FILE_PATH"));
            Assertions.assertTrue(Arrays.asList(columnNames).contains("$FILE_NAME"));
            Assertions.assertTrue(Arrays.asList(columnNames).contains("$SHEET_NAME"));
            Assertions.assertEquals("ComplexLayout.xls", userMaster.getValue(0, "$FILE_NAME"));
            Assertions.assertTrue(userMaster.getValue(0, "$FILE_PATH").toString().endsWith("ComplexLayout.xls"));
        }

        @Test
        public void testFromCsvToFixed() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertCsvToFixed.txt"));
            final List<String> lines = Files.readAllLines(
                    new File(this.getBaseDir() + "/convert/csv2fixed/result/multi1.txt").toPath(),
                    StandardCharsets.UTF_8);
            Assertions.assertEquals(4, lines.size());
            Assertions.assertEquals("1    2         3    4  ", lines.get(0));
            Assertions.assertEquals("3                      ", lines.get(3));
        }

        @Test
        public void testFromXlsxWithSchemaToCsvWithAddFileInfo() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertXlsxWithSchemaToCsvWithAddFileInfo.txt"));
            final File src = new File(this.getBaseDir() + "/convert/xlsxwithschema2csv/add_file_info_result");
            final ComparableDataSet actual = new ComparableCsvDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSource(DataSourceType.csv)
                            .setSrc(src)
                            .setEncoding("UTF-8")
                            .build()).loadDataSet();
            Assertions.assertEquals(4, actual.getTableNames().length);
            Assertions.assertEquals("テーブル一覧", actual.getTableNames()[0]);
            Assertions.assertEquals("ユーザマスタ", actual.getTableNames()[1]);
            Assertions.assertEquals("ユーザマスタ概要", actual.getTableNames()[2]);
            Assertions.assertEquals("業務ドメイン", actual.getTableNames()[3]);
            final ComparableTable userMaster = actual.getTable("ユーザマスタ");
            Assertions.assertTrue(userMaster.getNumberOfColumns() >= 8); // 元のカラム + 3つのファイル情報カラム
            final String[] columnNames = ConvertTest.getColumnNames(userMaster);
            Assertions.assertTrue(Arrays.asList(columnNames).contains("$FILE_PATH"));
            Assertions.assertTrue(Arrays.asList(columnNames).contains("$FILE_NAME"));
            Assertions.assertTrue(Arrays.asList(columnNames).contains("$SHEET_NAME"));
            Assertions.assertEquals("ComplexLayout.xlsx", userMaster.getValue(0, "$FILE_NAME"));
            Assertions.assertTrue(userMaster.getValue(0, "$FILE_PATH").toString().endsWith("ComplexLayout.xlsx"));
        }

        @Test
        public void testSettingTargetOnly() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingTargetOnly.txt"));
            Assertions.assertEquals(List.of("items.csv"), this.listResult("settingTargetOnly/true"));
        }

        @Test
        public void testSettingTargetOnlyFalse() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingTargetOnly.txt"
                    , "-settingTargetOnly=false"
                    , "-result=" + this.getBaseDir() + "/convert/settingTargetOnly/false"));
            Assertions.assertEquals(List.of("items.csv", "others.csv"), this.listResult("settingTargetOnly/false"));
        }

        @Test
        public void testRegTableExclude() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertRegTableExclude.txt"));
            Assertions.assertEquals(List.of("items.csv"), this.listResult("regTableExclude/result"));
        }

        @Test
        public void testSettingJsonOutputFilterImportDefault() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonOutputFilterImport.txt"));
            Assertions.assertEquals(List.of("item_detail.csv"), this.listResult("settingjson/import_default"));
        }

        @Test
        public void testSettingJsonOutputFilterImportAnd() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonOutputFilterImport.txt"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/outputfilter/import_and.json"
                    , "-result=" + this.getBaseDir() + "/convert/settingjson/import_and"));
            Assertions.assertEquals(List.of("item_detail.csv"), this.listResult("settingjson/import_and"));
        }

        @Test
        public void testSettingJsonOutputFilterImportOr() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonOutputFilterImport.txt"
                    , "-setting=src/test/resources/yo/dbunitcli/application/workspace/resources/setting/outputfilter/import_or.json"
                    , "-result=" + this.getBaseDir() + "/convert/settingjson/import_or"));
            Assertions.assertEquals(List.of("item.csv", "item_detail.csv", "order_detail.csv"), this.listResult("settingjson/import_or"));
        }

        @Test
        public void testSettingJsonOutputFilterName() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonOutputFilterName.txt"));
            Assertions.assertEquals(List.of("item.csv", "order.csv"), this.listResult("settingjson/output_filter_name"));
        }

        @Test
        public void testSettingJsonPatternRegex() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonPatternRegex.txt"));
            Assertions.assertEquals("""
                    "key","value"
                    "1","100"
                    "2","200"
                    """, this.readResult("settingjson/regex/item.csv"));
            Assertions.assertEquals("""
                    "key","value"
                    "1","1000"
                    "2","2000"
                    """, this.readResult("settingjson/regex/order.csv"));
            Assertions.assertEquals("""
                    "key","name"
                    "1","pen-red"
                    "2","note-a5"
                    """, this.readResult("settingjson/regex/item_detail.csv"));
            Assertions.assertEquals("""
                    "key","name","value"
                    "1","first-1","500"
                    "2","second-1","600"
                    """, this.readResult("settingjson/regex/order_detail.csv"));
        }

        @Test
        public void testSettingJsonPatternArray() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonPatternArray.txt"));
            Assertions.assertEquals("""
                    "key","value"
                    "1","100"
                    "2","200"
                    """, this.readResult("settingjson/array/item.csv"));
            Assertions.assertEquals("""
                    "key","value"
                    "1","1000"
                    "2","2000"
                    """, this.readResult("settingjson/array/order.csv"));
            Assertions.assertEquals("""
                    "key","name"
                    "1","pen-red"
                    "2","note-a5"
                    """, this.readResult("settingjson/array/item_detail.csv"));
            Assertions.assertEquals("""
                    "key","name"
                    "1","first-1"
                    "2","second-1"
                    """, this.readResult("settingjson/array/order_detail.csv"));
        }

        @Test
        public void testSettingJsonPatternFilePath() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonPatternFilePath.txt"));
            Assertions.assertEquals(List.of("customer.csv", "customer_b.csv", "order.csv"), this.listResult("settingjson/pattern_file_path"));
            Assertions.assertEquals("""
                    "customer_id","name"
                    "10","alice"
                    "20","bob"
                    """, this.readResult("settingjson/pattern_file_path/customer.csv"));
            Assertions.assertEquals("""
                    "customer_id","name"
                    "10","carol"
                    "20","dave"
                    """, this.readResult("settingjson/pattern_file_path/customer_b.csv"));
        }

        @Test
        public void testSettingJsonJoinFilePath() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonJoinFilePath.txt"));
            Assertions.assertEquals(List.of("customer.csv", "order.csv", "order_with_customer.csv"), this.listResult("settingjson/join_file_path"));
            Assertions.assertEquals("""
                    "order_key","order_customer_id","order_amount","customer_customer_id","customer_name"
                    "1","10","1000","10","alice"
                    "2","20","2000","20","bob"
                    """, this.readResult("settingjson/join_file_path/order_with_customer.csv"));
            Assertions.assertEquals("""
                    "key","customer_id","amount"
                    "3","10","3000"
                    """, this.readResult("settingjson/join_file_path/order.csv"));
            Assertions.assertEquals("""
                    "customer_id","name"
                    "10","carol"
                    "20","dave"
                    """, this.readResult("settingjson/join_file_path/customer.csv"));
        }

        @Test
        public void testSettingJsonJoinRightFilePath() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonJoinRightFilePath.txt"));
            Assertions.assertEquals(List.of("customer.csv", "order.csv", "order_with_customer.csv"), this.listResult("settingjson/join_right_file_path"));
            Assertions.assertEquals("""
                    "order_key","order_customer_id","order_amount","customer_customer_id","customer_name"
                    "1","10","1000","10","carol"
                    "2","20","2000","20","dave"
                    """, this.readResult("settingjson/join_right_file_path/order_with_customer.csv"));
            Assertions.assertEquals("""
                    "key","customer_id","amount"
                    "3","10","3000"
                    """, this.readResult("settingjson/join_right_file_path/order.csv"));
            Assertions.assertEquals("""
                    "customer_id","name"
                    "10","alice"
                    "20","bob"
                    """, this.readResult("settingjson/join_right_file_path/customer.csv"));
        }

        @Test
        public void testSettingJsonPrefixSuffix() throws Exception {
            Convert.main(this.getArgs("/convert/paramConvertSettingJsonPrefixSuffix.txt"));
            Assertions.assertEquals(List.of("order_detail.csv", "order_suf.csv", "p_detail_s.csv", "pre_item.csv"), this.listResult("settingjson/prefix_suffix"));
        }

        @Test
        public void testAppendCsv() throws Exception {
            this.convertTwice("csv", "-resultType=csv");
            Assertions.assertEquals("""
                    "key","value"
                    "1","a"
                    "2","b"
                    "1","a"
                    "2","b"
                    """, this.readResult("append/csv/items.csv"));
        }

        @Test
        public void testAppendFixed() throws Exception {
            this.convertTwice("fixed", "-resultType=fixed"
                    , "-fixedColumnDef=src/test/resources/yo/dbunitcli/application/workspace/resources/fixed-column-def/fixed/fixedColumnDefChar.json"
                    , "-fixedLengthType=char");
            Assertions.assertEquals("""
                    1    a        \s
                    2    b        \s
                    1    a        \s
                    2    b        \s
                    """, this.readResult("append/fixed/items.txt"));
        }

        @Test
        public void testAppendFormat() throws Exception {
            this.convertTwice("format", "-resultType=format", "-format=%-5s%-10s", "-outputExtension=txt");
            Assertions.assertEquals("""
                    1    a        \s
                    2    b        \s
                    1    a        \s
                    2    b        \s
                    """, this.readResult("append/format/items.txt"));
        }

        @Test
        public void testAppendXlsSheet() throws Exception {
            this.convertTwice("xlsSheet", "-resultType=xls", "-excelTable=SHEET");
            this.assertAppendedSheet(this.loadXls("/convert/append/xlsSheet/paramConvertAppend.xls"));
        }

        @Test
        public void testAppendXlsBook() throws Exception {
            this.convertTwice("xlsBook", "-resultType=xls", "-excelTable=BOOK");
            this.assertAppendedSheet(this.loadXls("/convert/append/xlsBook/items.xls"));
        }

        @Test
        public void testAppendXlsxSheet() throws Exception {
            this.convertTwice("xlsxSheet", "-resultType=xlsx", "-excelTable=SHEET");
            this.assertAppendedSheet(this.loadXlsx("/convert/append/xlsxSheet/paramConvertAppend.xlsx"));
        }

        @Test
        public void testAppendXlsxBook() throws Exception {
            this.convertTwice("xlsxBook", "-resultType=xlsx", "-excelTable=BOOK");
            this.assertAppendedSheet(this.loadXlsx("/convert/append/xlsxBook/items.xlsx"));
        }

        /**
         * 出力先を空にしてから同じ出力先に2回変換する（2回目が追記になる）
         */
        private void convertTwice(final String resultDir, final String... resultArgs) {
            final String result = this.getBaseDir() + "/convert/append/" + resultDir;
            ConvertTest.clean(result);
            final String[] args = Stream.concat(Stream.of("-result=" + result), Arrays.stream(resultArgs))
                                        .toArray(String[]::new);
            Convert.main(this.getArgs("/convert/paramConvertAppend.txt", args));
            Convert.main(this.getArgs("/convert/paramConvertAppend.txt", args));
        }

        private void assertAppendedSheet(final ComparableDataSet actual) throws DataSetException {
            Assertions.assertEquals(List.of("items"), List.of(actual.getTableNames()));
            final ComparableTable items = actual.getTable("items");
            Assertions.assertArrayEquals(new String[]{"key", "value"}, ConvertTest.getColumnNames(items));
            Assertions.assertEquals(List.of("1", "2", "1", "2"), ConvertTest.keys(items));
        }

        private ComparableDataSet loadXls(final String resultFile) {
            return new ComparableXlsDataSetProducer(
                    ComparableDataSetParam.builder()
                            .setSrc(new File(this.getBaseDir() + resultFile))
                            .setSource(DataSourceType.xls)
                            .build()).loadDataSet();
        }

        private List<String> listResult(final String resultDir) {
            return Arrays.stream(Objects.requireNonNull(new File(this.getBaseDir() + "/convert/" + resultDir).list()))
                         .sorted()
                         .toList();
        }

        protected String[] getArgs(final String parameterFile, final String... overrides) {
            return Stream.concat(Stream.of("@" + PARAMETER_DIR + parameterFile), Arrays.stream(overrides))
                         .toArray(String[]::new);
        }

        protected String getBaseDir() {
            return ConvertTest.baseDir;
        }

    }

    @Nested
    class NoSystemPropertyTest extends TestCase {
    }

    @Nested
    class AllSystemPropertyTest extends TestCase {

        private static final String TOP_DIR = TEMP_DIR + "/all/";

        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ConvertTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TOP_DIR + "base");
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TOP_DIR + "result");
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TOP_DIR + "dataset");
            System.setProperties(newProperty);
            ConvertTest.clean(TEMP_DIR + "/all");
            ConvertTest.copy(RESOURCES_DIR + "/workspace", TOP_DIR + "base/" + RESOURCES_DIR + "/workspace");
            ConvertTest.copy(RESOURCES_DIR + "/src", TOP_DIR + "dataset/" + RESOURCES_DIR + "/src");
        }

        @Override
        protected String getBaseDir() {
            return super.getBaseDir().replaceAll("/target/", "/" + TOP_DIR + "result/target/");
        }
    }

    @Nested
    class ChangeWorkSpaceTest extends TestCase {

        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ConvertTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TEMP_DIR + "/base");
            System.setProperties(newProperty);
            ConvertTest.clean(TEMP_DIR + "/" + "base");
            ConvertTest.copy(RESOURCES_DIR, TEMP_DIR + "/" + "base/" + RESOURCES_DIR);
        }

        @Override
        protected String getBaseDir() {
            return super.getBaseDir().replaceAll("/target/", "/" + TEMP_DIR + "/base/target/");
        }
    }

    @Nested
    class ChangeResultBaseTest extends TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ConvertTest.backup);
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TEMP_DIR + "/result");
            System.setProperties(newProperty);
            ConvertTest.clean(TEMP_DIR + "/result");
        }

        @Override
        protected String getBaseDir() {
            return super.getBaseDir().replaceAll("/target/", "/" + TEMP_DIR + "/result/target/");
        }
    }

    @Nested
    class ChangeDataSetBaseTest extends TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(ConvertTest.backup);
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TEMP_DIR + "/dataset");
            System.setProperties(newProperty);
            ConvertTest.clean(TEMP_DIR + "/dataset");
            ConvertTest.copy(RESOURCES_DIR + "/src", TEMP_DIR + "/dataset/" + RESOURCES_DIR + "/src");
        }
    }
}
