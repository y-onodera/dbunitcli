package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Command;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * convertの検証。-src.*と-result.*の部品のオプションはここで全キーを確かめ、他のコマンドでは代表だけを確かめる
 */
class ConvertValidationTest extends AbstractValidationTest {

    @Override
    Command<?, ?> command() {
        return new Convert();
    }

    @Test
    void violationsOfSrcAndResultAreReportedTogether() {
        this.assertViolations(List.of(notFound("-src.src", "nothing.csv")
                        , invalid("-result.outputEncoding", "unsupported encoding: 'xxx'"))
                , "-src.src=nothing.csv", "-result.outputEncoding=xxx");
    }

    @Test
    void parseErrorShowsPrefixedOptionName() {
        assertTrue(this.violations("-src.srcType=foo").getFirst()
                       .startsWith("Invalid value for option '-src.srcType': expected one of "));
    }

    @Test
    void parseErrorShowsOptionNameAsSpecified() {
        assertTrue(this.violations("-srcType=foo").getFirst()
                       .startsWith("Invalid value for option '-srcType': expected one of "));
    }

    @Test
    void srcTypeNoneIsRejected() {
        this.assertViolation(invalid("-src.srcType"
                        , "expected one of [table, sql, file, dir, csv, csvq, reg, fixed, xls, xlsx] but was 'none'")
                , "-srcType=none");
    }

    @Nested
    class SrcCommon {

        @Test
        void srcNotFound() {
            ConvertValidationTest.this.assertViolation(notFound("-src.src", "nothing.csv"), "-src.src=nothing.csv");
        }

        @Test
        void settingNotFoundIsCheckedForEachCommaSeparatedFile() throws IOException {
            ConvertValidationTest.this.createFile("setting/exists.json", "{}");
            ConvertValidationTest.this.assertViolations(List.of(notFound("-src.setting", "a.json")
                            , notFound("-src.setting", "b.json"))
                    , "-src.setting=a.json, setting/exists.json ,b.json");
        }

        @Test
        void settingEncodingUnsupported() {
            ConvertValidationTest.this.assertViolation(invalid("-src.settingEncoding", "unsupported encoding: 'xxx'")
                    , "-src.settingEncoding=xxx");
        }

        @Test
        void settingTargetOnlyNotBoolean() {
            ConvertValidationTest.this.assertViolation(notBoolean("-src.settingTargetOnly", "yes")
                    , "-src.settingTargetOnly=yes");
        }

        @Test
        void settingTargetOnlyRequiresSetting() {
            ConvertValidationTest.this.assertViolation(
                    "Error: -src.settingTargetOnly=<settingTargetOnly>=true requires -src.setting=<setting>"
                    , "-src.settingTargetOnly=true");
        }

        @Test
        void regTableIncludeAndExcludeInvalidRegex() {
            ConvertValidationTest.this.assertViolations(List.of(
                            invalid("-src.regTableInclude", "invalid regex: '[' (Unclosed character class)")
                            , invalid("-src.regTableExclude", "invalid regex: '(' (Unclosed group)"))
                    , "-src.regTableInclude=[", "-src.regTableExclude=(");
        }

        @Test
        void loadFlagsNotBoolean() {
            ConvertValidationTest.this.assertViolations(List.of(notBoolean("-src.loadData", "a")
                            , notBoolean("-src.loadMetaData", "b")
                            , notBoolean("-src.includeMetaData", "c"))
                    , "-src.loadData=a", "-src.loadMetaData=b", "-src.includeMetaData=c");
        }

        @Test
        void traverseOptions() {
            ConvertValidationTest.this.assertViolations(List.of(notBoolean("-src.recursive", "a")
                            , invalid("-src.regInclude", "invalid regex: '[' (Unclosed character class)")
                            , invalid("-src.regExclude", "invalid regex: '(' (Unclosed group)"))
                    , "-src.recursive=a", "-src.regInclude=[", "-src.regExclude=(");
        }

        @Test
        void traverseOptionsOfDir() {
            ConvertValidationTest.this.assertViolations(List.of(notBoolean("-src.recursive", "a")
                            , invalid("-src.regInclude", "invalid regex: '[' (Unclosed character class)"))
                    , "-src.srcType=dir", "-src.recursive=a", "-src.regInclude=[");
        }
    }

    @Nested
    class SrcCsv {

        @Test
        void encodingUnsupported() {
            ConvertValidationTest.this.assertViolation(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                    , "-src.srcType=csv", "-src.encoding=xxx");
        }

        @Test
        void delimiterMustBeSingleChar() {
            ConvertValidationTest.this.assertViolation(
                    invalid("-src.delimiter", "expected a single character but was ';;'")
                    , "-src.srcType=csv", "-src.delimiter=;;");
        }

        @Test
        void addFileInfoAndIgnoreQuotedNotBoolean() {
            ConvertValidationTest.this.assertViolations(List.of(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                            , notBoolean("-src.addFileInfo", "a")
                            , notBoolean("-src.ignoreQuoted", "b"))
                    , "-src.srcType=csv", "-src.encoding=xxx", "-src.addFileInfo=a", "-src.ignoreQuoted=b");
        }

        @Test
        void startRowMustBeInteger() {
            ConvertValidationTest.this.assertViolation(invalid("-src.startRow", "'a' is not an int")
                    , "-src.srcType=csv", "-src.startRow=a");
        }
    }

    @Nested
    class SrcReg {

        @Test
        void regDataSplitAndHeaderAreRequired() {
            ConvertValidationTest.this.assertViolations(List.of("Missing required option: '-src.regDataSplit=<regDataSplit>'"
                            , "Error: Missing required argument (specify one of these): (-src.regHeaderSplit=<regHeaderSplit> | -src.headerName=<headerName>)")
                    , "-src.srcType=reg");
        }

        @Test
        void regexMustBeValid() {
            ConvertValidationTest.this.assertViolations(List.of(
                            invalid("-src.regDataSplit", "invalid regex: '[' (Unclosed character class)")
                            , invalid("-src.regHeaderSplit", "invalid regex: '(' (Unclosed group)"))
                    , "-src.srcType=reg", "-src.regDataSplit=[", "-src.regHeaderSplit=(");
        }

        @Test
        void headerNameSatisfiesRegHeaderSplit() {
            ConvertValidationTest.this.assertViolation(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                    , "-src.srcType=reg", "-src.regDataSplit=,", "-src.headerName=a,b", "-src.encoding=xxx");
        }
    }

    @Nested
    class SrcFixed {

        @Test
        void fixedLengthAndHeaderNameAreRequired() {
            ConvertValidationTest.this.assertViolations(List.of("Missing required option: '-src.fixedLength=<fixedLength>'"
                            , "Missing required option: '-src.headerName=<headerName>'")
                    , "-src.srcType=fixed");
        }

        @Test
        void fixedLengthMustBeIntegers() {
            ConvertValidationTest.this.assertViolation(invalid("-src.fixedLength", "' a' in '1, a' is not an int")
                    , "-src.srcType=fixed", "-src.fixedLength=1, a", "-src.headerName=x,y");
        }

        @Test
        void fixedLengthCountMustMatchHeaderNameCount() {
            ConvertValidationTest.this.assertViolation(
                    "Error: -src.fixedLength=<fixedLength> count (2) must match -src.headerName=<headerName> count (3)"
                    , "-src.srcType=fixed", "-src.fixedLength=1,2", "-src.headerName=x,y,z");
        }

        @Test
        void fixedLengthTypeIsCaseInsensitive() {
            ConvertValidationTest.this.assertViolation(
                    invalid("-src.fixedLengthType", "expected one of [CHAR, BYTE] (case-insensitive) but was 'word'")
                    , "-src.srcType=fixed", "-src.fixedLength=1", "-src.headerName=x", "-src.fixedLengthType=word");
            ConvertValidationTest.this.assertViolation(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                    , "-src.srcType=fixed", "-src.fixedLength=1", "-src.headerName=x", "-src.fixedLengthType=byte"
                    , "-src.encoding=xxx");
        }
    }

    @Nested
    class SrcExcel {

        @Test
        void xlsxSchemaNotFoundAndStartRow() {
            ConvertValidationTest.this.assertViolations(List.of(invalid("-src.startRow", "'a' is not an int")
                            , notFound("-src.xlsxSchema", "nothing.json"))
                    , "-src.srcType=xlsx", "-src.startRow=a", "-src.xlsxSchema=nothing.json");
        }

        @Test
        void xlsHasSameOptions() {
            ConvertValidationTest.this.assertViolation(notFound("-src.xlsxSchema", "nothing.json")
                    , "-src.srcType=xls", "-src.xlsxSchema=nothing.json");
        }
    }

    @Nested
    class SrcJdbc {

        @Test
        void jdbcUrlOrPropertiesIsRequired() {
            ConvertValidationTest.this.assertViolation(
                    "Error: Missing required argument (specify one of these): (-src.jdbcUrl=<jdbcUrl> | -src.jdbcProperties=<jdbcProperties>)"
                    , "-src.srcType=table");
        }

        @Test
        void jdbcPropertiesNotFound() {
            ConvertValidationTest.this.assertViolation(notFound("-src.jdbcProperties", "nothing.properties")
                    , "-src.srcType=sql", "-src.jdbcProperties=nothing.properties");
        }

        @Test
        void jdbcPropertiesNotFoundIsReportedEvenIfJdbcUrlIsSpecified() {
            ConvertValidationTest.this.assertViolation(notFound("-src.jdbcProperties", "nothing.properties")
                    , "-src.srcType=sql", "-src.jdbcUrl=jdbc:h2:mem:test", "-src.jdbcProperties=nothing.properties");
        }

        @Test
        void jdbcPropertiesWithoutUrl() throws IOException {
            ConvertValidationTest.this.createFile("jdbc.properties", "user=sa\n");
            ConvertValidationTest.this.assertViolation(
                    invalid("-src.jdbcProperties", "url is not defined in 'jdbc.properties'")
                    , "-src.srcType=sql", "-src.jdbcProperties=jdbc.properties");
        }

        @Test
        void useJdbcMetaDataNotBoolean() {
            ConvertValidationTest.this.assertViolation(notBoolean("-src.useJdbcMetaData", "a")
                    , "-src.srcType=sql", "-src.jdbcUrl=jdbc:h2:mem:test", "-src.useJdbcMetaData=a");
        }

        @Test
        void templateRenderOptions() {
            ConvertValidationTest.this.assertViolations(List.of(notFound("-src.templateGroup", "nothing.stg")
                            , invalid("-src.templateVarStart", "expected a single character but was '${'")
                            , invalid("-src.templateVarStop", "expected a single character but was '}}'"))
                    , "-src.srcType=sql", "-src.jdbcUrl=jdbc:h2:mem:test", "-src.templateGroup=nothing.stg"
                    , "-src.templateVarStart=${", "-src.templateVarStop=}}");
        }

        @Test
        void encodingUnsupported() {
            ConvertValidationTest.this.assertViolation(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                    , "-src.srcType=sql", "-src.jdbcUrl=jdbc:h2:mem:test", "-src.encoding=xxx");
        }

        @Test
        void encodingOfTableIsValidatedOnce() {
            ConvertValidationTest.this.assertViolation(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                    , "-src.srcType=table", "-src.jdbcUrl=jdbc:h2:mem:test", "-src.encoding=xxx");
        }

        @Test
        void encodingOverriddenByPrefixedOptionIsValidatedOnce() {
            ConvertValidationTest.this.assertViolation(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                    , "-src.srcType=sql", "-src.jdbcUrl=jdbc:h2:mem:test", "-encoding=yyy", "-src.encoding=xxx");
        }
    }

    @Nested
    class SrcCsvq {

        @Test
        void templateRenderOptions() {
            ConvertValidationTest.this.assertViolations(List.of(invalid("-src.encoding", "unsupported encoding: 'xxx'")
                            , notFound("-src.templateGroup", "nothing.stg"))
                    , "-src.srcType=csvq", "-src.encoding=xxx", "-src.templateGroup=nothing.stg");
        }
    }

    @Nested
    class Result {

        @Test
        void textOptions() {
            ConvertValidationTest.this.assertViolations(List.of(
                            invalid("-result.outputEncoding", "unsupported encoding: 'xxx'")
                            , notBoolean("-result.exportEmptyTable", "a")
                            , notBoolean("-result.exportHeader", "b")
                            , notBoolean("-result.append", "c")
                            , invalid("-result.parallel", "'d' is not an int"))
                    , "-result.resultType=csv", "-result.outputEncoding=xxx", "-result.exportEmptyTable=a"
                    , "-result.exportHeader=b", "-result.append=c", "-result.parallel=d");
        }

        @Test
        void parallelMustBePositive() {
            ConvertValidationTest.this.assertViolation(invalid("-result.parallel", "must be 1 or more but was '0'")
                    , "-result.parallel=0");
        }

        @Test
        void excelTable() {
            ConvertValidationTest.this.assertViolation(
                    invalid("-result.excelTable", "expected one of [SHEET, BOOK] but was 'sheet'")
                    , "-result.resultType=xlsx", "-result.excelTable=sheet");
        }

        @Test
        void excelTableOfXls() {
            ConvertValidationTest.this.assertViolation(
                    invalid("-result.excelTable", "expected one of [SHEET, BOOK] but was 'ROW'")
                    , "-result.resultType=xls", "-result.excelTable=ROW");
        }

        @Test
        void fixed() {
            ConvertValidationTest.this.assertViolations(List.of(
                            invalid("-result.outputEncoding", "unsupported encoding: 'xxx'")
                            , notFound("-result.fixedColumnDef", "nothing.txt")
                            , invalid("-result.fixedLengthType", "expected one of [CHAR, BYTE] (case-insensitive) but was 'word'"))
                    , "-result.resultType=fixed", "-result.outputEncoding=xxx", "-result.fixedColumnDef=nothing.txt"
                    , "-result.fixedLengthType=word");
        }

        @Test
        void formatIsRequired() {
            ConvertValidationTest.this.assertViolation("Missing required option: '-result.format=<format>'"
                    , "-result.resultType=format");
        }

        @Test
        void tableRequiresJdbc() {
            ConvertValidationTest.this.assertViolation(
                    "Error: Missing required argument (specify one of these): (-result.jdbcUrl=<jdbcUrl> | -result.jdbcProperties=<jdbcProperties>)"
                    , "-result.resultType=table");
        }

        @Test
        void tableIgnoresTextOptions() {
            ConvertValidationTest.this.assertViolation(
                    invalid("-result.parallel", "must be 1 or more but was '0'")
                    , "-result.resultType=table", "-result.jdbcUrl=jdbc:h2:mem:test", "-result.exportEmptyTable=a"
                    , "-result.parallel=0");
        }
    }
}
