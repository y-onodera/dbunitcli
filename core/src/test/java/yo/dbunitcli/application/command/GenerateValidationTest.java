package yo.dbunitcli.application.command;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Command;

import java.io.IOException;
import java.util.List;

class GenerateValidationTest extends AbstractValidationTest {

    @Override
    Command<?, ?> command() {
        return new Generate();
    }

    @BeforeEach
    void createTemplates() throws IOException {
        this.createFile("template.txt");
        this.createFile("template.xlsx");
    }

    @Test
    void srcIsValidated() {
        this.assertViolation(notFound("-src.src", "nothing.csv"), "-template=template.txt", "-src.src=nothing.csv");
    }

    @Test
    void violationsOfAllComponentsAreReportedTogether() {
        this.assertViolations(List.of(invalid("-src.delimiter", "expected a single character but was ';;'")
                        , invalid("-outputEncoding", "unsupported encoding: 'xxx'")
                        , "Missing required option: '-template=<template>'"
                        , invalid("-parallel", "must be 1 or more but was '0'"))
                , "-src.delimiter=;;", "-outputEncoding=xxx", "-parallel=0");
    }

    @Nested
    class Txt {

        @Test
        void templateIsRequired() {
            GenerateValidationTest.this.assertViolation("Missing required option: '-template=<template>'");
        }

        @Test
        void templateNotFound() {
            GenerateValidationTest.this.assertViolation(notFound("-template", "nothing.txt"), "-template=nothing.txt");
        }

        @Test
        void templateRenderOptions() {
            GenerateValidationTest.this.assertViolations(List.of(notFound("-template.templateGroup", "nothing.stg")
                            , invalid("-template.encoding", "unsupported encoding: 'xxx'")
                            , invalid("-template.templateVarStart", "expected a single character but was '${'")
                            , invalid("-template.templateVarStop", "expected a single character but was '}}'"))
                    , "-template=template.txt", "-template.templateGroup=nothing.stg", "-template.encoding=xxx"
                    , "-template.templateVarStart=${", "-template.templateVarStop=}}");
        }

        @Test
        void outputEncodingAndParallel() {
            GenerateValidationTest.this.assertViolations(List.of(invalid("-outputEncoding", "unsupported encoding: 'xxx'")
                            , invalid("-parallel", "'a' is not an int"))
                    , "-template=template.txt", "-outputEncoding=xxx", "-parallel=a");
        }

        @Test
        void unitSettingIsValidatedWhenUnitIsTable() {
            GenerateValidationTest.this.assertViolations(List.of(notFound("-unitSetting", "nothing.json")
                            , invalid("-unitSettingEncoding", "unsupported encoding: 'xxx'"))
                    , "-template=template.txt", "-unit=table", "-unitSetting=nothing.json", "-unitSettingEncoding=xxx");
        }

        @Test
        void unitSettingIsNotValidatedWhenUnitIsRecord() {
            GenerateValidationTest.this.assertViolation(invalid("-parallel", "'a' is not an int")
                    , "-template=template.txt", "-unit=record", "-unitSetting=nothing.json", "-parallel=a");
        }
    }

    @Nested
    class Xlsx {

        @Test
        void lazyLoadAndFormulaOptions() {
            GenerateValidationTest.this.assertViolations(List.of(
                            notBoolean("-template.formulaProcess", "a")
                            , notBoolean("-template.evaluateFormulas", "b")
                            , notBoolean("-template.forceFormulaRecalc", "c")
                            , notBoolean("-template.fastFormulaProcess", "d")
                            , notBoolean("-template.deleteBlankCells", "e")
                            , notBoolean("-lazyLoad", "f"))
                    , "-generateType=xlsx", "-template=template.xlsx", "-template.formulaProcess=a"
                    , "-template.evaluateFormulas=b", "-template.forceFormulaRecalc=c"
                    , "-template.fastFormulaProcess=d", "-template.deleteBlankCells=e", "-lazyLoad=f");
        }

        @Test
        void unitSettingIsNotValidatedEvenIfUnitIsTable() {
            GenerateValidationTest.this.assertViolation(notBoolean("-lazyLoad", "a")
                    , "-generateType=xlsx", "-template=template.xlsx", "-unit=table", "-unitSetting=nothing.json"
                    , "-lazyLoad=a");
        }
    }

    @Nested
    class Sql {

        @Test
        void templateIsNotRequiredButOpIs() {
            GenerateValidationTest.this.assertViolation("Missing required option: '-op=<op>'", "-generateType=sql");
        }

        @Test
        void commitMustBeBoolean() {
            GenerateValidationTest.this.assertViolation(notBoolean("-commit", "a")
                    , "-generateType=sql", "-op=INSERT", "-commit=a");
        }
    }

    @Nested
    class Settings {

        @Test
        void includeAllColumnsMustBeBoolean() {
            GenerateValidationTest.this.assertViolation(notBoolean("-includeAllColumns", "a")
                    , "-generateType=settings", "-includeAllColumns=a");
        }
    }

    @Nested
    class FixedColumnDef {

        @Test
        void fixedColumnDefOptions() {
            GenerateValidationTest.this.assertViolations(List.of(invalid("-fixedLength", "'a' in '1,a' is not an int")
                            , invalid("-defaultLength", "'b' is not an int")
                            , invalid("-align", "expected one of [left, right] but was 'center'"))
                    , "-generateType=fixedColumnDef", "-fixedLength=1,a", "-defaultLength=b", "-align=center");
        }
    }

    @Nested
    class XlsxTemplate {

        @Test
        void compareRequiresTablesAndKeys() {
            GenerateValidationTest.this.assertViolations(List.of("Missing required option: '-oldTable=<oldTable>'"
                            , "Missing required option: '-newTable=<newTable>'"
                            , "Missing required option: '-keys=<keys>'")
                    , "-generateType=xlsxTemplate", "-templateType=compare");
        }

        @Test
        void tableDoesNotRequireTablesAndKeys() {
            GenerateValidationTest.this.assertViolation(invalid("-parallel", "'a' is not an int")
                    , "-generateType=xlsxTemplate", "-templateType=table", "-parallel=a");
        }
    }
}
