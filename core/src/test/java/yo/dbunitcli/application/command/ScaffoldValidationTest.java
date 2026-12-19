package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Command;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScaffoldValidationTest extends AbstractValidationTest {

    @Override
    Command<?, ?> command() {
        return new Scaffold();
    }

    @Test
    void commandTypeAndDatasetEncoding() {
        this.assertViolations(List.of(
                        invalid("-commandType", "expected one of [compare, convert, generate, parameterize, run, scaffold] but was 'Convert'")
                        , invalid("-datasetEncoding", "unsupported encoding: 'xxx'"))
                , "-commandType=Convert", "-datasetEncoding=xxx");
    }

    @Test
    void datasetIsValidatedWhenSrcIsSpecified() {
        this.assertViolations(List.of(notFound("-dataset.src", "nothing.csv")
                        , invalid("-dataset.delimiter", "expected a single character but was ';;'"))
                , "-dataset.src=nothing.csv", "-dataset.delimiter=;;");
    }

    @Test
    void datasetIsNotValidatedWithoutSrc() {
        this.assertViolation(invalid("-datasetEncoding", "unsupported encoding: 'xxx'")
                , "-dataset.delimiter=;;", "-datasetEncoding=xxx");
    }

    @Test
    void datasetTypeFormatIsNotViolationButAssertionError() {
        final AssertionError error = assertThrows(AssertionError.class
                , () -> new Scaffold().exec(new String[]{"-datasetType=format"}));
        assertEquals("-datasetType=format is not supported. use csv, xls, xlsx, fixed or table", error.getMessage());
    }

    @Test
    void datasetIsNotValidatedWhenSrcTypeIsNone() {
        this.assertViolation(invalid("-datasetEncoding", "unsupported encoding: 'xxx'")
                , "-dataset.srcType=none", "-dataset.src=nothing.csv", "-dataset.delimiter=;;", "-datasetEncoding=xxx");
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
        this.assertViolation(invalid("-datasetEncoding", "unsupported encoding: 'xxx'")
                , "-target=ddl", "-fixedLength=1,a", "-datasetEncoding=xxx");
    }
}
