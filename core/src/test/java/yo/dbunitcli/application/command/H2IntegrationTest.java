package yo.dbunitcli.application.command;

import org.junit.jupiter.api.condition.DisabledInNativeImage;

@DisabledInNativeImage
public class H2IntegrationTest extends AbstractDbIntegrationTest {

    @Override
    protected String jdbcUrl() {
        return "jdbc:h2:mem:dbIntegration;DB_CLOSE_DELAY=-1";
    }

    @Override
    protected String dbName() {
        return "h2";
    }
}
