package yo.dbunitcli.resource.poi.jxls;

import org.apache.poi.ss.usermodel.ConditionalFormatting;
import org.apache.poi.ss.usermodel.SheetConditionalFormatting;
import org.apache.poi.ss.usermodel.Workbook;
import org.jxls.common.PublicContext;
import org.jxls.transform.PreWriteAction;
import org.jxls.transform.Transformer;
import org.jxls.transform.poi.PoiTransformer;

import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 適用先のセルが1つも出力されなかった条件付き書式（jx:each が0件など）は範囲が空になり、
 * xlsx は Excel で修復対象に、xls は書き込み時に例外になるため、書き込み前に取り除く。
 * 空の範囲は xls では要素0、xlsx では行・列が -1 の範囲として返る
 */
public class RemoveEmptyConditionalFormattingAction implements PreWriteAction {

    private static boolean isEmpty(final ConditionalFormatting formatting) {
        return Stream.of(formatting.getFormattingRanges())
                .allMatch(range -> range.getFirstRow() < 0 || range.getFirstColumn() < 0);
    }

    @Override
    public void preWrite(final Transformer transformer, final PublicContext context) {
        if (!(transformer instanceof final PoiTransformer poiTransformer)) {
            return;
        }
        final Workbook workbook = poiTransformer.getWorkbook();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            final SheetConditionalFormatting formatting = workbook.getSheetAt(i).getSheetConditionalFormatting();
            IntStream.range(0, formatting.getNumConditionalFormattings())
                    .filter(index -> RemoveEmptyConditionalFormattingAction.isEmpty(formatting.getConditionalFormattingAt(index)))
                    .boxed()
                    .toList()
                    .reversed()
                    .forEach(formatting::removeConditionalFormatting);
        }
    }
}
