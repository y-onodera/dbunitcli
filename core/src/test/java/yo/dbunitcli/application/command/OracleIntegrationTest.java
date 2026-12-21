package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.DisabledInNativeImage;

/**
 * リポジトリ直下のdocker-compose.yamlで起動するOracle Free（docker compose --profile oracle up -d）に接続する
 */
@Tag("OracleIntegrationTest")
@DisabledInNativeImage
public class OracleIntegrationTest extends AbstractDbIntegrationTest {

    @Override
    protected String jdbcUrl() {
        return "jdbc:oracle:thin:@localhost:1521/FREEPDB1";
    }

    @Override
    protected String dbName() {
        return "oracle";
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
        return "HEXTORAW('" + hex + "')";
    }

    /**
     * Oracleにはtime型がないため、文字列で持つ
     */
    @Override
    protected String timeType() {
        return "varchar2(8)";
    }

    @Override
    protected String dropOption() {
        return "CASCADE CONSTRAINTS";
    }

    /**
     * Oracleのdate型は時刻も持つ
     */
    @Override
    protected String exportedDate(final String date) {
        return date + " 00:00:00.0";
    }

    @Override
    protected String generatedDate(final String date) {
        return "timestamp '" + date + " 00:00:00.0'";
    }

    @Override
    protected String generatedTime(final String time) {
        return "'" + time + "'";
    }

    @Override
    protected String wrongPasswordMessage() {
        return "ORA-01017";
    }

    @Override
    protected String tableNotFoundMessage() {
        return "ORA-00942";
    }

    @Override
    protected String sqlSyntaxErrorMessage() {
        return "ORA-00900";
    }
}
