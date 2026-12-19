package yo.dbunitcli.application.command;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.DisabledInNativeImage;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Tag("IntegrationTest")
@DisabledInNativeImage
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class DBIntegrationTest {

    private static String testResourcesDir;

    @BeforeAll
    public static void setUp() {
        final String baseDir = URLDecoder.decode(Objects.requireNonNull(DBIntegrationTest.class.getResource(".")).getPath(), StandardCharsets.UTF_8);
        DBIntegrationTest.testResourcesDir = baseDir.replace("target/test-classes", "src/test/resources").replace("/application/command/", "/application/workspace/option/");
        Run.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/run/paramDBIntegrationRunCreateTable.txt"});
        Compare.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/compare/paramDBIntegrationCompare.txt", "-old.loadData=false"});
    }

    @AfterAll
    public static void tearDown() {
        Run.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/run/paramDBIntegrationRunDropTable.txt"});
    }

    @Test
    @Order(1)
    public void cleanInsertToDB() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationCleanInsert.txt"});
        Compare.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/compare/paramDBIntegrationCompare.txt"});
    }

    @Test
    @Order(2)
    public void deleteToDB() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationDelete.txt"});
        Compare.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/compare/paramDBIntegrationCompare.txt", "-old.loadData=false"});
    }

    @Test
    @Order(3)
    public void insertToDB() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationInsert.txt"});
        Compare.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/compare/paramDBIntegrationCompare.txt"});
    }

    @Test
    @Order(4)
    public void updateToDB() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationUpdate.txt"});
    }

    @Test
    @Order(5)
    public void refreshToDB() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationRefresh.txt"});
    }

    @Test
    @Order(6)
    public void exportFromDB() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationExport.txt"});
    }

    @Test
    @Order(6)
    public void exportFromDBChangeHeaderName() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationExportChangeHeaderName.txt"});
    }

    @Test
    @Order(6)
    public void exportQuery() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationQueryExport.txt"});
    }

    @Test
    @Order(6)
    public void exportQueryChangeHeaderName() {
        Convert.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/convert/paramDBIntegrationQueryExportChangeHeaderName.txt"});
    }

    @Test
    @Order(7)
    public void runSql() {
        Run.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/run/paramDBIntegrationRunDml.txt"});
    }

    @Test
    @Order(8)
    public void generateSetting() {
        Generate.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/generate/paramDBIntegrationGenerateSetting.txt"});
    }

    @Test
    @Order(9)
    public void generateSql() {
        Generate.main(new String[]{"@" + DBIntegrationTest.testResourcesDir + "/generate/paramDBIntegrationGenerateSql.txt"});
    }

}
