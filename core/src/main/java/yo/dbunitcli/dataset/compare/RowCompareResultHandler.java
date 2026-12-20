package yo.dbunitcli.dataset.compare;

import yo.dbunitcli.dataset.CompareKeys;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public interface RowCompareResultHandler {

    /**
     * 読み込み元の型によらず、出力したときの文字列で比べる。nullと空文字は同じ値、バイナリはcsv出力と同じBase64で扱う
     */
    static boolean isSameValue(final Object oldValue, final Object newValue) {
        return RowCompareResultHandler.toCompareValue(oldValue).equals(RowCompareResultHandler.toCompareValue(newValue));
    }

    private static String toCompareValue(final Object value) {
        return switch (value) {
            case null -> "";
            case final BigDecimal num -> num.toPlainString();
            case final byte[] bytes -> Base64.getEncoder().encodeToString(bytes);
            default -> value.toString();
        };
    }

    void handleModify(Object[] oldRow, Object[] newRow, CompareKeys key);

    void handleDelete(int rowNum, Object[] row);

    void handleAdd(int rowNum, Object[] row);

    List<CompareDiff> result();

    default RowCompareResultHandler compose(final RowCompareResultHandler handlers) {
        final RowCompareResultHandler origin = this;
        return new RowCompareResultHandler() {

            @Override
            public void handleModify(final Object[] oldRow, final Object[] newRow, final CompareKeys key) {
                Stream.of(origin, handlers).forEach(it -> it.handleModify(oldRow, newRow, key));
            }

            @Override
            public void handleDelete(final int rowNum, final Object[] row) {
                Stream.of(origin, handlers).forEach(it -> it.handleDelete(rowNum, row));
            }

            @Override
            public void handleAdd(final int rowNum, final Object[] row) {
                Stream.of(origin, handlers).forEach(it -> it.handleAdd(rowNum, row));
            }

            @Override
            public List<CompareDiff> result() {
                return Stream.of(origin, handlers).map(RowCompareResultHandler::result)
                        .flatMap(Collection::stream)
                        .collect(Collectors.toList());
            }
        };
    }
}
