package yo.dbunitcli.dataset.compare;

import org.apache.tools.ant.Project;
import org.apache.tools.ant.taskdefs.Delete;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.ITable;
import yo.dbunitcli.dataset.ComparableDataSet;
import yo.dbunitcli.dataset.ComparableTable;
import yo.dbunitcli.dataset.IDataSetConverter;
import yo.dbunitcli.dataset.TableSeparators;
import yo.dbunitcli.resource.FileResources;

import java.io.File;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class DataSetCompare {

    private final ComparableDataSet oldDataSet;

    private final ComparableDataSet newDataSet;

    private final TableSeparators tableSeparators;

    private final IDataSetConverter converter;

    private final Manager manager;

    public DataSetCompare(final DataSetCompareBuilder builder) {
        this.oldDataSet = builder.getOldDataSet();
        this.newDataSet = builder.getNewDataSet();
        this.tableSeparators = builder.getTableSeparators();
        this.converter = builder.getDataSetConverter();
        this.manager = builder.getManager();
    }

    /**
     * 行の差分とCOMPARE_RESULTを1つのデータセットとして出力する（excelTable=SHEETでは同じブックの別シートになる）
     */
    public CompareResult result() {
        this.cleanupDirectory(this.converter.getDir());
        this.converter.startDataSet();
        final CompareResult compareResult = this.manager.exec(this);
        this.writeCompareResult(compareResult.toITable());
        this.converter.endDataSet();
        return compareResult;
    }

    // -exportEmptyTableに関わらず、差分が無くてもCOMPARE_RESULTは出力する
    private void writeCompareResult(final ITable compareResult) {
        try {
            this.converter.startTable(compareResult.getTableMetaData());
            IntStream.range(0, compareResult.getRowCount()).forEach(i -> this.converter.convertRow(compareResult, i));
            this.converter.endTable();
        } catch (final DataSetException e) {
            throw new AssertionError(e);
        }
    }

    protected void cleanupDirectory(final File dir) {
        if (dir.exists()) {
            final Delete delete = new Delete();
            final Project project = new Project();
            project.setName("dbunit-cli");
            project.setBaseDir(FileResources.resultDir());
            project.setProperty("java.io.tmpdir", System.getProperty("java.io.tmpdir"));
            delete.setProject(project);
            delete.setDir(dir);
            delete.execute();
        }
    }

    public ComparableDataSet getOldDataSet() {
        return this.oldDataSet;
    }

    public ComparableDataSet getNewDataSet() {
        return this.newDataSet;
    }

    public IDataSetConverter getConverter() {
        return this.converter;
    }

    public String[] getOldTableNames() {
        return this.getTableNames(this.oldDataSet);
    }

    public String[] getNewTableNames() {
        return this.getTableNames(this.newDataSet);
    }

    protected String[] getTableNames(final ComparableDataSet dataSet) {
        return dataSet.getTableNames();
    }

    public interface Manager {

        default CompareResult exec(final DataSetCompare dataSetCompare) {
            return this.toCompareResult(dataSetCompare.getOldDataSet(), dataSetCompare.getNewDataSet(), this.getStrategies()
                    .map(it -> it.apply(dataSetCompare))
                    .flatMap(Collection::stream)
                    .collect(Collectors.toList()));
        }

        default Stream<Function<DataSetCompare, List<CompareDiff>>> getStrategies() {
            return Stream.of(this.compareTableCount()
                    , this.searchDeleteTables()
                    , this.searchAddTables()
                    , this.searchModifyTables());
        }

        default Function<DataSetCompare, List<CompareDiff>> compareTableCount() {
            return (it) -> {
                final List<CompareDiff> results = new ArrayList<>();
                final int oldTableCounts = it.getOldTableNames().length;
                final int newTableCounts = it.getNewTableNames().length;
                if (oldTableCounts != newTableCounts) {
                    results.add(CompareDiff.Type.TABLE_COUNT.of()
                            .setOldDefine(String.valueOf(oldTableCounts))
                            .setNewDefine(String.valueOf(newTableCounts))
                            .build());
                }
                return results;
            };
        }

        default Function<DataSetCompare, List<CompareDiff>> searchAddTables() {
            return (it) -> {
                final Set<String> oldTables = Arrays.stream(it.getOldTableNames()).collect(Collectors.toSet());
                final Set<String> newTables = Arrays.stream(it.getNewTableNames()).collect(Collectors.toSet());
                return newTables.stream()
                        .filter(table -> !oldTables.contains(table))
                        .map(name -> CompareDiff.Type.TABLE_ADD.of()
                                .setTargetName(name)
                                .setNewDefine(name)
                                .build())
                        .collect(Collectors.toList());
            };
        }

        default Function<DataSetCompare, List<CompareDiff>> searchDeleteTables() {
            return (it) -> {
                final List<CompareDiff> results = new ArrayList<>();
                final Set<String> oldTables = Arrays.stream(it.getOldTableNames()).collect(Collectors.toSet());
                final Set<String> newTables = Arrays.stream(it.getNewTableNames()).collect(Collectors.toSet());
                oldTables.stream()
                        .filter(table -> !newTables.contains(table))
                        .collect(Collectors.toSet())
                        .forEach(name -> results.add(CompareDiff.Type.TABLE_DELETE.of()
                                .setTargetName(name)
                                .setOldDefine(name)
                                .build()));
                return results;
            };
        }

        default Function<DataSetCompare, List<CompareDiff>> searchModifyTables() {
            return (it) -> {
                final List<CompareDiff> results = new ArrayList<>();
                final Set<String> oldTables = Arrays.stream(it.getOldTableNames()).collect(Collectors.toSet());
                final Set<String> newTables = Arrays.stream(it.getNewTableNames()).collect(Collectors.toSet());
                oldTables.stream()
                        .filter(newTables::contains)
                        .forEach(tableName -> {
                            final ComparableTable oldTable = it.getOldDataSet().getTable(tableName);
                            final ComparableTable newTable = it.getNewDataSet().getTable(tableName);
                            if (it.tableSeparators.hasAdditionalSetting(oldTable.getTableMetaData())) {
                                results.addAll(this.compareTable(new TableCompare(oldTable, newTable, it.getConverter())));
                            }
                        });
                return results;
            };
        }

        List<CompareDiff> compareTable(TableCompare tableCompare);

        CompareResult toCompareResult(ComparableDataSet oldDataSet, ComparableDataSet newDataSet, List<CompareDiff> results);
    }

}
