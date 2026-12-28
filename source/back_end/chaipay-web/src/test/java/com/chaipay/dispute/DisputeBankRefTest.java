package com.chaipay.dispute;

import com.chaipay.dispute.service.DisputeBankRef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** F-009：银行单号互通的前缀编解码，追加备注不丢单号。 */
class DisputeBankRefTest {

    @Test
    void 编码与提取() {
        String note = DisputeBankRef.encode("CB-BANK-001", null);
        assertEquals("CB-BANK-001", DisputeBankRef.extract(note));
        assertEquals("", DisputeBankRef.body(note));
    }

    @Test
    void 无单号时为纯备注() {
        String note = DisputeBankRef.encode(null, "普通说明");
        assertNull(DisputeBankRef.extract(note));
        assertEquals("普通说明", DisputeBankRef.body(note));
    }

    @Test
    void 追加备注保留银行单号() {
        String first = DisputeBankRef.encode("CB-BANK-001", null);
        String merged = DisputeBankRef.merge(first, "已提交签名凭证");
        assertEquals("CB-BANK-001", DisputeBankRef.extract(merged), "举证备注不得冲掉银行单号");
        assertTrue(DisputeBankRef.body(merged).contains("已提交签名凭证"));
        String again = DisputeBankRef.merge(merged, "仲裁裁决");
        assertEquals("CB-BANK-001", DisputeBankRef.extract(again));
        assertTrue(again.contains("已提交签名凭证"));
        assertTrue(again.contains("仲裁裁决"));
    }

    @Test
    void 无前缀的note也能安全合并() {
        String merged = DisputeBankRef.merge("旧备注", "新备注");
        assertNull(DisputeBankRef.extract(merged));
        assertTrue(merged.contains("旧备注"));
        assertTrue(merged.contains("新备注"));
    }

    @Test
    void like模式串() {
        assertEquals("BANK_REF:CB-1|%", DisputeBankRef.likePattern("CB-1"));
    }
}
