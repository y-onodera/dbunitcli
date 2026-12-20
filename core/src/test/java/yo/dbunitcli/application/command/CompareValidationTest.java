package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Command;

import java.io.IOException;
import java.util.List;

class CompareValidationTest extends AbstractValidationTest {

    @Override
    Command<?, ?> command() {
        return new Compare();
    }

    @Test
    void resultTypeIsCsvOrExcel() {
        this.assertViolation(invalid("-result.resultType", "expected one of [csv, xls, xlsx] but was 'fixed'")
                , "-resultType=fixed");
        this.assertViolation(invalid("-result.resultType", "expected one of [csv, xls, xlsx] but was 'format'")
                , "-resultType=format", "-result.format=%s");
    }

    /**
     * -expectはnoneで比較を省くが、-new・-oldは読み込みが必須
     */
    @Test
    void srcTypeNoneIsRejectedForNewAndOld() {
        this.assertViolations(List.of(invalid("-new.srcType"
                                , "expected one of [table, sql, file, dir, csv, csvq, reg, fixed, xls, xlsx] but was 'none'")
                        , invalid("-old.srcType"
                                , "expected one of [table, sql, file, dir, csv, csvq, reg, fixed, xls, xlsx] but was 'none'"))
                , "-srcType=none", "-expect.srcType=none");
    }

    /**
     * 接頭辞なしの-settingは-new・-old・-expectのsettingにも渡り、データセットの設定ディレクトリに無ければcompareの設定ディレクトリを探す
     */
    @Test
    void settingIsAlsoValidatedAsNewAndOldSetting() throws IOException {
        this.createFile("option/compare/setting/exists.json", "{}");
        this.assertViolations(List.of(notFound("-setting", "nothing.json")
                        , notFound("-new.setting", "nothing.json")
                        , notFound("-old.setting", "nothing.json"))
                , "-setting=exists.json,nothing.json");
    }

    @Test
    void settingIsAlsoValidatedAsExpectSetting() throws IOException {
        this.createFile("option/compare/setting/exists.json", "{}");
        this.assertViolations(List.of(notFound("-setting", "nothing.json")
                        , notFound("-new.setting", "nothing.json")
                        , notFound("-old.setting", "nothing.json")
                        , notFound("-expect.src", "expect.csv")
                        , notFound("-expect.setting", "nothing.json"))
                , "-setting=exists.json,nothing.json", "-expect.srcType=csv", "-expect.src=expect.csv");
    }

    @Test
    void settingInCompareSettingDirIsUsableByShortName() throws IOException {
        this.createFile("option/compare/setting/keys.json", """
                {"settings":[{"name":"t","keys":["id"]}]}
                """);
        final String newDir = this.createFile("new/t.csv", "id,name\n1,a\n2,b\n").getParent().toString();
        final String oldDir = this.createFile("old/t.csv", "id,name\n2,b\n1,a\n").getParent().toString();
        new Compare().exec(new String[]{"-setting=keys.json", "-new.src=" + newDir, "-old.src=" + oldDir
                , "-result=" + this.workspace.resolve("result")});
    }

    @Test
    void settingEncodingIsAlsoValidatedAsNewOldAndExpectSettingEncoding() {
        this.assertViolations(List.of(invalid("-settingEncoding", "unsupported encoding: 'xxx'")
                        , invalid("-new.settingEncoding", "unsupported encoding: 'xxx'")
                        , invalid("-old.settingEncoding", "unsupported encoding: 'xxx'")
                        , invalid("-expect.settingEncoding", "unsupported encoding: 'xxx'"))
                , "-settingEncoding=xxx", "-expect.srcType=csv");
    }

    @Test
    void createPatchSqlNotBoolean() {
        this.assertViolations(List.of(notBoolean("-createPatchSql", "a"), notFound("-new.src", "nothing"))
                , "-createPatchSql=a", "-new.src=nothing");
    }

    @Test
    void eachDataSetIsValidated() {
        this.assertViolations(List.of(notFound("-new.src", "new.csv")
                        , notFound("-old.src", "old.csv")
                        , notFound("-expect.src", "expect.csv")
                        , invalid("-result.outputEncoding", "unsupported encoding: 'xxx'"))
                , "-new.src=new.csv", "-old.src=old.csv", "-expect.srcType=csv", "-expect.src=expect.csv"
                , "-result.outputEncoding=xxx");
    }

    @Test
    void violationsOfAllComponentsAreReportedTogether() {
        this.assertViolations(List.of(invalid("-new.delimiter", "expected a single character but was ';;'")
                        , "Error: Missing required argument (specify one of these): (-old.regHeaderSplit=<regHeaderSplit> | -old.headerName=<headerName>)"
                        , invalid("-result.parallel", "must be 1 or more but was '0'"))
                , "-new.delimiter=;;", "-old.srcType=reg", "-old.regDataSplit=,"
                , "-result.parallel=0");
    }

    @Nested
    class Image {

        @Test
        void allImageOptions() {
            CompareValidationTest.this.assertViolations(List.of(
                            invalid("-image.excludedAreas", "expected [x1,y1,x2,y2] repeated but was '1,2,3,4'")
                            , invalid("-image.threshold", "'a' is not an int")
                            , invalid("-image.pixelToleranceLevel", "'b' is not a double")
                            , invalid("-image.allowingPercentOfDifferentPixels", "'c' is not a double")
                            , invalid("-image.rectangleLineWidth", "'d' is not an int")
                            , invalid("-image.minimalRectangleSize", "'e' is not an int")
                            , invalid("-image.maximalRectangleCount", "'f' is not an int")
                            , invalid("-image.percentOpacityDifferenceRectangles", "'g' is not a double")
                            , invalid("-image.percentOpacityExcludedRectangles", "'h' is not a double")
                            , notBoolean("-image.drawExcludedRectangles", "i")
                            , notBoolean("-image.fillDifferenceRectangles", "j")
                            , notBoolean("-image.fillExcludedRectangles", "k")
                            , invalid("-image.differenceRectangleColor"
                                    , "expected a color name [white, lightgray, gray, darkgray, black, red, pink, orange, yellow, green, magenta, cyan, blue] or hex (0xRRGGBB, #RRGGBB) but was 'l'")
                            , invalid("-image.excludedRectangleColor"
                                    , "expected a color name [white, lightgray, gray, darkgray, black, red, pink, orange, yellow, green, magenta, cyan, blue] or hex (0xRRGGBB, #RRGGBB) but was 'm'"))
                    , "-targetType=image", "-image.excludedAreas=1,2,3,4", "-image.threshold=a"
                    , "-image.pixelToleranceLevel=b", "-image.allowingPercentOfDifferentPixels=c"
                    , "-image.rectangleLineWidth=d", "-image.minimalRectangleSize=e", "-image.maximalRectangleCount=f"
                    , "-image.percentOpacityDifferenceRectangles=g", "-image.percentOpacityExcludedRectangles=h"
                    , "-image.drawExcludedRectangles=i", "-image.fillDifferenceRectangles=j"
                    , "-image.fillExcludedRectangles=k", "-image.differenceRectangleColor=l"
                    , "-image.excludedRectangleColor=m");
        }

        @Test
        void pdfValidatesImageOptions() {
            CompareValidationTest.this.assertViolation(invalid("-image.threshold", "'a' is not an int")
                    , "-targetType=pdf", "-image.threshold=a");
        }

        @Test
        void dataDoesNotValidateImageOptions() {
            CompareValidationTest.this.assertViolation(notFound("-new.src", "nothing")
                    , "-targetType=data", "-new.src=nothing", "-image.threshold=a");
        }

        @Test
        void imageDataSetIsValidated() {
            CompareValidationTest.this.assertViolations(List.of(notFound("-new.src", "new")
                            , invalid("-old.regInclude", "invalid regex: '[' (Unclosed character class)"))
                    , "-targetType=image", "-new.src=new", "-old.regInclude=[");
        }
    }
}
