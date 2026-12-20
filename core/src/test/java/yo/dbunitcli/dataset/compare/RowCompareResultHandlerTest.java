package yo.dbunitcli.dataset.compare;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Date;

class RowCompareResultHandlerTest {

    @Test
    void isSameValue_compares_as_written_string() {
        Assertions.assertTrue(RowCompareResultHandler.isSameValue("1", 1));
        Assertions.assertTrue(RowCompareResultHandler.isSameValue("2024-02-29", Date.valueOf("2024-02-29")));
        Assertions.assertTrue(RowCompareResultHandler.isSameValue("0.00000001", new BigDecimal("1E-8")));
        Assertions.assertFalse(RowCompareResultHandler.isSameValue("12.5", new BigDecimal("12.500")));
    }

    @Test
    void isSameValue_treats_null_as_empty() {
        Assertions.assertTrue(RowCompareResultHandler.isSameValue(null, ""));
        Assertions.assertTrue(RowCompareResultHandler.isSameValue(null, null));
        Assertions.assertFalse(RowCompareResultHandler.isSameValue(null, " "));
    }

    @Test
    void isSameValue_compares_binary_as_base64() {
        Assertions.assertTrue(RowCompareResultHandler.isSameValue("AP8Q", new byte[]{0x00, (byte) 0xFF, 0x10}));
        Assertions.assertTrue(RowCompareResultHandler.isSameValue(new byte[]{0x01}, new byte[]{0x01}));
        Assertions.assertFalse(RowCompareResultHandler.isSameValue("AP8R", new byte[]{0x00, (byte) 0xFF, 0x10}));
    }
}
