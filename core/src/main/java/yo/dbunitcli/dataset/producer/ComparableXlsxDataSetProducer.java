package yo.dbunitcli.dataset.producer;

import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.SharedStrings;
import org.apache.poi.xssf.model.Styles;
import org.apache.poi.xssf.model.StylesTable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import yo.dbunitcli.common.Source;
import yo.dbunitcli.common.TableMetaDataWithSource;
import yo.dbunitcli.dataset.*;
import yo.dbunitcli.resource.poi.XlsxSchema;

import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public record ComparableXlsxDataSetProducer(ComparableDataSetParam param) implements ComparableDataSetProducer {
    private static final Logger LOGGER = LoggerFactory.getLogger(ComparableXlsxDataSetProducer.class);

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
        return new XlsxTableExecutor(source, this.param, this.param.tableNameFilter(), this.param.xlsxSchema());
    }

    private record XlsxTableExecutor(Source source
            , ComparableDataSetParam param
            , NameFilter sheetNameFilter
            , XlsxSchema schema) implements ComparableTableMappingTask {

        @Override
        public void run(final ComparableTableMappingContext context) {
            ComparableXlsxDataSetProducer.LOGGER.info("produce - start filePath={}", this.source.filePath());
            try (final OPCPackage pkg = OPCPackage.open(this.source.filePath(), PackageAccess.READ)) {
                final ReadOnlySharedStringsTable strings = new ReadOnlySharedStringsTable(pkg, false);
                final XSSFReader xssfReader = new XSSFReader(pkg);
                final StylesTable styles = xssfReader.getStylesTable();
                final XSSFReader.SheetIterator iterator = (XSSFReader.SheetIterator) xssfReader.getSheetsData();
                final TableSeparators tableSeparators = this.targetTableSeparators();
                final boolean excludable = tableSeparators.canExcludeBeforeRead();
                int index = 0;
                while (iterator.hasNext()) {
                    try (final InputStream stream = iterator.next()) {
                        final String sheetName = iterator.getSheetName();
                        final Source sheet = this.source.sheetName(sheetName);
                        if (this.isTargetSheet(sheetName)
                                && !(excludable && tableSeparators.excludesAll(this.sheetCandidates(sheet)))) {
                            ComparableXlsxDataSetProducer.LOGGER.info("produce - start sheetName={},index={}", sheetName, index++);
                            this.processSheet(styles, strings, new XlsxSchemaHandler(context
                                            , this.schema
                                            , this.param.startRow()
                                            , this.param.headerNames()
                                            , this.param.loadData()
                                            , sheet)
                                    , stream);
                            ComparableXlsxDataSetProducer.LOGGER.info("produce - end   sheetName={},index={}", sheetName, index - 1);
                        }
                    }
                }
            } catch (final IOException | SAXException | OpenXML4JException e) {
                throw new AssertionError(e);
            }
            ComparableXlsxDataSetProducer.LOGGER.info("produce - end   filePath={}", this.source.filePath());
        }

        /**
         * シート名だけを先に読み（シートの中身は読まない）、runと同じ絞り込みとスキーマでテーブル名を求める
         */
        @Override
        public Stream<TableMetaDataWithSource> outputTableCandidates() {
            final List<String> sheetNames = new ArrayList<>();
            try (final OPCPackage pkg = OPCPackage.open(this.source.filePath(), PackageAccess.READ)) {
                final XSSFReader.SheetIterator iterator = (XSSFReader.SheetIterator) new XSSFReader(pkg).getSheetsData();
                while (iterator.hasNext()) {
                    try (final InputStream ignored = iterator.next()) {
                        sheetNames.add(iterator.getSheetName());
                    }
                }
            } catch (final IOException | OpenXML4JException e) {
                throw new AssertionError(e);
            }
            return sheetNames.stream()
                    .filter(this::isTargetSheet)
                    .flatMap(sheetName -> this.sheetCandidates(this.source.sheetName(sheetName)));
        }

        private boolean isTargetSheet(final String sheetName) {
            return this.sheetNameFilter.predicate(sheetName) && this.schema.contains(sheetName);
        }

        /**
         * シートから作るテーブルの候補（シートの中身は読まない）
         */
        private Stream<TableMetaDataWithSource> sheetCandidates(final Source sheet) {
            return this.schema.getTableCandidates(this.param.startRow(), this.param.headerNames(), sheet);
        }

        @Override
        public ComparableTableMappingTask with(final ComparableDataSetParam.Builder builder) {
            return new XlsxTableExecutor(this.source, builder.build(), this.sheetNameFilter, this.schema);
        }

        private void processSheet(
                final Styles styles,
                final SharedStrings strings,
                final XSSFSheetXMLHandler.SheetContentsHandler sheetHandler,
                final InputStream sheetInputStream) throws IOException, SAXException {
            final DataFormatter formatter = new DataFormatter();
            final InputSource sheetSource = new InputSource(sheetInputStream);
            try {
                final XMLReader sheetParser = XMLHelper.newXMLReader();
                final ContentHandler handler = new ErrorValueSheetXMLHandler(styles, strings, sheetHandler, formatter);
                sheetParser.setContentHandler(handler);
                sheetParser.parse(sheetSource);
            } catch (final XlsxSchemaHandler.StopSheet e) {
                sheetHandler.endSheet();
            } catch (final ParserConfigurationException e) {
                throw new RuntimeException("SAX parser appears to be broken - " + e.getMessage());
            }
        }
    }

    /**
     * XSSFSheetXMLHandlerはエラー値のセルを「ERROR:#DIV/0!」の形で渡すため、Excelの表示どおり「#DIV/0!」にして渡す
     */
    private static class ErrorValueSheetXMLHandler extends XSSFSheetXMLHandler {
        private final ErrorValueContents contents;

        ErrorValueSheetXMLHandler(final Styles styles, final SharedStrings strings
                , final SheetContentsHandler sheetHandler, final DataFormatter formatter) {
            this(styles, strings, new ErrorValueContents(sheetHandler), formatter);
        }

        private ErrorValueSheetXMLHandler(final Styles styles, final SharedStrings strings
                , final ErrorValueContents contents, final DataFormatter formatter) {
            super(styles, null, strings, contents, formatter, false);
            this.contents = contents;
        }

        @Override
        public void startElement(final String uri, final String localName, final String qName, final Attributes attributes) throws SAXException {
            if ("c".equals(localName)) {
                this.contents.errorCell = "e".equals(attributes.getValue("t"));
            }
            super.startElement(uri, localName, qName, attributes);
        }
    }

    private static class ErrorValueContents implements XSSFSheetXMLHandler.SheetContentsHandler {
        private static final String PREFIX = "ERROR:";
        private final XSSFSheetXMLHandler.SheetContentsHandler delegate;
        private boolean errorCell;

        ErrorValueContents(final XSSFSheetXMLHandler.SheetContentsHandler delegate) {
            this.delegate = delegate;
        }

        @Override
        public void startRow(final int rowNum) {
            this.delegate.startRow(rowNum);
        }

        @Override
        public void endRow(final int rowNum) {
            this.delegate.endRow(rowNum);
        }

        @Override
        public void cell(final String cellReference, final String formattedValue, final XSSFComment comment) {
            final String value = this.errorCell && formattedValue != null && formattedValue.startsWith(ErrorValueContents.PREFIX)
                    ? formattedValue.substring(ErrorValueContents.PREFIX.length())
                    : formattedValue;
            this.delegate.cell(cellReference, value, comment);
        }

        @Override
        public void headerFooter(final String text, final boolean isHeader, final String tagName) {
            this.delegate.headerFooter(text, isHeader, tagName);
        }

        @Override
        public void endSheet() {
            this.delegate.endSheet();
        }
    }
}