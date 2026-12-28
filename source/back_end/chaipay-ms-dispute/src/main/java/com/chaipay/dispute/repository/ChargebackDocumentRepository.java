package com.chaipay.dispute.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.dispute.entity.ChargebackDocument;

import java.util.List;

/** 拒付举证材料仓储。 */
public interface ChargebackDocumentRepository extends BaseRepository<ChargebackDocument> {

    /** 某案件的全部举证材料。 */
    default List<ChargebackDocument> findByDisputeNo(String disputeNo) {
        return selectList(Wrappers.<ChargebackDocument>lambdaQuery()
                .eq(ChargebackDocument::getDisputeNo, disputeNo)
                .orderByAsc(ChargebackDocument::getId));
    }

    /** 幂等键：案件号 + 材料类型 + 文件地址。 */
    default List<ChargebackDocument> findByDisputeAndType(String disputeNo, String docType) {
        return selectList(Wrappers.<ChargebackDocument>lambdaQuery()
                .eq(ChargebackDocument::getDisputeNo, disputeNo)
                .eq(ChargebackDocument::getDocType, docType));
    }
}
