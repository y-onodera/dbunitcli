package yo.dbunitcli.application.command;

import org.junit.jupiter.api.Test;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.application.dto.ImageCompareDto;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 色の検証は{@link OptionEdgeCaseTest}で確かめる
 */
class ImageCompareOptionTest {

    private static List<String> messages(final ImageCompareDto dto) {
        return new ImageCompareOption("image", dto).validate().stream().map(Option.Violation::message).toList();
    }

    @Test
    void defaultIsValid() {
        assertEquals(List.of(), messages(new ImageCompareDto()));
    }

    @Test
    void specifiedValidValuesAreValid() {
        final ImageCompareDto dto = new ImageCompareDto();
        dto.setExcludedAreas("[0,0,10,10][1.5,2,3,4.5]");
        dto.setThreshold("3");
        dto.setPixelToleranceLevel("0.1");
        dto.setAllowingPercentOfDifferentPixels("1");
        dto.setRectangleLineWidth("2");
        dto.setMinimalRectangleSize("5");
        dto.setMaximalRectangleCount("-1");
        dto.setPercentOpacityDifferenceRectangles("50.5");
        dto.setPercentOpacityExcludedRectangles("10");
        dto.setDrawExcludedRectangles("false");
        dto.setFillDifferenceRectangles("true");
        dto.setFillExcludedRectangles("true");
        assertEquals(List.of(), messages(dto));
    }

    @Test
    void excludedAreasMustBeRectangles() {
        final ImageCompareDto dto = new ImageCompareDto();
        dto.setExcludedAreas("[0,0,10][1,1,2,2]");
        assertEquals(List.of("Invalid value for option '-image.excludedAreas': expected [x1,y1,x2,y2] repeated but was '[0,0,10][1,1,2,2]'")
                , messages(dto));
    }

    @Test
    void invalidValuesAreInvalid() {
        final ImageCompareDto dto = new ImageCompareDto();
        dto.setThreshold("a");
        dto.setPixelToleranceLevel("b");
        dto.setAllowingPercentOfDifferentPixels("c");
        dto.setRectangleLineWidth("1.5");
        dto.setMinimalRectangleSize("d");
        dto.setMaximalRectangleCount("e");
        dto.setPercentOpacityDifferenceRectangles("f");
        dto.setPercentOpacityExcludedRectangles("g");
        dto.setDrawExcludedRectangles("h");
        dto.setFillDifferenceRectangles("i");
        dto.setFillExcludedRectangles("j");
        assertEquals(List.of("Invalid value for option '-image.threshold': 'a' is not an int"
                        , "Invalid value for option '-image.pixelToleranceLevel': 'b' is not a double"
                        , "Invalid value for option '-image.allowingPercentOfDifferentPixels': 'c' is not a double"
                        , "Invalid value for option '-image.rectangleLineWidth': '1.5' is not an int"
                        , "Invalid value for option '-image.minimalRectangleSize': 'd' is not an int"
                        , "Invalid value for option '-image.maximalRectangleCount': 'e' is not an int"
                        , "Invalid value for option '-image.percentOpacityDifferenceRectangles': 'f' is not a double"
                        , "Invalid value for option '-image.percentOpacityExcludedRectangles': 'g' is not a double"
                        , "Invalid value for option '-image.drawExcludedRectangles': 'h' is not a boolean"
                        , "Invalid value for option '-image.fillDifferenceRectangles': 'i' is not a boolean"
                        , "Invalid value for option '-image.fillExcludedRectangles': 'j' is not a boolean")
                , messages(dto));
    }
}
