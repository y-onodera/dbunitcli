package yo.dbunitcli.application.command;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.*;
import yo.dbunitcli.TestJdbc;

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * DBへの読み書きを、接続先だけを変えて同じ手順で確かめる。接続先ごとの差は子クラスの{@link #jdbcUrl()}と{@link #dbName()}だけに置く
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public abstract class AbstractDbIntegrationTest {

    private static final String PARAMETER_DIR = "src/test/resources/yo/dbunitcli/application/workspace/option";
    private static final String JDBC_USER = "admin";
    private static final String JDBC_PASS = "admin";
    private static final List<List<String>> EXPORTED_DOCUMENTS = List.of(
            List.of("id", "name", "owner", "version")
            , List.of("1", "test.xlsx", "山田　太郎", "21")
            , List.of("2", "test2.xls", "鈴木　一郎", "12")
            , List.of("3", "test.csv", "山田　次郎", "3")
            , List.of("4", "test.txt", "佐藤　三郎", "1"));

    // 文字列リテラルの上限（4000バイト）を越えるCLOB
    private static final String LONG_TEXT = "あ".repeat(1500);
    private static final List<List<String>> TYPE_SAMPLE_ROWS = List.of(
            Arrays.asList("1", "2024-02-29", "13:45:06", "2024-02-29 13:45:06.123", "true", "12.345", "line1\nline2", "00FF10")
            , Arrays.asList("2", null, null, null, "false", "0.001", null, null)
            , Arrays.asList("3", null, null, null, null, null, null, null)
            , Arrays.asList("4", null, null, null, null, null, LONG_TEXT, null));

    private Connection connection;
    private Statement stmt;

    protected abstract String jdbcUrl();

    /**
     * 出力先のフォルダ名
     */
    protected abstract String dbName();

    protected abstract String clobType();

    protected String timeType() {
        return "time";
    }

    protected String dropOption() {
        return "CASCADE";
    }

    protected abstract String blobType();

    /**
     * csv・xlsxに出力したdate列の値
     */
    protected String exportedDate(final String date) {
        return date;
    }

    /**
     * Generate sqlが出力するdate列・time列のリテラル（小文字）
     */
    protected String generatedDate(final String date) {
        return "date '" + date + "'";
    }

    protected String generatedTime(final String time) {
        return "time '" + time + "'";
    }

    /**
     * Generate sqlが出力するバイナリのリテラル
     */
    protected abstract String binaryLiteral(String hex);

    /**
     * 実行時エラーとしてstderrに出る、ドライバのメッセージの一部
     */
    protected abstract String wrongPasswordMessage();

    protected abstract String tableNotFoundMessage();

    protected abstract String sqlSyntaxErrorMessage();

    @BeforeAll
    public void setUp() throws SQLException {
        Run.main(this.args("/run/paramDbIntegrationRunCreateTable.txt"
                , "-PclobType=" + this.clobType(), "-PblobType=" + this.blobType(), "-PtimeType=" + this.timeType()));
        Compare.main(this.compareArgs("-old.loadData=false"));
        this.connection = DriverManager.getConnection(this.jdbcUrl(), JDBC_USER, JDBC_PASS);
        this.stmt = this.connection.createStatement();
    }

    @AfterAll
    public void tearDown() throws SQLException {
        this.stmt.close();
        this.connection.close();
        Run.main(this.args("/run/paramDbIntegrationRunDropTable.txt", "-PdropOption=" + this.dropOption()));
    }

    @Test
    @Order(1)
    public void cleanInsertToDB() throws SQLException {
        Convert.main(this.args("/convert/paramDbIntegrationCleanInsert.txt"));
        Compare.main(this.compareArgs());
        Assertions.assertEquals(3, TestJdbc.count(this.stmt, "document"));
    }

    @Test
    @Order(2)
    public void deleteToDB() throws SQLException {
        Convert.main(this.args("/convert/paramDbIntegrationDelete.txt"));
        Compare.main(this.compareArgs("-old.loadData=false"));
        Assertions.assertEquals(0, TestJdbc.count(this.stmt, "document"));
    }

    @Test
    @Order(3)
    public void insertToDB() throws SQLException {
        Convert.main(this.args("/convert/paramDbIntegrationInsert.txt"));
        Compare.main(this.compareArgs());
        Assertions.assertEquals(3, TestJdbc.count(this.stmt, "document"));
    }

    @Test
    @Order(4)
    public void updateToDB() throws SQLException {
        Convert.main(this.args("/convert/paramDbIntegrationUpdate.txt"));
        Assertions.assertEquals(List.of(
                List.of("1", "test.xlsx", "山田　太郎", "21")
                , List.of("2", "test2.xls", "鈴木　一郎", "12")
                , List.of("3", "test.csv", "山田　花子", "3")
        ), this.selectDocuments());
    }

    @Test
    @Order(5)
    public void refreshToDB() throws SQLException {
        Convert.main(this.args("/convert/paramDbIntegrationRefresh.txt"));
        Assertions.assertEquals(List.of(
                List.of("1", "test.xlsx", "山田　太郎", "21")
                , List.of("2", "test2.xls", "鈴木　一郎", "12")
                , List.of("3", "test.csv", "山田　次郎", "3")
                , List.of("4", "test.txt", "佐藤　三郎", "1")
        ), this.selectDocuments());
    }

    @Test
    @Order(6)
    public void exportFromDB() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationExport.txt", this.resultArg("result/export")));
        Assertions.assertEquals(EXPORTED_DOCUMENTS, this.readSheet("result/export/paramDbIntegrationExport.xlsx"));
    }

    @Test
    @Order(6)
    public void exportFromDBWithJdbcProperties() throws IOException {
        final File jdbcProperties = this.writeJdbcProperties("jdbcProperties/connection.properties", JDBC_PASS);
        Convert.main(new String[]{"@" + PARAMETER_DIR + "/convert/paramDbIntegrationExport.txt"
                , "-jdbcProperties=" + jdbcProperties.getAbsolutePath()
                , this.resultArg("result/exportWithJdbcProperties")});
        Assertions.assertEquals(EXPORTED_DOCUMENTS, this.readSheet("result/exportWithJdbcProperties/paramDbIntegrationExport.xlsx"));
    }

    @Test
    @Order(6)
    public void exportFromDBOverrideJdbcProperties() throws IOException {
        final File jdbcProperties = this.writeJdbcProperties("jdbcProperties/wrongPass.properties", "wrong");
        Convert.main(new String[]{"@" + PARAMETER_DIR + "/convert/paramDbIntegrationExport.txt"
                , "-jdbcProperties=" + jdbcProperties.getAbsolutePath()
                , "-jdbcPass=" + JDBC_PASS
                , this.resultArg("result/exportOverrideJdbcProperties")});
        Assertions.assertEquals(EXPORTED_DOCUMENTS, this.readSheet("result/exportOverrideJdbcProperties/paramDbIntegrationExport.xlsx"));
    }

    @Test
    @Order(6)
    public void exportFromDBChangeHeaderName() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationExportChangeHeaderName.txt", this.resultArg("result/exportChangeHeaderName")));
        Assertions.assertEquals(List.of(
                List.of("col1", "col2", "col3", "col4")
                , List.of("1", "test.xlsx", "山田　太郎", "21")
                , List.of("2", "test2.xls", "鈴木　一郎", "12")
                , List.of("3", "test.csv", "山田　次郎", "3")
                , List.of("4", "test.txt", "佐藤　三郎", "1")
        ), this.readSheet("result/exportChangeHeaderName/paramDbIntegrationExportChangeHeaderName.xlsx"));
    }

    @Test
    @Order(6)
    public void exportQuery() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationQueryExport.txt", this.resultArg("sql/result/queryExport")));
        Assertions.assertEquals(List.of(
                List.of("id", "name", "owner", "version")
                , List.of("1", "test.xlsx", "山田　太郎", "21")
                , List.of("2", "test2.xls", "鈴木　一郎", "12")
                , List.of("3", "test.csv", "山田　次郎", "3")
                , List.of("4", "test.txt", "佐藤　三郎", "1")
        ), this.readSheet("sql/result/queryExport/paramDbIntegrationQueryExport.xlsx"));
    }

    @Test
    @Order(6)
    public void exportQueryChangeHeaderName() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationQueryExportChangeHeaderName.txt", this.resultArg("sql/result/queryExportChangeHeaderName")));
        Assertions.assertEquals(List.of(
                List.of("col1", "col2", "col3", "col4")
                , List.of("1", "test.xlsx", "山田　太郎", "21")
        ), this.readSheet("sql/result/queryExportChangeHeaderName/paramDbIntegrationQueryExportChangeHeaderName.xlsx"));
    }

    @Test
    @Order(6)
    public void exportEmptyTable() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationQueryExport.txt", this.resultArg("sql/result/exportEmptyTable"), "-Pid=999"));
        Assertions.assertEquals(List.of(List.of("id", "name", "owner", "version"))
                , this.readSheet("sql/result/exportEmptyTable/paramDbIntegrationQueryExport.xlsx"));
    }

    @Test
    @Order(6)
    public void notExportEmptyTable() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationQueryExport.txt", this.resultArg("sql/result/notExportEmptyTable"), "-Pid=999"
                , "-exportEmptyTable=false"));
        try (final Workbook workbook = WorkbookFactory.create(this.resultFile("sql/result/notExportEmptyTable/paramDbIntegrationQueryExport.xlsx"))) {
            Assertions.assertEquals(0, workbook.getNumberOfSheets());
        }
    }

    @Test
    @Order(6)
    public void compareQuery() throws IOException {
        Compare.main(this.args("/compare/paramDbIntegrationQueryCompare.txt", this.resultArg("sql/result/queryCompare")));
        Assertions.assertEquals(1, this.readResult("sql/result/queryCompare/COMPARE_RESULT.csv").lines().count());
        final RuntimeException ex = Assertions.assertThrows(RuntimeException.class, () -> Compare.main(
                this.args("/compare/paramDbIntegrationQueryCompare.txt", this.resultArg("sql/result/queryCompareDiff"), "-Pid=1")));
        Assertions.assertEquals("1", ex.getMessage());
        Assertions.assertTrue(this.readResult("sql/result/queryCompareDiff/COMPARE_RESULT.csv").contains("KEY_ADD"));
    }

    @Test
    @Order(6)
    public void generateFromQuery() throws IOException {
        Generate.main(this.args("/generate/paramDbIntegrationQueryGenerate.txt", this.resultArg("sql/result/queryGenerate")));
        Assertions.assertEquals("1:test.xlsx\n", this.readResult("sql/result/queryGenerate/document.txt").replace("\r\n", "\n"));
    }

    @Test
    @Order(7)
    public void runSql() throws SQLException {
        Run.main(this.args("/run/paramDbIntegrationRunDml.txt"));
        Assertions.assertEquals(List.of(
                List.of("1", "test.xlsx", "山田　太郎", "11")
                , List.of("2", "test.xls", "鈴木　一郎", "12")
                , List.of("3", "test.csv", "山田　花子", "3")
        ), this.selectDocuments());
    }

    @Test
    @Order(8)
    public void generateSetting() throws IOException {
        Generate.main(this.args("/generate/paramDbIntegrationGenerateSetting.txt", this.resultArg("result/generateSetting")));
        final String setting = this.readResult("result/generateSetting/setting.json").toLowerCase();
        Assertions.assertTrue(setting.contains("\"name\" : \"document\""), setting);
        Assertions.assertTrue(setting.contains("\"keys\":[\"id\"]"), setting);
    }

    @Test
    @Order(9)
    public void generateSql() throws IOException, SQLException {
        Generate.main(this.args("/generate/paramDbIntegrationGenerateSql.txt", this.resultArg("result/generateSql")));
        final File[] files = Objects.requireNonNull(this.resultFile("result/generateSql/dml").listFiles());
        Assertions.assertEquals(1, files.length);
        final String sql = Files.readString(files[0].toPath(), StandardCharsets.UTF_8).toLowerCase();
        Assertions.assertTrue(sql.contains("delete from document where id = 3 ;"), sql);
        Assertions.assertTrue(sql.contains("values (1 ,'test.xlsx' ,'山田　太郎' ,11 ,timestamp '2022-01-01 12:24:00.0' );"), sql);
        // 生成したDMLがそのDBで実行できる
        Run.main(this.args("/run/paramDbIntegrationRunDml.txt", "-src=" + files[0].getParentFile().getAbsolutePath()));
        Assertions.assertEquals(List.of(
                List.of("1", "test.xlsx", "山田　太郎", "11")
                , List.of("2", "test.xls", "鈴木　一郎", "12")
                , List.of("3", "test.csv", "山田　花子", "3")
        ), this.selectDocuments());
    }

    @Test
    @Order(10)
    public void typeCleanInsert() throws SQLException {
        Convert.main(this.args("/convert/paramDbIntegrationTypeCleanInsert.txt"));
        // 空文字・0バイトはnullとして書き込む
        Assertions.assertEquals(TYPE_SAMPLE_ROWS, this.selectTypeSamples());
    }

    @Test
    @Order(11)
    public void typeExportCsv() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationTypeExport.txt", this.resultArg("result/typeExport")));
        Assertions.assertEquals("""
                        "id","d","t","ts","b","n","c","bl"
                        "1","%s","13:45:06","2024-02-29 13:45:06.123","true","12.345","line1
                        line2","AP8Q"
                        "2",,,,"false","0.001",,
                        "3",,,,,,,
                        "4",,,,,,"%s",
                        """.formatted(this.exportedDate("2024-02-29"), LONG_TEXT)
                , this.lowerHeader(this.readResult("result/typeExport/type_sample.csv").replace("\r\n", "\n")));
    }

    @Test
    @Order(11)
    public void typeExportXlsx() throws IOException {
        Convert.main(this.args("/convert/paramDbIntegrationTypeExport.txt", this.resultArg("result/typeExportXlsx"), "-resultType=xlsx"));
        Assertions.assertEquals(List.of(
                List.of("id", "d", "t", "ts", "b", "n", "c", "bl")
                , List.of("1", this.exportedDate("2024-02-29"), "13:45:06", "2024-02-29 13:45:06.123", "true", "12.345", "line1\nline2", "AP8Q")
                , List.of("2", "", "", "", "false", "0.001", "", "")
                , List.of("3", "", "", "", "", "", "", "")
                , List.of("4", "", "", "", "", "", LONG_TEXT, "")
        ), this.readSheet("result/typeExportXlsx/paramDbIntegrationTypeExport.xlsx", 8));
    }

    @Test
    @Order(12)
    public void typeCleanInsertFromXlsx() throws SQLException {
        Convert.main(this.args("/convert/paramDbIntegrationTypeCleanInsert.txt"
                , "-srcType=xlsx", "-src=" + this.resultFile("result/typeExportXlsx").getAbsolutePath()));
        Assertions.assertEquals(TYPE_SAMPLE_ROWS, this.selectTypeSamples());
    }

    @Test
    @Order(13)
    public void typeCompare() throws IOException, SQLException {
        // 列名の大文字・小文字はDBで異なるため、比較元はそのDBから出力したcsvにする
        Compare.main(this.args("/compare/paramDbIntegrationTypeCompare.txt", this.resultArg("result/typeCompare"), this.typeExportCsvSrc()));
        Assertions.assertEquals(1, this.readResult("result/typeCompare/COMPARE_RESULT.csv").lines().count());
        this.stmt.executeUpdate("update type_sample set n = 12.346 where id = 1");
        try {
            // 差分があると終了コード1で終わる
            Assertions.assertThrows(RuntimeException.class, () -> Compare.main(
                    this.args("/compare/paramDbIntegrationTypeCompare.txt", this.resultArg("result/typeCompareDiff"), this.typeExportCsvSrc())));
        } finally {
            this.stmt.executeUpdate("update type_sample set n = 12.345 where id = 1");
        }
        final String diff = this.readResult("result/typeCompareDiff/COMPARE_RESULT.csv").toLowerCase();
        Assertions.assertEquals(2, diff.lines().count(), diff);
        Assertions.assertTrue(diff.contains("\"type_sample\",\"modify_value\",\"n\",\"n\",\"5\",\"1\""), diff);
    }

    @Test
    @Order(14)
    public void typeGenerateSql() throws IOException, SQLException {
        Generate.main(this.args("/generate/paramDbIntegrationTypeGenerateSql.txt", this.resultArg("result/typeGenerateSql")));
        final File[] files = Objects.requireNonNull(this.resultFile("result/typeGenerateSql/type").listFiles());
        Assertions.assertEquals(1, files.length);
        final String sql = Files.readString(files[0].toPath(), StandardCharsets.UTF_8).toLowerCase();
        Assertions.assertTrue(sql.contains("values (1 ," + this.generatedDate("2024-02-29") + " ," + this.generatedTime("13:45:06")
                + " ,timestamp '2024-02-29 13:45:06.123' ,true ,12.345 ,'line1' || chr(10) || 'line2' ,"
                + this.binaryLiteral("00FF10").toLowerCase() + " );"), sql);
        Assertions.assertTrue(sql.contains("values (2 ,null ,null ,null ,false ,0.001 ,null ,null );"), sql);
        Assertions.assertTrue(sql.contains("values (3 ,null ,null ,null ,null ,null ,null ,null );"), sql);
        // 生成したDMLがそのDBで実行できる
        this.stmt.executeUpdate("delete from type_sample");
        Run.main(this.args("/run/paramDbIntegrationRunDml.txt", "-src=" + files[0].getParentFile().getAbsolutePath()));
        Assertions.assertEquals(TYPE_SAMPLE_ROWS, this.selectTypeSamples());
    }

    @Test
    @Order(15)
    public void connectionFailure() throws IOException {
        final File tables = this.writeResultFile("runtimeError/tables.txt", "document\n");
        this.assertRuntimeError(this.wrongPasswordMessage(), new Convert(), "-srcType=table", "-src=" + tables
                , "-jdbcUrl=" + this.jdbcUrl(), "-jdbcUser=" + JDBC_USER, "-jdbcPass=wrong", this.resultArg("runtimeError/connectionFailure"));
    }

    @Test
    @Order(15)
    public void tableNotFound() throws IOException {
        final File tables = this.writeResultFile("runtimeError/notFoundTables.txt", "nothing\n");
        this.assertRuntimeError(this.tableNotFoundMessage(), new Convert()
                , this.args("/convert/paramDbIntegrationExport.txt", "-src=" + tables, this.resultArg("runtimeError/tableNotFound")));
    }

    @Test
    @Order(15)
    public void sqlSyntaxErrorInQuery() throws IOException {
        final File sql = this.writeResultFile("runtimeError/query/syntaxError.sql", "SELEC * FROM document");
        this.assertRuntimeError(this.sqlSyntaxErrorMessage(), new Convert()
                , this.args("/convert/paramDbIntegrationQueryExport.txt", "-src=" + sql, this.resultArg("runtimeError/sqlSyntaxErrorInQuery")));
    }

    @Test
    @Order(15)
    public void sqlSyntaxErrorInRun() throws IOException {
        final File sql = this.writeResultFile("runtimeError/run/syntaxError.sql", "SELEC * FROM document;\n");
        this.assertRuntimeError(this.sqlSyntaxErrorMessage(), new Run()
                , "-scriptType=sql", "-src=" + sql, "-jdbcUrl=" + this.jdbcUrl(), "-jdbcUser=" + JDBC_USER, "-jdbcPass=" + JDBC_PASS);
    }

    /**
     * 終了コード1で、stderrにドライバのメッセージが出ることを確かめる。メッセージ全体はドライバの版で変わるため一部だけを見る
     */
    private void assertRuntimeError(final String expected, final yo.dbunitcli.application.Command<?, ?> command, final String... args) {
        final String stderr = String.join("\n", CommandExit.stderr("1", command, args));
        Assertions.assertTrue(stderr.contains(expected), stderr);
    }

    private File writeResultFile(final String path, final String content) throws IOException {
        final File file = this.resultFile(path);
        Files.createDirectories(file.getParentFile().toPath());
        Files.writeString(file.toPath(), content);
        return file;
    }

    private String typeExportCsvSrc() {
        return "-old.src=" + this.resultFile("result/typeExport").getAbsolutePath();
    }

    private String[] args(final String parameterFile, final String... overrides) {
        return Stream.concat(Stream.of("@" + PARAMETER_DIR + parameterFile
                                     , "-jdbcUrl=" + this.jdbcUrl()
                                     , "-jdbcUser=" + JDBC_USER
                                     , "-jdbcPass=" + JDBC_PASS)
                             , Stream.of(overrides))
                     .toArray(String[]::new);
    }

    private String[] compareArgs(final String... overrides) {
        return this.args("/compare/paramDbIntegrationCompare.txt"
                , Stream.concat(Stream.of(this.resultArg("compare/result")), Stream.of(overrides)).toArray(String[]::new));
    }

    private String resultArg(final String path) {
        return "-result=" + this.resultFile(path).getPath();
    }

    /**
     * 接続先がDBごとに違うので、接続情報のファイルはテスト中に作る
     */
    private File writeJdbcProperties(final String path, final String pass) throws IOException {
        final File file = this.resultFile(path);
        Files.createDirectories(file.getParentFile().toPath());
        final Properties properties = new Properties();
        properties.setProperty("url", this.jdbcUrl());
        properties.setProperty("user", JDBC_USER);
        properties.setProperty("pass", pass);
        try (final Writer writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.ISO_8859_1)) {
            properties.store(writer, null);
        }
        return file;
    }

    private File resultFile(final String path) {
        return new File("target/test-classes/yo/dbunitcli/application/command/db/" + this.dbName(), path);
    }

    private String readResult(final String path) throws IOException {
        return Files.readString(this.resultFile(path).toPath(), StandardCharsets.UTF_8);
    }

    /**
     * idの順に、created以外の列を文字列で読む（日時の表し方はDBで異なるため比べない）
     */
    private List<List<String>> selectDocuments() throws SQLException {
        final List<List<String>> result = new ArrayList<>();
        try (final ResultSet rs = this.stmt.executeQuery("select id, name, owner, version from document order by id")) {
            while (rs.next()) {
                result.add(List.of(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
            }
        }
        return result;
    }

    /**
     * idの順に、各列を型に応じて読んで文字列にする（バイナリは16進）
     */
    private List<List<String>> selectTypeSamples() throws SQLException {
        final List<List<String>> result = new ArrayList<>();
        try (final ResultSet rs = this.stmt.executeQuery("select id, d, t, ts, b, n, c, bl from type_sample order by id")) {
            while (rs.next()) {
                final byte[] bytes = rs.getBytes(8);
                result.add(Arrays.asList(rs.getString(1)
                        , Objects.toString(rs.getDate(2), null)
                        , Objects.toString(rs.getTime(3), null)
                        , Objects.toString(rs.getTimestamp(4), null)
                        , Objects.toString(rs.getObject(5) == null ? null : rs.getBoolean(5), null)
                        , Objects.toString(rs.getBigDecimal(6), null)
                        , rs.getString(7)
                        , bytes == null ? null : HexFormat.of().withUpperCase().formatHex(bytes)));
            }
        }
        return result;
    }

    /**
     * 列名の大文字・小文字はDBで異なるため、見出し行を小文字にそろえる
     */
    private String lowerHeader(final String csv) {
        final int end = csv.indexOf('\n');
        return csv.substring(0, end).toLowerCase() + csv.substring(end);
    }

    /**
     * 先頭シートの、先頭4列（created以外）を表示どおりの文字列で読む
     */
    private List<List<String>> readSheet(final String path) throws IOException {
        return this.readSheet(path, 4);
    }

    private List<List<String>> readSheet(final String path, final int columns) throws IOException {
        final DataFormatter formatter = new DataFormatter();
        try (final Workbook workbook = WorkbookFactory.create(this.resultFile(path))) {
            final Sheet sheet = workbook.getSheetAt(0);
            final List<List<String>> result = new ArrayList<>();
            for (final Row row : sheet) {
                // 列名の大文字・小文字はDBで異なるため小文字にそろえる
                final boolean header = row.getRowNum() == 0;
                result.add(IntStream.range(0, columns)
                                    .mapToObj(row::getCell)
                                    .map(cell -> cell == null ? "" : formatter.formatCellValue(cell))
                                    .map(value -> header ? value.toLowerCase() : value)
                                    .toList());
            }
            // DBから読む行の順は保証されないため、見出し以外をid順に並べる
            result.subList(1, result.size()).sort(Comparator.comparing((List<String> row) -> Integer.parseInt(row.getFirst())));
            return result;
        }
    }
}
