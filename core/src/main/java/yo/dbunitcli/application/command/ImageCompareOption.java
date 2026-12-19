package yo.dbunitcli.application.command;

import com.github.romankh3.image.comparison.model.Rectangle;
import yo.dbunitcli.Strings;
import yo.dbunitcli.application.dto.ImageCompareDto;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.dataset.compare.ImageCompareBuilder;
import yo.dbunitcli.dataset.compare.PdfCompareManager;

import java.awt.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record ImageCompareOption(
        String prefix
        , String drawExcludedRectangles
        , String threshold
        , String pixelToleranceLevel
        , String allowingPercentOfDifferentPixels
        , String rectangleLineWidth
        , String minimalRectangleSize
        , String maximalRectangleCount
        , String fillDifferenceRectangles
        , String percentOpacityDifferenceRectangles
        , String differenceRectangleColor
        , String excludedAreas
        , String fillExcludedRectangles
        , String percentOpacityExcludedRectangles
        , String excludedRectangleColor
) implements Option {

    // 1つの矩形[x1,y1,x2,y2]。group(1)が座標のカンマ区切り
    private static final String AREA = "\\[((?:\\d+\\.?\\d*,){3}\\d+\\.?\\d*)]";
    private static final Pattern AREA_REGEX = Pattern.compile(AREA);
    // excludedAreas全体の書式（矩形を0個以上連結）
    private static final Pattern AREAS_FORMAT = Pattern.compile("(?:" + AREA + ")*");

    private static final String DEFAULT_THRESHOLD = "5";
    private static final String DEFAULT_PIXEL_TOLERANCE_LEVEL = "0.01";
    private static final String DEFAULT_ALLOWING_PERCENT_OF_DIFFERENT_PIXELS = "0.01";
    private static final String DEFAULT_RECTANGLE_LINE_WIDTH = "1";
    private static final String DEFAULT_MINIMAL_RECTANGLE_SIZE = "1";
    private static final String DEFAULT_MAXIMAL_RECTANGLE_COUNT = "-1";
    private static final String DEFAULT_PERCENT_OPACITY = "20.0";

    // native-imageでリフレクションの設定を要さないよう、java.awt.Colorの定数を列挙する
    private static final Map<String, Color> NAMED_COLORS = new LinkedHashMap<>();

    static {
        NAMED_COLORS.put("white", Color.white);
        NAMED_COLORS.put("lightgray", Color.lightGray);
        NAMED_COLORS.put("gray", Color.gray);
        NAMED_COLORS.put("darkgray", Color.darkGray);
        NAMED_COLORS.put("black", Color.black);
        NAMED_COLORS.put("red", Color.red);
        NAMED_COLORS.put("pink", Color.pink);
        NAMED_COLORS.put("orange", Color.orange);
        NAMED_COLORS.put("yellow", Color.yellow);
        NAMED_COLORS.put("green", Color.green);
        NAMED_COLORS.put("magenta", Color.magenta);
        NAMED_COLORS.put("cyan", Color.cyan);
        NAMED_COLORS.put("blue", Color.blue);
    }

    public ImageCompareOption(final String prefix) {
        this(prefix, new ImageCompareDto());
    }

    public ImageCompareOption(final String prefix, final ImageCompareDto dto) {
        this(prefix
                , Strings.isNotEmpty(dto.getDrawExcludedRectangles()) ? dto.getDrawExcludedRectangles() : "true"
                , dto.getThreshold()
                , dto.getPixelToleranceLevel()
                , dto.getAllowingPercentOfDifferentPixels()
                , dto.getRectangleLineWidth()
                , dto.getMinimalRectangleSize()
                , dto.getMaximalRectangleCount()
                , Strings.isNotEmpty(dto.getFillDifferenceRectangles()) ? dto.getFillDifferenceRectangles() : "false"
                , dto.getPercentOpacityDifferenceRectangles()
                , dto.getDifferenceRectangleColor()
                , dto.getExcludedAreas()
                , Strings.isNotEmpty(dto.getFillExcludedRectangles()) ? dto.getFillExcludedRectangles() : "false"
                , dto.getPercentOpacityExcludedRectangles()
                , dto.getExcludedRectangleColor()
        );
    }

    @Override
    public String getPrefix() {
        return this.prefix;
    }

    /**
     * 書式に合わない矩形は黙って無視されるため、全体が書式どおりであることを確かめる
     */
    @Override
    public List<Violation> validate() {
        return Option.concat(Strings.isEmpty(this.excludedAreas) || this.isCheckedElsewhere("-excludedAreas")
                        || AREAS_FORMAT.matcher(this.excludedAreas).matches()
                        ? List.of()
                        : this.invalidValue("-excludedAreas", "expected [x1,y1,x2,y2] repeated but was '" + this.excludedAreas + "'")
                , this.validateInteger("-threshold", this.threshold)
                , this.validateDecimal("-pixelToleranceLevel", this.pixelToleranceLevel)
                , this.validateDecimal("-allowingPercentOfDifferentPixels", this.allowingPercentOfDifferentPixels)
                , this.validateInteger("-rectangleLineWidth", this.rectangleLineWidth)
                , this.validateInteger("-minimalRectangleSize", this.minimalRectangleSize)
                , this.validateInteger("-maximalRectangleCount", this.maximalRectangleCount)
                , this.validateDecimal("-percentOpacityDifferenceRectangles", this.percentOpacityDifferenceRectangles)
                , this.validateDecimal("-percentOpacityExcludedRectangles", this.percentOpacityExcludedRectangles)
                , this.validateBoolean("-drawExcludedRectangles", this.drawExcludedRectangles)
                , this.validateBoolean("-fillDifferenceRectangles", this.fillDifferenceRectangles)
                , this.validateBoolean("-fillExcludedRectangles", this.fillExcludedRectangles)
                , this.validateColor("-differenceRectangleColor", this.differenceRectangleColor)
                , this.validateColor("-excludedRectangleColor", this.excludedRectangleColor));
    }

    @Override
    public ParametersBuilder toParametersBuilder() {
        return new ParametersBuilder(this.getPrefix())
                .putWithDefault("-threshold", this.threshold, DEFAULT_THRESHOLD)
                .putWithDefault("-pixelToleranceLevel", this.pixelToleranceLevel, DEFAULT_PIXEL_TOLERANCE_LEVEL)
                .putWithDefault("-allowingPercentOfDifferentPixels", this.allowingPercentOfDifferentPixels, DEFAULT_ALLOWING_PERCENT_OF_DIFFERENT_PIXELS)
                .putWithDefault("-rectangleLineWidth", this.rectangleLineWidth, DEFAULT_RECTANGLE_LINE_WIDTH)
                .putWithDefault("-minimalRectangleSize", this.minimalRectangleSize, DEFAULT_MINIMAL_RECTANGLE_SIZE)
                .putWithDefault("-maximalRectangleCount", this.maximalRectangleCount, DEFAULT_MAXIMAL_RECTANGLE_COUNT)
                .put("-excludedAreas", this.excludedAreas)
                .putFlag("-drawExcludedRectangles", this.drawExcludedRectangles)
                .putFlag("-fillExcludedRectangles", this.fillExcludedRectangles)
                .putWithDefault("-percentOpacityExcludedRectangles", this.percentOpacityExcludedRectangles, DEFAULT_PERCENT_OPACITY)
                .put("-excludedRectangleColor", this.excludedRectangleColor)
                .putFlag("-fillDifferenceRectangles", this.fillDifferenceRectangles)
                .putWithDefault("-percentOpacityDifferenceRectangles", this.percentOpacityDifferenceRectangles, DEFAULT_PERCENT_OPACITY)
                .put("-differenceRectangleColor", this.differenceRectangleColor);
    }

    public ImageCompareBuilder createFactoryOf(final CompareOption.Type targetType) {
        final ImageCompareBuilder result = targetType == CompareOption.Type.image ? new ImageCompareBuilder() : PdfCompareManager.builder();
        return result
                .setThreshold(Integer.parseInt(Strings.orDefault(this.threshold, DEFAULT_THRESHOLD)))
                .setPixelToleranceLevel(Double.parseDouble(Strings.orDefault(this.pixelToleranceLevel, DEFAULT_PIXEL_TOLERANCE_LEVEL)))
                .setAllowingPercentOfDifferentPixels(Double.parseDouble(Strings.orDefault(this.allowingPercentOfDifferentPixels, DEFAULT_ALLOWING_PERCENT_OF_DIFFERENT_PIXELS)))
                .setRectangleLineWidth(Integer.parseInt(Strings.orDefault(this.rectangleLineWidth, DEFAULT_RECTANGLE_LINE_WIDTH)))
                .setMinimalRectangleSize(Integer.valueOf(Strings.orDefault(this.minimalRectangleSize, DEFAULT_MINIMAL_RECTANGLE_SIZE)))
                .setMaximalRectangleCount(Integer.valueOf(Strings.orDefault(this.maximalRectangleCount, DEFAULT_MAXIMAL_RECTANGLE_COUNT)))
                .setFillDifferenceRectangles(Boolean.parseBoolean(this.fillDifferenceRectangles))
                .setPercentOpacityDifferenceRectangles(Double.parseDouble(Strings.orDefault(this.percentOpacityDifferenceRectangles, DEFAULT_PERCENT_OPACITY)))
                .setDifferenceRectangleColor(ImageCompareOption.decodeColor(this.differenceRectangleColor, Color.red))
                .setExcludeAreaList(this.excludeAreaList())
                .setDrawExcludedRectangles(Boolean.parseBoolean(this.drawExcludedRectangles))
                .setFillExcludedRectangles(Boolean.parseBoolean(this.fillExcludedRectangles))
                .setPercentOpacityExcludedRectangles(Double.parseDouble(Strings.orDefault(this.percentOpacityExcludedRectangles, DEFAULT_PERCENT_OPACITY)))
                .setExcludedRectangleColor(ImageCompareOption.decodeColor(this.excludedRectangleColor, Color.green))
                ;
    }

    /**
     * 未指定ならdefaultColor。値はvalidate()で検証済みのため、解釈できない値はここに来ない
     */
    private static Color decodeColor(final String value, final Color defaultColor) {
        return Strings.isEmpty(value) ? defaultColor : ImageCompareOption.parseColor(value).orElse(defaultColor);
    }

    /**
     * 色名（大文字小文字を問わない）か、Color.decodeで読める16進（0xRRGGBB・#RRGGBB）
     */
    private static Optional<Color> parseColor(final String value) {
        final String trimmed = value.trim();
        final Color named = NAMED_COLORS.get(trimmed.toLowerCase(Locale.ROOT));
        if (named != null) {
            return Optional.of(named);
        }
        if (!trimmed.startsWith("#") && !trimmed.toLowerCase(Locale.ROOT).startsWith("0x")) {
            return Optional.empty();
        }
        try {
            return Optional.of(Color.decode(trimmed));
        } catch (final NumberFormatException ex) {
            return Optional.empty();
        }
    }

    private List<Violation> validateColor(final String key, final String value) {
        if (Strings.isEmpty(value) || this.isCheckedElsewhere(key) || ImageCompareOption.parseColor(value).isPresent()) {
            return List.of();
        }
        return this.invalidValue(key, "expected a color name " + NAMED_COLORS.keySet()
                + " or hex (0xRRGGBB, #RRGGBB) but was '" + value + "'");
    }

    private List<Rectangle> excludeAreaList() {
        final ArrayList<Rectangle> excludeAreaList = new ArrayList<>();
        if (!Optional.ofNullable(this.excludedAreas).orElse("").isEmpty()) {
            final Matcher m = ImageCompareOption.AREA_REGEX.matcher(this.excludedAreas);
            while (m.find()) {
                final String[] points = m.group(1).split(",");
                excludeAreaList.add(new Rectangle(new BigDecimal(points[0]).intValue()
                        , new BigDecimal(points[1]).intValue()
                        , new BigDecimal(points[2]).intValue()
                        , new BigDecimal(points[3]).intValue()
                ));
            }
        }
        return excludeAreaList;
    }

}
