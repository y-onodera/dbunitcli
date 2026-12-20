package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Command;

import java.util.List;

class ScaffoldValidationTest extends AbstractValidationTest {

    @Override
    Command<?, ?> command() {
        return new Scaffold();
    }

    private static final String UNKNOWN_COMMAND_TYPE = invalid("-commandType"
            , "expected one of [compare, convert, generate, parameterize, run, scaffold] but was 'Convert'");

    @Test
    void commandTypeIsAlwaysValidated() {
        this.assertViolation(UNKNOWN_COMMAND_TYPE, "-commandType=Convert");
    }

    @Test
    void datasetIsValidatedWhenSrcIsSpecified() {
        this.assertViolations(List.of(notFound("-dataset.src", "nothing.csv")
                        , invalid("-dataset.delimiter", "expected a single character but was ';;'")
                        , invalid("-datasetType", "expected one of [csv, xls, xlsx, table, fixed] but was 'format'")
                        , invalid("-datasetEncoding", "unsupported encoding: 'xxx'"))
                , "-dataset.src=nothing.csv", "-dataset.delimiter=;;", "-datasetType=format", "-datasetEncoding=xxx");
    }

    @Test
    void datasetIsNotValidatedWithoutSrc() {
        this.assertViolation(UNKNOWN_COMMAND_TYPE
                , "-commandType=Convert", "-dataset.delimiter=;;", "-datasetType=format", "-datasetEncoding=xxx");
    }

    @Test
    void datasetIsNotValidatedWhenSrcTypeIsNone() {
        this.assertViolation(UNKNOWN_COMMAND_TYPE
                , "-commandType=Convert", "-dataset.srcType=none", "-dataset.src=nothing.csv", "-dataset.delimiter=;;"
                , "-datasetType=format", "-datasetEncoding=xxx");
    }

    @Test
    void fixedColumnDefOptionsAreValidatedWhenTargetIsFixedColumnDef() {
        this.assertViolations(List.of(invalid("-fixedLength", "'a' in '1,a' is not an int")
                        , invalid("-defaultLength", "'b' is not an int")
                        , invalid("-align", "expected one of [left, right] but was 'center'"))
                , "-target=fixedColumnDef", "-fixedLength=1,a", "-defaultLength=b", "-align=center");
    }

    @Test
    void fixedColumnDefOptionsAreNotValidatedForOtherTarget() {
        this.assertViolation(UNKNOWN_COMMAND_TYPE, "-target=ddl", "-fixedLength=1,a", "-commandType=Convert");
    }
}
