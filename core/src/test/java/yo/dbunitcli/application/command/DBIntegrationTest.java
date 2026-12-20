package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.DisabledInNativeImage;

/**
 * リポジトリ直下のdocker-compose.yamlで起動するPostgreSQLに接続する
 */
@Tag("IntegrationTest")
@DisabledInNativeImage
public class DBIntegrationTest extends AbstractDbIntegrationTest {

    @Override
    protected String jdbcUrl() {
        return "jdbc:postgresql://localhost:5433/test";
    }

    @Override
    protected String dbName() {
        return "postgres";
    }

    @Override
    protected String clobType() {
        return "text";
    }

    @Override
    protected String blobType() {
        return "bytea";
    }

    @Override
    protected String binaryLiteral(final String hex) {
        return "decode('" + hex + "','hex')";
    }
}
