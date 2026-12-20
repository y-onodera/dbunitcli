package yo.dbunitcli.application.command;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.taskdefs.Copy;
import org.apache.tools.ant.taskdefs.Delete;
import org.apache.tools.ant.taskdefs.Replace;
import org.apache.tools.ant.types.FileSet;
import org.junit.jupiter.api.*;
import yo.dbunitcli.resource.FileResources;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class CompareTest {

    private static final Project PROJECT = new Project();
    private static final Properties backup = new Properties();
    private static final String PARAMETER_DIR = "src/test/resources/yo/dbunitcli/application/workspace/option";
    private static final String RESOURCES_DIR = "src/test/resources/yo/dbunitcli/application";
    private static final String TEMP_DIR = "target/test-temp/compare";
    private static final String ENV_FILE = "src/test/resources/yo/dbunitcli/application/workspace/resources/env/test.properties";

    private static void copy(final String from, final String to) {
        final Copy copy = new Copy();
        copy.setProject(CompareTest.PROJECT);
        final FileSet src = new FileSet();
        src.setDir(new File(from));
        copy.addFileset(src);
        copy.setTodir(new File(to));
        copy.execute();
    }

    private static void clean(final String target) {
        final Delete delete = new Delete();
        delete.setProject(CompareTest.PROJECT);
        delete.setDir(new File(target));
        delete.execute();
    }

    // image/new/test.pngの差分から離れた位置の背景色
    private static final Color BACKGROUND = new Color(245, 245, 245);

    private static void assertPixel(final Color expected, final BufferedImage image, final int x, final int y) {
        Assertions.assertEquals(expected, new Color(image.getRGB(x, y), true), "(" + x + "," + y + ")");
    }

    private static final Pattern RESOURCES_PATH = Pattern.compile("src[\\\\/]test[\\\\/]resources");

    // xlsxはReplaceで置換できないため、セルの値の比較元パスを置換先のパスに書き換える
    private static void replaceXlsxPaths(final String dir, final String resourcesPath) {
        final String replacement = Matcher.quoteReplacement(resourcesPath);
        try (final Stream<Path> files = Files.walk(Path.of(dir))) {
            for (final Path file : files.filter(it -> it.toString().endsWith(".xlsx")).toList()) {
                try (final XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(Files.readAllBytes(file)))) {
                    boolean changed = false;
                    for (final Sheet sheet : book) {
                        for (final Row row : sheet) {
                            for (final Cell cell : row) {
                                if (cell.getCellType() == CellType.STRING) {
                                    final String value = cell.getStringCellValue();
                                    final String replaced = RESOURCES_PATH.matcher(value).replaceAll(replacement);
                                    if (!replaced.equals(value)) {
                                        cell.setCellValue(replaced);
                                        changed = true;
                                    }
                                }
                            }
                        }
                    }
                    if (changed) {
                        try (final OutputStream out = Files.newOutputStream(file)) {
                            book.write(out);
                        }
                    }
                }
            }
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @BeforeAll
    public static void setUp() {
        CompareTest.PROJECT.setName("compareTest");
        CompareTest.PROJECT.setBaseDir(new File("."));
        CompareTest.PROJECT.setProperty("java.io.tmpdir", System.getProperty("java.io.tmpdir"));
        CompareTest.backup.putAll(System.getProperties());
    }

    abstract static class TestCase {
        @AfterAll
        public static void restore() {
            System.setProperties(backup);
        }

        @Test
        public void testSuccessResultDiffExpected() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultDiffValidExpected.txt"});
        }

        @Test
        public void testResultXlsx() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultDiffXlsx.txt"});
        }

        @Test
        public void testSuccessNoDiffExpected() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultNoDiff.txt"});
        }

        @Test
        public void testSuccessNoDiffWithCommonSetting() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultNoDiffWithCommonSetting.txt"});
        }

        @Test
        public void testComparePatternMatch() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareOnlyPatternMatch.txt"});
        }

        @Test
        public void testCompareIgnoreNoSettingTables() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareTableNoMatch.txt"});
        }

        @Test
        public void testCompareWithRowNum() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareWithRow.txt"});
        }

        @Test
        public void testCompareWithRowFilter() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareWithFilterRow.txt"});
        }

        @Test
        public void testCompareCsvAndXlsx() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareCsvAndXlsx.txt"});
        }

        @Test
        public void testCompareCsvAndTsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareCsvAndTsv.txt"});
        }

        @Test
        public void testCompareXlsxAndCsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareXlsxAndCsv.txt"});
        }

        @Test
        public void testCompareXlsxAndXls() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareXlsxAndXls.txt"});
        }

        @Test
        public void testCompareXlsAndXlsx() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareXlsAndXlsx.txt"});
        }

        @Test
        public void testCompareFileToXls() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareFile.txt"});
        }

        @Test
        public void testCompareDirExpectCsvq() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareDir.txt"});
        }

        @Test
        public void testResultFixed() throws IOException {
            final RuntimeException ex = Assertions.assertThrows(RuntimeException.class
                    , () -> Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultFixed.txt"}));
            Assertions.assertEquals("1", ex.getMessage());
            final File resultDir = new File(this.getResultBase(), "target/test-classes/yo/dbunitcli/application/command/compare/file/resultFixed");
            Assertions.assertEquals(List.of("target  KEY_ADD     ____________", "target  KEY_DELETE  ____________")
                    , Files.readAllLines(new File(resultDir, "COMPARE_RESULT.txt").toPath()));
            Assertions.assertEquals(List.of("                    ___added.txt")
                    , Files.readAllLines(new File(resultDir, "target$ADD.txt").toPath()));
            Assertions.assertEquals(List.of("                    _deleted.txt")
                    , Files.readAllLines(new File(resultDir, "target$DELETE.txt").toPath()));
        }

        @Test
        public void testResultFormat() throws IOException {
            final RuntimeException ex = Assertions.assertThrows(RuntimeException.class
                    , () -> Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultFormat.txt"}));
            Assertions.assertEquals("1", ex.getMessage());
            final File resultDir = new File(this.getResultBase(), "target/test-classes/yo/dbunitcli/application/command/compare/file/resultFormat");
            // COMPARE_RESULTの2列目はNEW_PATHで、環境ごとに変わるため行数だけを確かめる
            Assertions.assertEquals(2, Files.readAllLines(new File(resultDir, "COMPARE_RESULT.txt").toPath()).size());
            Assertions.assertEquals(List.of("added.txt")
                    , Files.readAllLines(new File(resultDir, "target$ADD.txt").toPath()));
            Assertions.assertEquals(List.of("deleted.txt")
                    , Files.readAllLines(new File(resultDir, "target$DELETE.txt").toPath()));
        }

        @Test
        public void testCompareCsvqToCsvq() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareCsvqAndCsvq.txt"});
        }

        @Test
        public void testCompareNoHeaderCsvToHeaderChangeCsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareNoHeaderCsvToHeaderChangeCsv.txt"});
        }

        @Test
        public void testCompareNoHeaderXlsxToSkipRowXlsx() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareNoHeaderXlsxToSkipRowXlsx.txt"});
        }

        @Test
        public void testCompareNoHeaderXlsToSkipRowXls() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareNoHeaderXlsToSkipRowXls.txt"});
        }

        @Test
        public void testCompareSkipRowCsvToCsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareSkipRowCsvToCsv.txt"});
        }

        @Test
        public void testCompareSkipRowNoHeaderCsvToCsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareSkipRowNoHeaderCsvToCsv.txt"});
        }

        @Test
        public void testCompareSkipRowFixedToFixed() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareSkipRowFixedToFixed.txt"});
        }

        @Test
        public void testCompareSkipRowRegexToRegex() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareSkipRowRegexToRegex.txt"});
        }

        @Test
        public void testCompareHeaderRegexTxtToCsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareNoHeaderRegexTxtAndCsv.txt"});
        }

        @Test
        public void testCompareNoHeaderRegexTxtToCsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareNoHeaderRegexTxtAndCsv.txt"});
        }

        @Test
        public void testCompareNoHeaderRegexTxtToNoHeaderCsv() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareNoHeaderRegexTxtAndNoHeaderCsv.txt"});
        }

        @Test
        public void testCompareFilter() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareColumnFilter.txt"});
        }

        @Test
        public void testCompareSort() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareColumnSort.txt"});
        }

        @Test
        public void testComparePdf() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramComparePdf.txt"});
        }

        @Test
        public void testComparePdfDiffAllPage() {
            Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase().startsWith("win"));
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramComparePdfDiffAllPage.txt"});
        }

        @Test
        public void testCompareImage() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImage.txt"});
        }

        @Test
        public void testCompareImageExcludedAreas() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageExcludedAreas.txt"});
        }

        /**
         * test.pngの差分は全画素の約0.0435%
         */
        @Test
        public void testCompareImageAllowingPercentMatch() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageAllowingPercentMatch.txt"});
        }

        @Test
        public void testCompareImageAllowingPercentDiffer() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageAllowingPercentDiffer.txt"});
        }

        @Test
        public void testCompareImagePixelTolerance() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImagePixelTolerance.txt"});
        }

        /**
         * test.pngの差分は1px空いて並ぶ2文字で、-threshold=1なら別の矩形になる
         */
        @Test
        public void testCompareImageThreshold() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageThreshold.txt"});
        }

        /**
         * 差分の矩形（24x16=384）より大きい値を指定すると矩形が残らず、一致と判定される
         */
        @Test
        public void testCompareImageMinimalRectangleSize() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageMinimalRectangleSize.txt"});
        }

        @Test
        public void testCompareImageDrawDefault() throws IOException {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageDrawDefault.txt"});
            final BufferedImage image = this.readDiffImage("draw_default");
            // 差分の枠
            assertPixel(Color.red, image, 150, 123);
            assertPixel(Color.white, image, 149, 123);
            assertPixel(Color.white, image, 151, 123);
            assertPixel(Color.white, image, 168, 120);
            // 除外範囲の枠
            assertPixel(Color.green, image, 300, 305);
            assertPixel(BACKGROUND, image, 310, 305);
        }

        @Test
        public void testCompareImageDrawCustom() throws IOException {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageDrawCustom.txt"});
            final BufferedImage image = this.readDiffImage("draw_custom");
            // -maximalRectangleCount=1で左の矩形は描かれない
            assertPixel(Color.white, image, 150, 123);
            // -rectangleLineWidth=3で枠線の両側1pxまで塗られる
            assertPixel(Color.blue, image, 161, 123);
            assertPixel(Color.blue, image, 162, 123);
            assertPixel(Color.blue, image, 174, 123);
            // 白に不透明度50%の青
            assertPixel(new Color(128, 128, 255), image, 168, 120);
            assertPixel(Color.magenta, image, 300, 305);
            // 背景に不透明度30%のマゼンタ
            assertPixel(new Color(248, 172, 248), image, 310, 305);
        }

        @Test
        public void testCompareImageDrawExcludedFalse() throws IOException {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareImageDrawExcludedFalse.txt"});
            final BufferedImage image = this.readDiffImage("draw_excluded_false");
            assertPixel(Color.red, image, 150, 123);
            assertPixel(BACKGROUND, image, 300, 305);
        }

        /**
         * ページ内容の差分はOSの描画で変わるため、すべて許容してページ数とファイルの増減だけを差分にする
         */
        @Test
        public void testComparePdfAllowingPercent() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramComparePdfAllowingPercent.txt"});
        }

        private BufferedImage readDiffImage(final String resultDir) throws IOException {
            return ImageIO.read(new File(this.getResultBase()
                    , "target/test-classes/yo/dbunitcli/application/command/compare/image/" + resultDir + "/[test.png].png"));
        }

        @Test
        public void testSettingMerge() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareSettingMerge.txt"});
        }

        @Test
        public void testSettingImport() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareSettingImport.txt"});
        }

        @Test
        public void testExcelWithSchema() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareXlsxAndXlsWithSchema.txt"});
        }

        @Test
        public void testResultPath() {
            final File resultDir = new File(this.getResultBase(), "target/test-classes/yo/dbunitcli/application/command/resultpath/result");
            CompareTest.clean(resultDir.getPath());
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultPath.txt"});
            Assertions.assertTrue(new File(resultDir, "diffReport.xlsx").exists());
            Assertions.assertFalse(new File(resultDir, "result.xlsx").exists());
        }

        @Test
        public void testInputParam() {
            Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareInputParam.txt"});
        }

        @Test
        public void testInputParamChangeQuery() {
            final RuntimeException ex = Assertions.assertThrows(RuntimeException.class
                    , () -> Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareInputParam.txt", "-Pid=2"}));
            Assertions.assertEquals("1", ex.getMessage());
        }

        @Test
        public void testEnvReplaceInputParam() throws Throwable {
            this.withEnv(() -> Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareEnvInputParam.txt"}));
        }

        @Test
        public void testEnvReplaceImageWithExpect() throws Throwable {
            this.withEnv(() -> Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareEnvImage.txt"}));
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
         * -resultの相対パスの基準ディレクトリ
         */
        protected String getResultBase() {
            return ".";
        }
    }

    @Nested
    class NoSystemPropertyTest extends CompareTest.TestCase {
    }

    @Nested
    class AllSystemPropertyTest extends CompareTest.TestCase {

        private static final String TOP_DIR = TEMP_DIR + "/all/";

        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(CompareTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TOP_DIR + "base");
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TOP_DIR + "result");
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TOP_DIR + "dataset");
            System.setProperties(newProperty);
            CompareTest.clean(TEMP_DIR + "/all");
            CompareTest.copy(RESOURCES_DIR + "/workspace", TOP_DIR + "base/" + RESOURCES_DIR + "/workspace");
            CompareTest.copy(RESOURCES_DIR + "/src", TOP_DIR + "dataset/" + RESOURCES_DIR + "/src");
            CompareTest.copy(RESOURCES_DIR + "/expect", TOP_DIR + "dataset/" + RESOURCES_DIR + "/expect");
            getReplace().execute();
            CompareTest.replaceXlsxPaths(TOP_DIR + "dataset/" + RESOURCES_DIR + "/expect", TOP_DIR + "dataset/src/test/resources");
        }

        @Override
        protected String getResultBase() {
            return TOP_DIR + "result";
        }

        private static Replace getReplace() {
            final Replace replace = new Replace();
            replace.setDir(new File(TOP_DIR + "dataset/" + RESOURCES_DIR + "/expect"));
            replace.setIncludes("**/*.csv");
            final Replace.Replacefilter filter1 = replace.createReplacefilter();
            filter1.setToken("src/test/resources");
            filter1.setValue(TOP_DIR + "dataset/src/test/resources");
            final Replace.Replacefilter filter2 = replace.createReplacefilter();
            filter2.setToken("src\\\\test\\\\resources");
            filter2.setValue("target\\\\test-temp\\\\compare\\\\all\\\\dataset\\\\src\\\\test\\\\resources");
            // workspaceのresources配下（csvqのクエリ等）はdatasetではなくworkspaceにコピーされる
            final Replace.Replacefilter filter3 = replace.createReplacefilter();
            filter3.setToken("all\\\\dataset\\\\src\\\\test\\\\resources\\\\yo\\\\dbunitcli\\\\application\\\\workspace");
            filter3.setValue("all\\\\base\\\\src\\\\test\\\\resources\\\\yo\\\\dbunitcli\\\\application\\\\workspace");
            replace.setProject(CompareTest.PROJECT);
            return replace;
        }
    }

    @Nested
    class ChangeWorkSpaceTest extends CompareTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(CompareTest.backup);
            newProperty.put(FileResources.PROPERTY_WORKSPACE, TEMP_DIR + "/base");
            System.setProperties(newProperty);
            CompareTest.clean(TEMP_DIR + "/base");
            CompareTest.copy(RESOURCES_DIR, TEMP_DIR + "/base/" + RESOURCES_DIR);
            getReplace().execute();
            CompareTest.replaceXlsxPaths(TEMP_DIR + "/base/" + RESOURCES_DIR + "/expect", TEMP_DIR + "/base/src/test/resources");
        }

        @Override
        protected String getResultBase() {
            return TEMP_DIR + "/base";
        }

        private static Replace getReplace() {
            final Replace replace = new Replace();
            replace.setDir(new File(TEMP_DIR + "/base/" + RESOURCES_DIR + "/expect"));
            replace.setIncludes("**/*.csv");
            final Replace.Replacefilter filter1 = replace.createReplacefilter();
            filter1.setToken("src/test/resources");
            filter1.setValue(TEMP_DIR + "/base/src/test/resources");
            final Replace.Replacefilter filter2 = replace.createReplacefilter();
            filter2.setToken("src\\\\test\\\\resources");
            filter2.setValue("target\\\\test-temp\\\\compare\\\\base\\\\src\\\\test\\\\resources");
            replace.setProject(CompareTest.PROJECT);
            return replace;
        }

    }

    @Nested
    class ChangeResultBaseTest extends CompareTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(CompareTest.backup);
            newProperty.put(FileResources.PROPERTY_RESULT_BASE, TEMP_DIR + "/result");
            System.setProperties(newProperty);
            CompareTest.clean(TEMP_DIR + "/result");
        }

        @Override
        protected String getResultBase() {
            return TEMP_DIR + "/result";
        }

    }

    @Nested
    class ChangeDataSetBaseTest extends CompareTest.TestCase {
        @BeforeAll
        static void backup() {
            final Properties newProperty = new Properties();
            newProperty.putAll(CompareTest.backup);
            newProperty.put(FileResources.PROPERTY_DATASET_BASE, TEMP_DIR + "/dataset");
            System.setProperties(newProperty);
            CompareTest.clean(TEMP_DIR + "/dataset");
            CompareTest.copy(RESOURCES_DIR + "/src", TEMP_DIR + "/dataset/" + RESOURCES_DIR + "/src");
            CompareTest.copy(RESOURCES_DIR + "/expect", TEMP_DIR + "/dataset/" + RESOURCES_DIR + "/expect");
            getReplace().execute();
            CompareTest.replaceXlsxPaths(TEMP_DIR + "/dataset/" + RESOURCES_DIR + "/expect", TEMP_DIR + "/dataset/src/test/resources");
        }

        private static Replace getReplace() {
            final Replace replace = new Replace();
            replace.setDir(new File(TEMP_DIR + "/dataset/" + RESOURCES_DIR + "/expect"));
            replace.setIncludes("**/*.csv");
            final Replace.Replacefilter filter1 = replace.createReplacefilter();
            filter1.setToken("src/test/resources");
            filter1.setValue(TEMP_DIR + "/dataset/src/test/resources");
            final Replace.Replacefilter filter2 = replace.createReplacefilter();
            filter2.setToken("src\\\\test\\\\resources");
            filter2.setValue("target\\\\test-temp\\\\compare\\\\dataset\\\\src\\\\test\\\\resources");
            // workspaceのresources配下（csvqのクエリ等）はdatasetにコピーされず、カレントディレクトリから解決される
            final Replace.Replacefilter filter3 = replace.createReplacefilter();
            filter3.setToken("target\\\\test-temp\\\\compare\\\\dataset\\\\src\\\\test\\\\resources\\\\yo\\\\dbunitcli\\\\application\\\\workspace");
            filter3.setValue("src\\\\test\\\\resources\\\\yo\\\\dbunitcli\\\\application\\\\workspace");
            replace.setProject(CompareTest.PROJECT);
            return replace;
        }
    }

    @Nested
    class ExitCodeTest {

        @Test
        public void testFailedResultDiffNotExpected() {
            try {
                Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultDiffNotExpected.txt"});
            } catch (final RuntimeException ex) {
                Assertions.assertEquals("1", ex.getMessage());
            }
        }

        @Test
        public void testFailedResultDiffDifferExpected() {
            try {
                Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultDiffInValidExpected.txt"});
            } catch (final RuntimeException ex) {
                Assertions.assertEquals("1", ex.getMessage());
            }
        }

        @Test
        public void testFailedUnExpectedNoDiff() {
            try {
                Compare.main(new String[]{"@" + PARAMETER_DIR + "/compare/paramCompareResultNoDiffUnExpected.txt"});
            } catch (final RuntimeException ex) {
                Assertions.assertEquals("1", ex.getMessage());
            }
        }
    }
}