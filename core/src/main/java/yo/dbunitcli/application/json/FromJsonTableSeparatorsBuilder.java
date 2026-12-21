package yo.dbunitcli.application.json;

import jakarta.json.*;
import yo.dbunitcli.application.Option;
import yo.dbunitcli.common.TableMetaDataFilter;
import yo.dbunitcli.dataset.*;
import yo.dbunitcli.resource.FileResources;

import java.io.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class FromJsonTableSeparatorsBuilder extends TableSeparators.Builder {

    private static final Pattern CAST_FAILURE = Pattern.compile(
            "Json(Array|Object|String|Number)\\w*Impl\\b\\S* cannot be cast to class jakarta\\.json\\.Json(Array|Object|String|Number)\\b");

    private final String settingEncoding;

    public FromJsonTableSeparatorsBuilder(final String settingEncoding) {
        this.settingEncoding = settingEncoding;
    }

    /**
     * カンマ区切りの設定ファイルを、オプションの基準ディレクトリ（validate・putFileと同じBaseDir）で探して読む
     */
    public TableSeparators build(final String settings, final Option.BaseDir baseDir) throws IOException {
        if (Optional.ofNullable(settings).orElse("").isEmpty()) {
            return this.build((File) null);
        } else {
            return this.build(Arrays.stream(settings.split(","))
                    .map(String::trim)
                    .map(baseDir::search)
                    .toArray(File[]::new));
        }
    }

    public TableSeparators build(final File... settings) {
        TableSeparators result = TableSeparators.NONE;
        for (final File setting : settings) {
            result = result.map(it -> it.add(this.build(setting)));
        }
        return result;
    }

    public TableSeparators build(final File setting) {
        if (setting == null) {
            return TableSeparators.NONE;
        }
        return this.load(setting).build();
    }

    public FromJsonTableSeparatorsBuilder load(final File setting) {
        final JsonObject settingJson;
        try (final JsonReader jsonReader = Json.createReader(new InputStreamReader(new FileInputStream(setting), this.settingEncoding))) {
            settingJson = jsonReader.read().asJsonObject();
        } catch (final IOException e) {
            throw new AssertionError(e);
        } catch (final JsonException | ClassCastException e) {
            throw new InvalidSettingException(setting, FromJsonTableSeparatorsBuilder.reason(e));
        }
        try {
            return this.configureSetting(settingJson)
                    .configureCommonSetting(settingJson)
                    .configureOutputFilter(settingJson)
                    .importSetting(settingJson, setting);
        } catch (final InvalidSettingException e) {
            throw e;
        } catch (final RuntimeException e) {
            throw new InvalidSettingException(setting, FromJsonTableSeparatorsBuilder.reason(e));
        }
    }

    /**
     * 値の型の違いはparssonの実装クラス名が並んだClassCastExceptionになるため、JSONの型名に読み替える
     */
    private static String reason(final RuntimeException e) {
        if (e instanceof ClassCastException) {
            final Matcher matcher = CAST_FAILURE.matcher(String.valueOf(e.getMessage()));
            if (matcher.find()) {
                return "unexpected value type: " + matcher.group(1).toLowerCase() + " found where "
                       + matcher.group(2).toLowerCase() + " expected";
            }
        }
        return e.getMessage();
    }

    /**
     * 設定ファイルの構文や値の型が誤っている。importした先の誤りは、そのファイルのパスで表す
     */
    public static class InvalidSettingException extends RuntimeException {
        public InvalidSettingException(final File setting, final String reason) {
            super("invalid setting file " + setting.getPath() + ": " + reason);
        }
    }

    public FromJsonTableSeparatorsBuilder loadFromClasspath(final String resource) {
        try (final InputStream is = FromJsonTableSeparatorsBuilder.class.getClassLoader().getResourceAsStream(resource);
             final JsonReader jsonReader = Json.createReader(new InputStreamReader(is, this.settingEncoding))) {
            final JsonObject settingJson = jsonReader.read().asJsonObject();
            return this.configureSetting(settingJson)
                    .configureCommonSetting(settingJson)
                    .configureOutputFilter(settingJson);
        } catch (final IOException e) {
            throw new AssertionError(e);
        }
    }

    public FromJsonTableSeparatorsBuilder configureSetting(final JsonObject setting) {
        if (!setting.containsKey("settings")) {
            return this;
        }
        setting.getJsonArray("settings")
                .forEach(v -> this.addSettings(v.asJsonObject()));
        return this;
    }

    protected void addSettings(final JsonObject json) {
        this.addTableSeparate(json, this.getTargetFilter(json));
    }

    protected FromJsonTableSeparatorsBuilder configureCommonSetting(final JsonObject setting) {
        if (setting.containsKey("commonSettings")) {
            setting.getJsonArray("commonSettings")
                    .forEach(v -> this.addCommon(this.getTableSeparator(v.asJsonObject())));
        }
        return this;
    }

    public FromJsonTableSeparatorsBuilder configureOutputFilter(final JsonObject setting) {
        new OutputFilterParser(setting).parse()
                .ifPresent(filter -> this.addFilter(filter, TableSeparators.FilterCombine.AND));
        return this;
    }

    protected FromJsonTableSeparatorsBuilder importSetting(final JsonObject setting, final File file) {
        if (setting.containsKey("import")) {
            setting.getJsonArray("import").forEach(v -> {
                final JsonObject importJson = v.asJsonObject();
                new FromJsonTableSeparatorsBuilder(this.settingEncoding).load(FileResources.searchImportSetting(importJson.getString("path"), file))
                        .appendTo(this, TableSeparators.FilterCombine.of(importJson.getString("outputFilterCombine", "and")));
            });
        }
        return this;
    }

    protected List<String> collectSettings(final JsonObject json, final String key) {
        if (json.containsKey(key)) {
            return this.collectSettings(json.getJsonArray(key));
        }
        return new ArrayList<>();
    }

    protected List<String> collectSettings(final JsonArray keyArray) {
        return IntStream.range(0, keyArray.size())
                .mapToObj(keyArray::getString)
                .collect(Collectors.toList());
    }

    protected ExpressionColumns collectExpressionColumns(final JsonObject json) {
        return new ExpressionColumns.Builder()
                .addExpressions(this.collectExpressions(json, ExpressionColumns.ParameterType.STRING))
                .addExpressions(this.collectExpressions(json, ExpressionColumns.ParameterType.BOOLEAN))
                .addExpressions(this.collectExpressions(json, ExpressionColumns.ParameterType.NUMBER))
                .addExpressions(this.collectExpressions(json, ExpressionColumns.ParameterType.SQL_FUNCTION))
                .build();
    }

    protected ExpressionColumns.Expressions collectExpressions(final JsonObject json, final ExpressionColumns.ParameterType type) {
        final Map<String, String> result = new LinkedHashMap<>();
        if (json.containsKey(type.keyName())) {
            json.getJsonObject(type.keyName()).forEach((key, value) -> result.put(key, ((JsonString) value).getString()));
        }
        return new ExpressionColumns.Expressions(type, result);
    }

    protected List<String> collectFilters(final JsonObject settingJson) {
        if (settingJson.containsKey("filter")) {
            return this.collectSettings(settingJson, "filter");
        }
        return new ArrayList<>();
    }

    protected void appendTo(final FromJsonTableSeparatorsBuilder other, final TableSeparators.FilterCombine combine) {
        final TableSeparators imported = this.build();
        other.add(imported.filter(TableSeparator.ACCEPT_ALL));
        other.addFilter(imported.filter(), combine);
    }

    protected void addTableSeparate(final JsonObject json, final TableMetaDataFilter tableMetaDataFilter) {
        if (json.containsKey("innerJoin")) {
            this.addJoin(this.getJoin(json.getJsonObject("innerJoin")
                    , ComparableTableJoin.innerJoin(this.getJoinOn(json.getJsonObject("innerJoin")))
                    , this.getTableSeparators(json, tableMetaDataFilter)));
        } else if (json.containsKey("outerJoin")) {
            this.addJoin(this.getJoin(json.getJsonObject("outerJoin")
                    , ComparableTableJoin.outerJoin(this.getJoinOn(json.getJsonObject("outerJoin")))
                    , this.getTableSeparators(json, tableMetaDataFilter)));
        } else if (json.containsKey("fullJoin")) {
            this.addJoin(this.getJoin(json.getJsonObject("fullJoin")
                    , ComparableTableJoin.fullJoin(this.getJoinOn(json.getJsonObject("fullJoin")))
                    , this.getTableSeparators(json, tableMetaDataFilter)));
        } else {
            this.addSettings(this.getTableSeparators(json, tableMetaDataFilter));
        }
    }

    protected List<TableSeparator> getTableSeparators(final JsonObject settingJson, final TableMetaDataFilter tableMetaDataFilter) {
        if (settingJson.containsKey("separate")) {
            final JsonArray expressions = settingJson.getJsonArray("separate");
            return IntStream.range(0, expressions.size())
                    .mapToObj(expressions::getJsonObject)
                    .map(separate -> this.getTableSeparator(separate, tableMetaDataFilter))
                    .collect(Collectors.toList());
        }
        return List.of(this.getTableSeparator(settingJson, tableMetaDataFilter));
    }

    protected TableSeparator getTableSeparator(final JsonObject settingJson) {
        return this.getTableSeparator(settingJson, this.getTargetFilter(settingJson));
    }

    protected TableSeparator getTableSeparator(final JsonObject settingJson, final TableMetaDataFilter tableMetaDataFilter) {
        return TableSeparator.builder()
                .setTargetFilter(tableMetaDataFilter)
                .setSplitter(this.getSplitter(settingJson))
                .setComparisonKeys(this.collectSettings(settingJson, "keys"))
                .setExpressionColumns(this.collectExpressionColumns(settingJson))
                .setIncludeColumns(this.collectSettings(settingJson, "include"))
                .setExcludeColumns(this.collectSettings(settingJson, "exclude"))
                .setOrderColumns(this.collectSettings(settingJson, "order"))
                .setFilter(this.collectFilters(settingJson))
                .setDistinct(this.isDistinct(settingJson))
                .build();
    }

    protected TableMetaDataFilter getTargetFilter(final JsonObject settingJson) {
        if (settingJson.containsKey("name")) {
            return new TableMetaDataFilterParser(settingJson, "name").parseEquals();
        } else if (settingJson.containsKey("pattern")) {
            return new TableMetaDataFilterParser(settingJson, "pattern").parsePattern();
        } else if (settingJson.containsKey("innerJoin")
                || settingJson.containsKey("outerJoin")
                || settingJson.containsKey("fullJoin")) {
            return TableSeparator.REJECT_ALL;
        }
        return TableSeparator.ACCEPT_ALL;
    }

    protected boolean isDistinct(final JsonObject settingJson) {
        if (settingJson.containsKey("distinct")) {
            return settingJson.getBoolean("distinct");
        }
        return false;
    }

    protected TableSplitter getSplitter(final JsonObject json) {
        if (json.containsKey("split")) {
            final JsonObject split = json.getJsonObject("split");
            if (!split.containsKey("limit")) {
                throw new IllegalArgumentException("'split' requires 'limit'");
            }
            final List<String> breakKeys = new ArrayList<>();
            if (split.containsKey("breakKey")) {
                final JsonArray breakKey = split.getJsonArray("breakKey");
                breakKeys.addAll(IntStream.range(0, breakKey.size())
                        .mapToObj(breakKey::getString)
                        .toList());
            }
            return new TableSplitter.Builder()
                    .setRenameFunction(this.getRenameFunctionBuilder(split)
                            .setSplit(true)
                            .build())
                    .setLimit(split.getInt("limit"))
                    .setBreakKeys(breakKeys)
                    .build();
        } else if (json.containsKey("tableName") || json.containsKey("prefix") || json.containsKey("suffix")) {
            return new TableSplitter.Builder()
                    .setRenameFunction(this.getRenameFunctionBuilder(json)
                            .setSplit(false)
                            .build())
                    .build();
        }
        return TableSplitter.NONE;
    }

    protected TableRenameStrategy.ReplaceFunction.Builder getRenameFunctionBuilder(final JsonObject json) {
        return new TableRenameStrategy.ReplaceFunction.Builder()
                .setNewName(json.containsKey("tableName") ? json.getString("tableName") : "")
                .setPrefix(json.containsKey("prefix") ? json.getString("prefix") : "")
                .setSuffix(json.containsKey("suffix") ? json.getString("suffix") : "");
    }

    protected ComparableTableJoinCondition getJoin(final JsonObject json, final ComparableTableJoin.Strategy strategy, final List<TableSeparator> tableSeparator) {
        return ComparableTableJoinCondition.builder()
                .setLeft(json.getString("left"))
                .setRight(json.getString("right"))
                .setLeftFilePath(json.getString("filePath", null))
                .setRightFilePath(json.getString("rightFilePath", json.getString("filePath", null)))
                .setStrategy(strategy)
                .addTableSeparators(tableSeparator)
                .build();
    }

    protected ComparableTableJoin.ConditionBuilder getJoinOn(final JsonObject json) {
        if (json.containsKey("column")) {
            final JsonArray columns = json.getJsonArray("column");
            return ComparableTableJoin.equals(IntStream.range(0, columns.size())
                    .mapToObj(columns::getString)
                    .collect(Collectors.toSet()));
        }
        return ComparableTableJoin.eval(json.getString("on"));
    }

}
