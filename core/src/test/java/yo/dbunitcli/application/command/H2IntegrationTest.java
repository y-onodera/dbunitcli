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

    @Override
    protected String clobType() {
        return "clob";
    }

    @Override
    protected String blobType() {
        return "blob";
    }

    @Override
    protected String binaryLiteral(final String hex) {
        return "X'" + hex + "'";
    }

    @Override
    protected String wrongPasswordMessage() {
        return "Wrong user name or password";
    }

    @Override
    protected String tableNotFoundMessage() {
        return "Table \"NOTHING\" not found";
    }

    @Override
    protected String sqlSyntaxErrorMessage() {
        return "Syntax error in SQL statement";
    }
}
