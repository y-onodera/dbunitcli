package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Command;

import java.util.List;

class RunValidationTest extends AbstractValidationTest {

    @Override
    Command<?, ?> command() {
        return new Run();
    }

    @Test
    void srcAndTemplateRenderOptions() {
        this.assertViolations(List.of(notFound("-src.src", "nothing.bat")
                        , invalid("-template.encoding", "unsupported encoding: 'xxx'"))
                , "-scriptType=bat", "-src.src=nothing.bat", "-template.encoding=xxx");
    }

    @Test
    void baseDirAndParallel() {
        this.assertViolations(List.of(notFound("-baseDir", "nothing")
                        , invalid("-parallel", "must be 1 or more but was '0'"))
                , "-scriptType=cmd", "-baseDir=nothing", "-parallel=0");
    }

    @Test
    void sqlRequiresJdbc() {
        this.assertViolation(
                "Error: Missing required argument (specify one of these): (-jdbc.jdbcUrl=<jdbcUrl> | -jdbc.jdbcProperties=<jdbcProperties>)"
                , "-scriptType=sql");
    }

    @Test
    void defaultScriptTypeIsSqlSoJdbcIsRequired() {
        this.assertViolation(
                "Error: Missing required argument (specify one of these): (-jdbc.jdbcUrl=<jdbcUrl> | -jdbc.jdbcProperties=<jdbcProperties>)");
    }

    @Test
    void sqlJdbcPropertiesNotFound() {
        this.assertViolation(notFound("-jdbc.jdbcProperties", "nothing.properties")
                , "-scriptType=sql", "-jdbc.jdbcProperties=nothing.properties");
    }

    @Test
    void cmdDoesNotValidateJdbc() {
        this.assertViolation(invalid("-parallel", "must be 1 or more but was '0'")
                , "-scriptType=cmd", "-jdbc.jdbcProperties=nothing.properties", "-parallel=0");
    }
}
