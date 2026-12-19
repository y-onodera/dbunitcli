package yo.dbunitcli.dataset.producer;

import org.apache.poi.hssf.eventusermodel.*;
import org.apache.poi.hssf.eventusermodel.dummyrecord.LastCellOfRowDummyRecord;
import org.apache.poi.hssf.eventusermodel.dummyrecord.MissingCellDummyRecord;
import org.apache.poi.hssf.record.*;
import org.apache.poi.hssf.record.Record;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.util.CellAddress;
import org.apache.poi.ss.util.CellReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import yo.dbunitcli.common.Source;
import yo.dbunitcli.common.TableMetaDataWithSource;
import yo.dbunitcli.dataset.*;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public record ComparableXlsDataSetProducer(ComparableDataSetParam param) implements ComparableDataSetProducer {

    private static final Logger LOGGER = LoggerFactory.getLogger(ComparableXlsDataSetProducer.class);

    @Override
    public Stream<Source> getSourceStream() {
        return this.getSrcFiles()
                .map(this::getSource);
    }

    @Override
    public boolean isParallelizableSource() {
        return true;
    }

    @Override
    public ComparableTableMappingTask createTableMappingTask(final Source source) {
        return new XlsTableExecutor(source, this.param, this.param.tableNameFilter());
    }

    private static class XlsTableExecutor extends ExcelMappingDataSetProducer implements ComparableTableMappingTask, HSSFListener {
        private final Source source;
        private final ComparableDataSetParam param;
        private final NameFilter sheetNameFilter;
        private int lastRowNumber;
        private SSTRecord sstRecord;
        private FormatTrackingHSSFListener formatListener;
        private File sourceFile;
        private int sheetIndex = -1;
        private BoundSheetRecord[] orderedBSRs;
        private List<BoundSheetRecord> boundSheetRecords = new ArrayList<>();
        private int nextRow;
        private int nextColumn;
        private boolean outputNextStringRecord;
        /**
         * 出力の絞り込みで除かれるシートを読まずに済ませられるか（タスクごとに1回だけ求める）
         */
        private final boolean excludable;

        XlsTableExecutor(final Source source, final ComparableDataSetParam param, final NameFilter sheetNameFilter) {
            super(param.xlsxSchema(), param.startRow(), param.headerNames(), param.loadData(), param.addFileInfo());
            this.source = source;
            this.param = param;
            this.sheetNameFilter = sheetNameFilter;
            this.excludable = param.tableSeparators().canExcludeBeforeRead();
        }

        @Override
        public Source source() {
            return this.source;
        }

        @Override
        public ComparableDataSetParam param() {
            return this.param;
        }

        @Override
        public void run(final ComparableTableMappingContext context) {
            this.sourceFile = new File(this.source.filePath());
            this.context = context;
            ComparableXlsDataSetProducer.LOGGER.info("produce - start fileName={}", this.sourceFile);
            try (final POIFSFileSystem newFs = new POIFSFileSystem(this.sourceFile, true)) {
                this.rowsTableBuilder = null;
                this.randomCellRecordBuilder = null;
                this.sheetIndex = -1;
                this.boundSheetRecords = new ArrayList<>();
                this.orderedBSRs = null;
                final MissingRecordAwareHSSFListener listener = new MissingRecordAwareHSSFListener(this);
                this.formatListener = new FormatTrackingHSSFListener(listener);

                final HSSFEventFactory factory = new HSSFEventFactory();
                final HSSFRequest request = new HSSFRequest();
                request.addListenerForAllRecords(this.formatListener);
                factory.processWorkbookEvents(request, newFs);
                this.handleSheetEnd();
                ComparableXlsDataSetProducer.LOGGER.info("produce - end   sheetName={},index={}", this.orderedBSRs[this.sheetIndex].getSheetname(), this.sheetIndex);
            } catch (final IOException e) {
                throw new AssertionError(e);
            }
            ComparableXlsDataSetProducer.LOGGER.info("produce - end   fileName={}", this.sourceFile);
        }

        /**
         * ブック先頭のシート一覧（BoundSheetRecord）だけを読み（最初のシートに達したら打ち切る）、
         * runと同じ絞り込みとスキーマでテーブル名を求める
         */
        @Override
        public Stream<TableMetaDataWithSource> outputTableCandidates() {
            final File file = new File(this.source.filePath());
            final List<String> sheetNames = new ArrayList<>();
            try (final POIFSFileSystem fs = new POIFSFileSystem(file, true)) {
                final HSSFRequest request = new HSSFRequest();
                request.addListenerForAllRecords(new AbortableHSSFListener() {
                    @Override
                    public short abortableProcessRecord(final Record record) {
                        if (record instanceof final BoundSheetRecord boundSheet) {
                            sheetNames.add(boundSheet.getSheetname());
                        } else if (record instanceof final BOFRecord bof && bof.getType() == BOFRecord.TYPE_WORKSHEET) {
                            return 1;
                        }
                        return 0;
                    }
                });
                new HSSFEventFactory().abortableProcessWorkbookEvents(request, fs);
            } catch (final IOException | HSSFUserException e) {
                throw new AssertionError(e);
            }
            return sheetNames.stream()
                    .filter(this.sheetNameFilter::predicate)
                    .flatMap(sheetName -> this.sheetCandidates(new Source(file, this.addFileInfo).sheetName(sheetName)));
        }

        /**
         * シートから作るテーブルの候補（シートの中身は読まない）
         */
        private Stream<TableMetaDataWithSource> sheetCandidates(final Source sheet) {
            return this.param.xlsxSchema().getTableCandidates(this.param.startRow(), this.headerNames, sheet);
        }

        @Override
        public ComparableTableMappingTask with(final ComparableDataSetParam.Builder builder) {
            return new XlsTableExecutor(this.source, builder.build(), this.sheetNameFilter);
        }

        @Override
        public void processRecord(final Record record) {
            int thisRow = -1;
            int thisColumn = -1;
            String thisStr = null;

            switch (record.getSid()) {
                case BoundSheetRecord.sid:
                    this.boundSheetRecords.add((BoundSheetRecord) record);
                    break;
                case BOFRecord.sid:
                    final BOFRecord br = (BOFRecord) record;
                    if (br.getType() == BOFRecord.TYPE_WORKSHEET) {
                        this.handleSheetEnd();
                        // Output the worksheet name
                        // Works by ordering the BSRs by the location of
                        //  their BOFRecords, and then knowing that we
                        //  process BOFRecords in byte offset order
                        this.sheetIndex++;
                        if (this.orderedBSRs == null) {
                            this.orderedBSRs = BoundSheetRecord.orderByBofPosition(this.boundSheetRecords);
                        } else {
                            ComparableXlsDataSetProducer.LOGGER.info("produce - end   sheetName={},index={}", this.orderedBSRs[this.sheetIndex - 1].getSheetname(), this.sheetIndex - 1);
                        }
                        final String tableName = this.orderedBSRs[this.sheetIndex].getSheetname();
                        final Source sheet = new Source(this.sourceFile, this.addFileInfo).sheetName(tableName);
                        if (this.sheetNameFilter.predicate(tableName)
                                && !(this.excludable && this.targetTableSeparators().excludesAll(this.sheetCandidates(sheet)))) {
                            this.handleSheetStart(this.headerNames, sheet);
                            ComparableXlsDataSetProducer.LOGGER.info("produce - start sheetName={},index={}", tableName, this.sheetIndex);
                        }
                    }
                    break;

                case SSTRecord.sid:
                    this.sstRecord = (SSTRecord) record;
                    break;

                case BlankRecord.sid:
                    final BlankRecord blankRec = (BlankRecord) record;

                    thisRow = blankRec.getRow();
                    thisColumn = blankRec.getColumn();
                    thisStr = "";
                    break;
                case BoolErrRecord.sid:
                    final BoolErrRecord boolErrorRec = (BoolErrRecord) record;

                    thisRow = boolErrorRec.getRow();
                    thisColumn = boolErrorRec.getColumn();
                    // Excelの表示どおり、真偽値はTRUE/FALSE、エラー値は#DIV/0!などにする
                    thisStr = boolErrorRec.isBoolean()
                            ? String.valueOf(boolErrorRec.getBooleanValue()).toUpperCase()
                            : FormulaError.forInt(boolErrorRec.getErrorValue()).getString();
                    break;

                case FormulaRecord.sid:
                    final FormulaRecord formulaRec = (FormulaRecord) record;
                    thisRow = formulaRec.getRow();
                    thisColumn = formulaRec.getColumn();
                    if (formulaRec.hasCachedResultString()) {
                        // Formula result is a string
                        // This is stored in the next record
                        this.outputNextStringRecord = true;
                        this.nextRow = thisRow;
                        this.nextColumn = thisColumn;
                    } else {
                        thisStr = this.formatListener.formatNumberDateCell(formulaRec);
                    }
                    break;
                case StringRecord.sid:
                    if (this.outputNextStringRecord) {
                        // String for formula
                        final StringRecord srec = (StringRecord) record;
                        thisStr = srec.getString();
                        thisRow = this.nextRow;
                        thisColumn = this.nextColumn;
                        this.outputNextStringRecord = false;
                    }
                    break;
                case LabelRecord.sid:
                    final LabelRecord labelRec = (LabelRecord) record;
                    thisRow = labelRec.getRow();
                    thisColumn = labelRec.getColumn();
                    thisStr = labelRec.getValue();
                    break;
                case LabelSSTRecord.sid:
                    final LabelSSTRecord labelSSTRec = (LabelSSTRecord) record;

                    thisRow = labelSSTRec.getRow();
                    thisColumn = labelSSTRec.getColumn();
                    if (this.sstRecord == null) {
                        thisStr = "(No SST Record, can't identify string)";
                    } else {
                        thisStr = this.sstRecord.getString(labelSSTRec.getSSTIndex()).toString();
                    }
                    break;
                case NoteRecord.sid:
                    // note ignore
                    break;
                case NumberRecord.sid:
                    final NumberRecord numRec = (NumberRecord) record;

                    thisRow = numRec.getRow();
                    thisColumn = numRec.getColumn();

                    // Format
                    thisStr = this.formatListener.formatNumberDateCell(numRec);
                    break;
                case RKRecord.sid:
                    // rk ignore
                    break;
                default:
                    break;
            }

            // Handle missing column
            if (record instanceof final MissingCellDummyRecord mc) {
                thisRow = mc.getRow();
                thisColumn = mc.getColumn();
                thisStr = "";
            }
            if (this.randomCellRecordBuilder != null && thisStr != null) {
                final String cellReference = new CellAddress(thisRow, thisColumn).formatAsString();
                final CellReference reference = new CellReference(cellReference);
                this.handleCellValue(thisColumn, thisStr, reference);
            }
            // Update column and row count
            if (thisRow > -1) {
                this.lastRowNumber = thisRow;
            }
            // Handle end of row
            if (record instanceof LastCellOfRowDummyRecord) {
                this.addNewRowToRowsTable(this.lastRowNumber);
            }
        }
    }

}
