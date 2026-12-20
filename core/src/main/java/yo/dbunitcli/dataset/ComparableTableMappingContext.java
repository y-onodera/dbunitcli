package yo.dbunitcli.dataset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import yo.dbunitcli.common.TableMetaDataWithSource;

import java.util.*;

public record ComparableTableMappingContext(TableSeparators tableSeparators
        , IDataSetConverter converter
        , TreeMap<String, ComparableTable> tableMap
        , WrittenTables written
        , List<ComparableTableJoin> joins
        , List<ComparableTableMappingTask> sources
        , List<JoinInput> joinInputs) {

    private static final Logger LOGGER = LoggerFactory.getLogger(ComparableTableMappingContext.class);

    public ComparableTableMappingContext(final TableSeparators tableSeparators, final IDataSetConverter converter) {
        this(tableSeparators, converter, new TreeMap<>(), new WrittenTables(), tableSeparators.joins(), List.of(), new ArrayList<>());
    }

    /**
     * 同じ読込で、書いたテーブルにtaskが行を入れたと記録するコンテキスト（{@link WrittenTables#sources}）
     */
    public ComparableTableMappingContext withSource(final ComparableTableMappingTask task) {
        return new ComparableTableMappingContext(this.tableSeparators, this.converter, this.tableMap, this.written
                , this.joins, List.of(task), this.joinInputs);
    }

    public void open() {
        if (this.converter != null) {
            this.converter.startDataSet();
        }
    }

    public ComparableTableMapper createMapper(final TableMetaDataWithSource metaData) {
        return new ComparableTableMapperBuilder()
                .setConverter(this.converter)
                .setWritten(this.written)
                .setJoins(this.joins)
                .setSources(this.sources)
                .build(this.tableSeparators.getAddSettingTableMetaData(metaData));
    }

    public TreeMap<String, ComparableTable> close() {
        this.flushPendingTables();
        this.processExecutableJoins(this.joins);
        this.putUnusedJoinInputs();
        this.warnJoinsOnSplitTables();
        this.excludeUnusedJoinInputs();
        if (this.converter != null) {
            this.tableMap.values().forEach(this.converter::convert);
            this.converter.endDataSet();
            return new TreeMap<>();
        }
        return this.tableMap;
    }

    /**
     * 確定を待っている行（行を保持するテーブル）を、テーブルごとにまとめて1回だけ確定させ（分割するテーブルは並べ替えて分割し）、
     * 読込の結果に入れる。joinに関係するテーブルは1つ目のテーブルをjoinへ渡し、読込の結果にはjoinが終わってから入れる
     */
    private void flushPendingTables() {
        this.written.takePendingTables().forEach(pending -> {
            final List<ComparableTable> tables = pending.tables();
            tables.forEach(table -> {
                if (pending.joins().isEmpty()) {
                    this.tableMap.put(table.getTableName(), table);
                } else {
                    this.joinInputs.add(new JoinInput(table, Set.copyOf(pending.joins()), pending.sources()));
                }
                if (pending.isSplit()) {
                    this.written.putSplitTable(table.getTableName(), pending.groupTableName());
                }
            });
            pending.joins().forEach(join -> join.setIfRelated(tables.getFirst()));
        });
    }

    /**
     * どのjoinでも使われなかったjoinの元テーブルを読込の結果に入れる。同じテーブル名のテーブルがあれば行をつなげる
     * （joinのfilePath/rightFilePathに合わないファイルの行は、joinの元テーブルと別にためているため）
     */
    private void putUnusedJoinInputs() {
        this.joinInputs.stream()
                .filter(input -> input.joins().stream().noneMatch(ComparableTableJoin::isExecuted))
                .forEach(input -> {
                    this.written.wrote(input.table().getTableName(), input.sources());
                    this.tableMap.merge(input.table().getTableName(), input.table(), (current, added) ->
                            new ComparableTable.Builder(current.getTableMetaData())
                                    .setRows(AddSettingTableMetaData.Rows.concat(List.of(current.getRows(), added.getRows())))
                                    .build());
                });
        this.joinInputs.clear();
    }

    /**
     * 分割するテーブル（分割前・分割後のどちらの名前でも）はjoinの左右に使えない。そのため実行できなかったjoinを警告する
     */
    private void warnJoinsOnSplitTables() {
        this.joins.stream()
                  .filter(join -> !join.isExecutable())
                  .map(ComparableTableJoin::getCondition)
                  .filter(it -> this.written.isSplitTableName(it.left()) || this.written.isSplitTableName(it.right()))
                  .forEach(it -> LOGGER.warn("join(left={}, right={}) is not executed. a split table cannot be joined.", it.left(), it.right()));
    }

    /**
     * joinで使われずに残った元テーブル（相手のテーブルが無かったもの）のうち、読込時に出力の絞り込みで除くと決めたものを除く
     */
    private void excludeUnusedJoinInputs() {
        this.tableMap.values().removeIf(table -> table.getTableMetaData().isOutputExcluded());
    }

    private void processExecutableJoins(final List<ComparableTableJoin> remaining) {
        remaining.stream()
                .filter(ComparableTableJoin::isExecutable)
                .findFirst()
                .ifPresent(join -> {
                    LOGGER.debug("startTableJoin(join={}) - start", join);
                    final List<ComparableTableJoin> newRemaining = remaining.stream()
                            .filter(it -> !it.equals(join))
                            .toList();
                    final ComparableTableMapper joinMapper = new ComparableTableMapperBuilder()
                            .setConverter(this.converter)
                            .setWritten(this.written)
                            .setJoins(newRemaining)
                            // joinの出力テーブルには、左右のテーブルに行を入れたタスクが行を入れたものとする
                            .setSources(this.joinInputs.stream()
                                    .filter(input -> input.joins().contains(join))
                                    .flatMap(input -> input.sources().stream())
                                    .distinct()
                                    .toList())
                            .build(this.tableSeparators.getAddSettingTableMetaData(join));
                    joinMapper.startTable();
                    join.execute().forEach(joinMapper::addRow);
                    join.executed();
                    joinMapper.endTable();
                    this.flushPendingTables();
                    this.processExecutableJoins(newRemaining);
                });
    }

    /**
     * joinの元テーブル（joinが使えば読込の結果に入れず、joinの結果に置き換える）
     */
    public record JoinInput(ComparableTable table, Set<ComparableTableJoin> joins, List<ComparableTableMappingTask> sources) {
    }
}
