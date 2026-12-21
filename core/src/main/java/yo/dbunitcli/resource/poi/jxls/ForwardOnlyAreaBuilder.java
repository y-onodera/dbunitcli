package yo.dbunitcli.resource.poi.jxls;

import org.jxls.area.Area;
import org.jxls.builder.xls.XlsCommentAreaBuilder;
import org.jxls.command.Command;
import org.jxls.command.EachCommand;
import org.jxls.command.GridCommand;
import org.jxls.common.AreaListener;
import org.jxls.common.CellRef;
import org.jxls.common.Context;
import org.jxls.transform.Transformer;

import java.util.List;

/**
 * ストリーミング出力で、行数が増えないエリアだけ forward only を外す。
 * XlsArea は forward only のとき、コマンドと同じ行でコマンドより右のセルを出力しないため
 */
public class ForwardOnlyAreaBuilder extends XlsCommentAreaBuilder {

    @Override
    public List<Area> build(final Transformer transformer, final boolean clearTemplateCells) {
        final List<Area> result = super.build(transformer, clearTemplateCells);
        if (transformer instanceof final UserFormulasValueClearStreamingPoiTransformer streaming) {
            result.forEach(area -> ForwardOnlyAreaBuilder.addListener(area, streaming));
        }
        return result;
    }

    private static void addListener(final Area area, final UserFormulasValueClearStreamingPoiTransformer transformer) {
        final boolean forwardOnly = ForwardOnlyAreaBuilder.hasRowGrowingCommand(area);
        area.addAreaListener(new AreaListener() {
            @Override
            public void beforeApplyAtCell(final CellRef cellRef, final Context context) {
                transformer.enterArea(forwardOnly);
            }

            @Override
            public void afterApplyAtCell(final CellRef cellRef, final Context context) {
                transformer.exitArea();
            }

            @Override
            public void beforeTransformCell(final CellRef srcCell, final CellRef targetCell, final Context context) {
            }

            @Override
            public void afterTransformCell(final CellRef srcCell, final CellRef targetCell, final Context context) {
            }
        });
        area.getCommandDataList().forEach(it -> it.getCommand().getAreaList()
                .forEach(child -> ForwardOnlyAreaBuilder.addListener(child, transformer)));
    }

    /**
     * 出力行数が増えうるコマンドを含むエリアは、書き込み済みの行に戻れないため forward only のままにする
     */
    private static boolean hasRowGrowingCommand(final Area area) {
        return area.getCommandDataList().stream()
                .map(it -> it.getCommand())
                .anyMatch(command -> command instanceof EachCommand || command instanceof GridCommand
                        || command.getAreaList().stream().anyMatch(ForwardOnlyAreaBuilder::hasRowGrowingCommand));
    }
}
